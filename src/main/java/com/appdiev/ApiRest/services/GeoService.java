package com.appdiev.ApiRest.services;

import com.appdiev.ApiRest.dto.geo.GeoPlaceResponse;
import com.appdiev.ApiRest.dto.geo.geoapify.GeoapifyResponse;
import com.appdiev.ApiRest.dto.geo.mapper.GeoapifyResultMapper;
import com.appdiev.ApiRest.exceptions.GeoServiceException;
import com.appdiev.ApiRest.exceptions.GeoServiceException.Reason;
import com.appdiev.ApiRest.services.geo.GeoUsageGuard;
import com.appdiev.ApiRest.services.geo.GeoapifyClient;
import com.appdiev.ApiRest.utils.ColombianAddressFormatter;
import com.appdiev.ApiRest.utils.TtlLruCache;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

/**
 * Autocompletado, geocodificación y geocodificación inversa para direcciones en Colombia.
 * Cada respuesta se guarda en memoria un tiempo corto: la misma búsqueda (de cualquier usuario) no vuelve
 * a costar créditos, y dos solicitudes idénticas simultáneas comparten una sola llamada al proveedor.
 */
@Service
public class GeoService {

    public static final int MIN_TEXT = 3;
    public static final int MAX_TEXT = 120;
    private static final int MAX_NAME = 100;
    private static final int MAX_RESULTS = 5;
    private static final int AUTOCOMPLETE_RADIUS_M = 20_000; // alrededor del municipio elegido
    private static final int SEARCH_RADIUS_M = 40_000;
    private static final Duration GEOCODE_TTL = Duration.ofHours(24);
    private static final Duration CITY_TTL = Duration.ofDays(7);

    private final GeoapifyClient client;
    private final GeoUsageGuard guard;
    private final TtlLruCache<String, List<GeoPlaceResponse>> cache = new TtlLruCache<>(5000);
    private final ConcurrentHashMap<String, CompletableFuture<List<GeoPlaceResponse>>> inFlight = new ConcurrentHashMap<>();

    public GeoService(GeoapifyClient client, GeoUsageGuard guard) {
        this.client = client;
        this.guard = guard;
    }

    public record Point(double lat, double lon) {
    }

    public List<GeoPlaceResponse> autocomplete(String text, Double lat, Double lon, String municipality,
                                               String department, Long userId) {
        String query = ColombianAddressFormatter.toSearchText(requireText(text));
        if (query.length() < MIN_TEXT) return List.of();
        Point near = optionalPoint(lat, lon);
        String muni = optionalName(municipality, "municipio");
        String dept = optionalName(department, "departamento");

        Optional<ColombianAddressFormatter.RoadRef> road = ColombianAddressFormatter.parseRoad(query);

        String key = "ac|" + norm(query) + "|" + norm(muni) + "|" + norm(dept) + "|" + pointKey(near, 2);
        return cached(key, GEOCODE_TTL, () -> {
            // 1) el texto completo (con la placa sin "#" ni guion) alrededor del municipio: encuentra placas exactas
            List<GeoPlaceResponse> places = sameRoad(
                    geocode("autocomplete", params(query, near, AUTOCOMPLETE_RADIUS_M, 8, null), userId, false), road);
            boolean inMunicipality = muni == null
                    ? !places.isEmpty()
                    : places.stream().anyMatch(p -> GeoapifyResultMapper.matchesMunicipality(p, muni));
            if (!inMunicipality && (muni != null || dept != null)) {
                // 2) nada útil en el municipio: la vía (o el texto) con el nombre del municipio. Con la placa el
                // proveedor a veces confunde "Calle 5" con "Calle 54"; sin ella encuentra la vía correcta
                String base = road.map(ColombianAddressFormatter.RoadRef::text).orElse(query);
                List<GeoPlaceResponse> second = sameRoad(geocode("autocomplete",
                        params(withArea(base, muni, muni == null ? dept : null), near,
                                near != null ? AUTOCOMPLETE_RADIUS_M : 0, 8, null), userId, false), road);
                List<GeoPlaceResponse> merged = new ArrayList<>(places);
                merged.addAll(second);
                places = merged;
            }
            return rank(places, muni);
        });
    }

    // si el usuario escribió una vía ("Calle 5"), se descartan resultados de otras vías ("Calle 54")
    private static List<GeoPlaceResponse> sameRoad(List<GeoPlaceResponse> places,
                                                   Optional<ColombianAddressFormatter.RoadRef> road) {
        if (road.isEmpty()) return places;
        return places.stream().filter(p -> road.get().matches(p.street())).toList();
    }

    /** Geocodificación directa: una dirección escrita a mano o el centro de un municipio (type=city). */
    public List<GeoPlaceResponse> search(String text, String type, Double lat, Double lon, String municipality,
                                         String department, Long userId) {
        String raw = requireText(text);
        boolean city = type != null && !type.isBlank();
        if (city && !type.equalsIgnoreCase("city")) {
            throw new GeoServiceException(Reason.INVALID_REQUEST, "Tipo de búsqueda no soportado.");
        }
        Point near = optionalPoint(lat, lon);
        String muni = optionalName(municipality, "municipio");
        String dept = optionalName(department, "departamento");
        String query = city ? withArea(raw, null, dept) : withArea(ColombianAddressFormatter.toSearchText(raw), muni, dept);

        String key = "se|" + (city ? "city|" : "") + norm(query) + "|" + pointKey(near, 2);
        return cached(key, city ? CITY_TTL : GEOCODE_TTL, () ->
                rank(geocode("search", params(query, near, city ? 0 : SEARCH_RADIUS_M, 5, city ? "city" : null), userId, false),
                        city ? raw : muni));
    }

    public Optional<GeoPlaceResponse> reverse(Double lat, Double lon, Long userId) {
        Point point = optionalPoint(lat, lon);
        if (point == null) throw new GeoServiceException(Reason.INVALID_REQUEST, "Latitud y longitud son obligatorias.");
        // 4 decimales ≈ 11 m: pequeños ajustes del marcador reutilizan la misma respuesta
        double rLat = Math.round(point.lat() * 10_000) / 10_000.0;
        double rLon = Math.round(point.lon() * 10_000) / 10_000.0;
        Map<String, String> params = new LinkedHashMap<>();
        params.put("lat", String.valueOf(rLat));
        params.put("lon", String.valueOf(rLon));
        params.put("lang", "es");
        params.put("limit", "1");
        params.put("format", "json");
        List<GeoPlaceResponse> places = cached("rv|" + rLat + "," + rLon, GEOCODE_TTL,
                () -> geocode("reverse", params, userId, true));
        return places.stream().findFirst();
    }

    public GeoUsageGuard.UsageSnapshot usage() {
        return guard.snapshot();
    }

    public int cachedEntries() {
        return cache.size();
    }

    private List<GeoPlaceResponse> geocode(String endpoint, Map<String, String> params, Long userId, boolean reverse) {
        guard.beforeGeocoding(userId);
        GeoapifyResponse response = client.geocode(endpoint, params);
        if (response == null || response.results() == null) return List.of();
        return response.results().stream()
                .map(r -> GeoapifyResultMapper.toPlace(r, reverse))
                .flatMap(Optional::stream)
                .toList();
    }

    private static Map<String, String> params(String text, Point near, int radiusMeters, int limit, String type) {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("text", text);
        params.put("lang", "es");
        params.put("limit", String.valueOf(limit));
        params.put("format", "json");
        if (type != null) params.put("type", type);
        String filter = "countrycode:co";
        if (near != null && radiusMeters > 0) {
            filter += "|circle:" + near.lon() + "," + near.lat() + "," + radiusMeters;
        }
        params.put("filter", filter);
        params.put("bias", near != null ? "proximity:" + near.lon() + "," + near.lat() : "countrycode:co");
        return params;
    }

    // primero lo que está en el municipio elegido; dentro de cada grupo se respeta el orden del proveedor
    static List<GeoPlaceResponse> rank(List<GeoPlaceResponse> places, String municipality) {
        List<GeoPlaceResponse> sorted = new ArrayList<>(places);
        sorted.sort(Comparator.comparing((GeoPlaceResponse p) -> !GeoapifyResultMapper.matchesMunicipality(p, municipality)));
        Set<String> seen = new HashSet<>();
        List<GeoPlaceResponse> out = new ArrayList<>();
        for (GeoPlaceResponse place : sorted) {
            String key = norm(place.label()) + "|" + norm(place.detail());
            if (seen.add(key)) out.add(place);
            if (out.size() == MAX_RESULTS) break;
        }
        return out;
    }

    private List<GeoPlaceResponse> cached(String key, Duration ttl, Supplier<List<GeoPlaceResponse>> loader) {
        List<GeoPlaceResponse> hit = cache.get(key);
        if (hit != null) return hit;

        CompletableFuture<List<GeoPlaceResponse>> mine = new CompletableFuture<>();
        CompletableFuture<List<GeoPlaceResponse>> running = inFlight.putIfAbsent(key, mine);
        if (running != null) return await(running);

        try {
            List<GeoPlaceResponse> value = List.copyOf(loader.get());
            cache.put(key, value, ttl);
            mine.complete(value);
            return value;
        } catch (RuntimeException e) {
            mine.completeExceptionally(e);
            throw e;
        } finally {
            inFlight.remove(key, mine);
        }
    }

    private static List<GeoPlaceResponse> await(CompletableFuture<List<GeoPlaceResponse>> future) {
        try {
            return future.get(30, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RuntimeException re) throw re;
            throw new GeoServiceException(Reason.UNAVAILABLE, "El servicio de direcciones no está disponible.");
        } catch (TimeoutException e) {
            throw new GeoServiceException(Reason.UNAVAILABLE, "El servicio de direcciones tardó demasiado en responder.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GeoServiceException(Reason.UNAVAILABLE, "La búsqueda se interrumpió.");
        }
    }

    private static String requireText(String text) {
        String value = text == null ? "" : text.replaceAll("[\\p{Cntrl}]", " ").replaceAll("\\s+", " ").trim();
        if (value.length() < MIN_TEXT) {
            throw new GeoServiceException(Reason.INVALID_REQUEST, "Escribe al menos " + MIN_TEXT + " caracteres.");
        }
        if (value.length() > MAX_TEXT) {
            throw new GeoServiceException(Reason.INVALID_REQUEST, "La búsqueda admite máximo " + MAX_TEXT + " caracteres.");
        }
        return value;
    }

    private static String optionalName(String value, String field) {
        if (value == null || value.isBlank()) return null;
        String clean = value.replaceAll("[\\p{Cntrl}]", " ").replaceAll("\\s+", " ").trim();
        if (clean.length() > MAX_NAME) {
            throw new GeoServiceException(Reason.INVALID_REQUEST, "El " + field + " es demasiado largo.");
        }
        return clean;
    }

    private static Point optionalPoint(Double lat, Double lon) {
        if (lat == null && lon == null) return null;
        if (lat == null || lon == null || lat.isNaN() || lon.isNaN()) {
            throw new GeoServiceException(Reason.INVALID_REQUEST, "Envía latitud y longitud juntas.");
        }
        if (!GeoapifyResultMapper.insideColombia(lat, lon)) {
            throw new GeoServiceException(Reason.INVALID_REQUEST, "La ubicación debe estar en Colombia.");
        }
        return new Point(lat, lon);
    }

    private static String withArea(String text, String municipality, String department) {
        StringBuilder sb = new StringBuilder(text);
        if (municipality != null && !norm(text).contains(norm(municipality))) sb.append(", ").append(municipality);
        if (department != null && !norm(text).contains(norm(department))) sb.append(", ").append(department);
        sb.append(", Colombia");
        return sb.toString();
    }

    private static String pointKey(Point p, int decimals) {
        if (p == null) return "-";
        return String.format(Locale.ROOT, "%." + decimals + "f,%." + decimals + "f", p.lat(), p.lon());
    }

    private static String norm(String text) {
        return GeoapifyResultMapper.normalize(text);
    }
}
