package com.appdiev.ApiRest.services.geo;

import com.appdiev.ApiRest.config.GeoapifyProperties;
import com.appdiev.ApiRest.dto.geo.mapper.GeoapifyResultMapper;
import com.appdiev.ApiRest.exceptions.GeoServiceException;
import com.appdiev.ApiRest.exceptions.GeoServiceException.Reason;
import com.appdiev.ApiRest.utils.TtlLruCache;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Proxy de los recursos del mapa base (estilo osm-bright de Geoapify). La app no conoce la clave: pide
 * /geo/maps/... a este servidor, que agrega la clave, guarda en caché y reescribe las URL del estilo para
 * que todas las solicitudes siguientes también pasen por aquí.
 */
@Service
public class MapProxyService {

    private static final Logger log = LoggerFactory.getLogger(MapProxyService.class);

    // solo lo que necesita el estilo osm-bright: evita usar el proxy para otros servicios de pago por uso
    private static final Pattern ALLOWED = Pattern.compile(
            "^v1/(styles/osm-bright/(style\\.json|data\\.json|sprite(@2x)?\\.(json|png)"
                    + "|fonts/[A-Za-z0-9%,._ -]{1,120}/\\d{1,5}-\\d{1,5}\\.pbf)"
                    + "|tile/vector/\\d{1,2}/\\d{1,6}/\\d{1,6}\\.pbf)$");
    private static final Pattern TILE = Pattern.compile("^v1/tile/vector/(\\d{1,2})/(\\d{1,6})/(\\d{1,6})\\.pbf$");
    private static final Pattern API_KEY_PARAM = Pattern.compile("[?&]apiKey=[^&\"'\\s]*");
    private static final int MAX_TILE_ZOOM = 14; // el TileJSON de osm-bright llega hasta 14; MapLibre sobreamplía
    private static final int FREE_ZOOM = 6;      // hasta este zoom se sirve el mundo completo (vista de país)
    private static final double MARGIN_DEG = 3;  // margen alrededor de Colombia para zonas de frontera
    private static final Duration JSON_TTL = Duration.ofHours(6);
    private static final Duration MAX_TTL = Duration.ofDays(7);

    private final GeoapifyClient client;
    private final GeoUsageGuard guard;
    private final GeoapifyProperties properties;
    // hasta 64 MB de teselas y recursos compartidos entre todos los usuarios
    private final TtlLruCache<String, MapResource> cache =
            new TtlLruCache<>(8000, 64L * 1024 * 1024, r -> r.body().length, Clock.systemUTC());
    private final ConcurrentHashMap<String, CompletableFuture<MapResource>> inFlight = new ConcurrentHashMap<>();

    public MapProxyService(GeoapifyClient client, GeoUsageGuard guard, GeoapifyProperties properties) {
        this.client = client;
        this.guard = guard;
        this.properties = properties;
    }

    /**
     * @param path          ruta relativa a maps.geoapify.com, tal como llegó (con %20 en los nombres de fuentes)
     * @param publicBaseUrl URL con la que la app llega a este servidor (p. ej. http://127.0.0.1:3000)
     */
    public MapResource get(String path, String publicBaseUrl, Long userId) {
        if (!isAllowed(path)) {
            throw new GeoServiceException(Reason.INVALID_REQUEST, "Recurso de mapa no permitido.");
        }
        MapResource resource = cached(path, userId);
        if (isJson(path)) {
            return resource.withBody(rewriteUrls(resource.body(), publicBaseUrl));
        }
        return resource;
    }

    public long cachedBytes() {
        return cache.weight();
    }

    public int cachedEntries() {
        return cache.size();
    }

    static boolean isAllowed(String path) {
        if (path == null || !ALLOWED.matcher(path).matches()) return false;
        Matcher tile = TILE.matcher(path);
        if (!tile.matches()) return true;
        int z = Integer.parseInt(tile.group(1));
        long x = Long.parseLong(tile.group(2));
        long y = Long.parseLong(tile.group(3));
        long n = 1L << Math.min(z, 30);
        if (z > MAX_TILE_ZOOM || x >= n || y >= n) return false;
        if (z <= FREE_ZOOM) return true;
        // la tesela debe tocar Colombia (con margen): el proxy no sirve mapas de otras regiones
        double west = x / (double) n * 360 - 180;
        double east = (x + 1) / (double) n * 360 - 180;
        double north = tileLat(y, n);
        double south = tileLat(y + 1, n);
        return east >= GeoapifyResultMapper.MIN_LNG - MARGIN_DEG && west <= GeoapifyResultMapper.MAX_LNG + MARGIN_DEG
                && north >= GeoapifyResultMapper.MIN_LAT - MARGIN_DEG && south <= GeoapifyResultMapper.MAX_LAT + MARGIN_DEG;
    }

    private static double tileLat(long y, long n) {
        double rad = Math.atan(Math.sinh(Math.PI * (1 - 2 * y / (double) n)));
        return Math.toDegrees(rad);
    }

    private static boolean isJson(String path) {
        return path.endsWith("style.json") || path.endsWith("data.json");
    }

    // las URL de Geoapify (con la clave) pasan a apuntar a este servidor, sin clave
    byte[] rewriteUrls(byte[] body, String publicBaseUrl) {
        String text = new String(body, StandardCharsets.UTF_8)
                .replace(GeoapifyClient.MAPS_BASE, publicBaseUrl + "/geo/maps/");
        text = API_KEY_PARAM.matcher(text).replaceAll("");
        String key = properties.apiKey();
        if (!key.isEmpty() && text.contains(key)) {
            log.error("El estilo del mapa todavía contiene la clave después de reescribirlo; no se envía");
            throw new GeoServiceException(Reason.UNAVAILABLE, "El mapa no está disponible en este momento.");
        }
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private MapResource cached(String path, Long userId) {
        MapResource hit = cache.get(path);
        if (hit != null) return hit;

        CompletableFuture<MapResource> mine = new CompletableFuture<>();
        CompletableFuture<MapResource> running = inFlight.putIfAbsent(path, mine);
        if (running != null) return await(running); // misma tesela pedida a la vez: una sola solicitud real

        try {
            guard.beforeMapResource(userId);
            MapResource fresh = client.fetchMapResource(path);
            Duration ttl = isJson(path) ? JSON_TTL : Duration.ofSeconds(Math.min(fresh.maxAgeSeconds(), MAX_TTL.toSeconds()));
            cache.put(path, fresh, ttl);
            mine.complete(fresh);
            return fresh;
        } catch (RuntimeException e) {
            mine.completeExceptionally(e);
            throw e;
        } finally {
            inFlight.remove(path, mine);
        }
    }

    private static MapResource await(CompletableFuture<MapResource> future) {
        try {
            return future.get(30, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RuntimeException re) throw re;
            throw new GeoServiceException(Reason.UNAVAILABLE, "El mapa no está disponible en este momento.");
        } catch (TimeoutException e) {
            throw new GeoServiceException(Reason.UNAVAILABLE, "El mapa tardó demasiado en responder.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GeoServiceException(Reason.UNAVAILABLE, "La solicitud del mapa se interrumpió.");
        }
    }
}
