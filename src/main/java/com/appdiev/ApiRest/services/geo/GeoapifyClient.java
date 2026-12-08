package com.appdiev.ApiRest.services.geo;

import com.appdiev.ApiRest.config.GeoapifyProperties;
import com.appdiev.ApiRest.dto.geo.geoapify.GeoapifyResponse;
import com.appdiev.ApiRest.exceptions.GeoServiceException;
import com.appdiev.ApiRest.exceptions.GeoServiceException.Reason;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Único punto que habla con Geoapify. La clave se agrega aquí y nunca sale del servidor:
 * los logs solo registran la ruta y el código de respuesta, nunca la URL completa.
 */
@Component
public class GeoapifyClient {

    private static final Logger log = LoggerFactory.getLogger(GeoapifyClient.class);

    private static final String GEOCODE_BASE = "https://api.geoapify.com/v1/geocode/";
    static final String MAPS_BASE = "https://maps.geoapify.com/";
    private static final Pattern MAX_AGE = Pattern.compile("max-age=(\\d+)");
    private static final long DEFAULT_MAP_MAX_AGE = 86_400;

    private final GeoapifyProperties properties;
    private final GeoUsageGuard guard;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public GeoapifyClient(GeoapifyProperties properties, GeoUsageGuard guard) {
        this.properties = properties;
        this.guard = guard;
    }

    /** endpoint: autocomplete, search o reverse. */
    public GeoapifyResponse geocode(String endpoint, Map<String, String> params) {
        HttpResponse<byte[]> response = send(GEOCODE_BASE + endpoint, params, "application/json", false, "geocode/" + endpoint);
        try {
            return objectMapper.readValue(response.body(), GeoapifyResponse.class);
        } catch (JacksonException e) {
            log.warn("Geoapify devolvió un JSON inesperado en geocode/{}", endpoint);
            throw new GeoServiceException(Reason.UNAVAILABLE, "El servicio de direcciones respondió con un formato inesperado.");
        }
    }

    /** path relativo a maps.geoapify.com, ya validado (p. ej. v1/tile/vector/14/4580/8164.pbf). */
    public MapResource fetchMapResource(String path) {
        // teselas y fuentes comprimidas: la mitad de bytes en la red y el doble de teselas en la caché
        boolean gzip = path.endsWith(".pbf");
        HttpResponse<byte[]> response = send(MAPS_BASE + path, Map.of(), "*/*", gzip, "maps/" + path);
        String contentType = response.headers().firstValue("Content-Type").orElse("application/octet-stream");
        String contentEncoding = response.headers().firstValue("Content-Encoding").orElse(null);
        long maxAge = response.headers().firstValue("Cache-Control")
                .map(MAX_AGE::matcher)
                .filter(Matcher::find)
                .map(m -> Long.parseLong(m.group(1)))
                .filter(v -> v > 0)
                .orElse(DEFAULT_MAP_MAX_AGE);
        return new MapResource(response.body(), contentType, contentEncoding, maxAge);
    }

    private HttpResponse<byte[]> send(String base, Map<String, String> params, String accept, boolean gzip, String logName) {
        URI uri = URI.create(base + "?" + query(params));
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(25))
                .header("Accept", accept);
        if (gzip) builder.header("Accept-Encoding", "gzip");
        HttpRequest request = builder.GET().build();

        for (int attempt = 1; ; attempt++) {
            try {
                HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
                int status = response.statusCode();
                if (status == 200) return response;
                if (status == 401 || status == 403) {
                    log.error("Geoapify rechazó la clave (HTTP {}) en {}", status, logName);
                    throw new GeoServiceException(Reason.PROVIDER_REJECTED, "El servicio de mapas no está disponible en este momento.");
                }
                if (status == 429) {
                    log.warn("Geoapify respondió 429 (límite alcanzado) en {}", logName);
                    guard.onProviderRateLimited();
                    throw new GeoServiceException(Reason.QUOTA_EXCEEDED,
                            "El servicio de mapas alcanzó su límite. Escribe la dirección manualmente.");
                }
                if (status >= 400 && status < 500) {
                    log.warn("Geoapify respondió {} en {}", status, logName);
                    throw new GeoServiceException(Reason.INVALID_REQUEST, "Solicitud no válida para el servicio de mapas.");
                }
                log.warn("Geoapify respondió {} en {} (intento {})", status, logName, attempt);
                if (attempt >= 2) {
                    throw new GeoServiceException(Reason.UNAVAILABLE, "El servicio de mapas no respondió. Inténtalo de nuevo.");
                }
            } catch (IOException e) {
                // sin el mensaje de la excepción: algunas implementaciones incluyen la URL (y con ella la clave)
                log.warn("Fallo de red con Geoapify en {} (intento {}): {}", logName, attempt, e.getClass().getSimpleName());
                if (attempt >= 2) {
                    throw new GeoServiceException(Reason.UNAVAILABLE, "No se pudo contactar el servicio de mapas. Verifica la conexión del servidor.");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new GeoServiceException(Reason.UNAVAILABLE, "La solicitud al servicio de mapas se interrumpió.");
            }
        }
    }

    private String query(Map<String, String> params) {
        StringBuilder sb = new StringBuilder();
        params.forEach((k, v) -> {
            if (v == null) return;
            sb.append(URLEncoder.encode(k, StandardCharsets.UTF_8)).append('=')
                    .append(URLEncoder.encode(v, StandardCharsets.UTF_8)).append('&');
        });
        sb.append("apiKey=").append(URLEncoder.encode(properties.apiKey(), StandardCharsets.UTF_8));
        return sb.toString();
    }
}
