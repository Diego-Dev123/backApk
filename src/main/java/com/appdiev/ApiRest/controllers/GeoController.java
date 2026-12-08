package com.appdiev.ApiRest.controllers;

import com.appdiev.ApiRest.dto.geo.GeoPlaceResponse;
import com.appdiev.ApiRest.exceptions.GeoServiceException;
import com.appdiev.ApiRest.models.User;
import com.appdiev.ApiRest.services.GeoService;
import com.appdiev.ApiRest.services.geo.MapProxyService;
import com.appdiev.ApiRest.services.geo.MapResource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Mapas y direcciones. La app nunca habla con el proveedor (Geoapify) ni conoce su clave: todo pasa por aquí,
 * con usuario autenticado, caché y control de consumo.
 */
@RestController
@RequestMapping("/geo")
public class GeoController {

    private static final String MAPS_PREFIX = "/geo/maps/";

    private final GeoService geoService;
    private final MapProxyService mapProxyService;

    public GeoController(GeoService geoService, MapProxyService mapProxyService) {
        this.geoService = geoService;
        this.mapProxyService = mapProxyService;
    }

    // sugerencias mientras se escribe la dirección
    @GetMapping("/autocomplete")
    public List<GeoPlaceResponse> autocomplete(
            @RequestParam String text,
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lon,
            @RequestParam(required = false) String municipality,
            @RequestParam(required = false) String department) {
        return geoService.autocomplete(text, lat, lon, municipality, department, currentUserId());
    }

    // dirección escrita a mano -> coordenadas; con type=city, centro de un municipio
    @GetMapping("/search")
    public List<GeoPlaceResponse> search(
            @RequestParam String text,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lon,
            @RequestParam(required = false) String municipality,
            @RequestParam(required = false) String department) {
        return geoService.search(text, type, lat, lon, municipality, department, currentUserId());
    }

    // punto del mapa -> dirección aproximada
    @GetMapping("/reverse")
    public ResponseEntity<?> reverse(@RequestParam Double lat, @RequestParam Double lon) {
        return geoService.reverse(lat, lon, currentUserId())
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> error(HttpStatus.NOT_FOUND, "GEO_NOT_FOUND", "No se encontró una dirección para ese punto."));
    }

    /**
     * URL con la que la app llega a este servidor. Detrás del proxy de Railway la petición entra por http, así que
     * sin esto el estilo quedaba con URLs http:// que Android bloquea (tráfico sin cifrar) y el mapa no cargaba.
     */
    private static String publicBaseUrl(HttpServletRequest request) {
        String env = System.getenv("APP_PUBLIC_URL");
        if (env != null && !env.isBlank()) return env.trim().replaceAll("/+$", "");
        String url = ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
        String proto = request.getHeader("X-Forwarded-Proto");
        if (proto != null && proto.split(",")[0].trim().equalsIgnoreCase("https") && url.startsWith("http://")) {
            url = "https://" + url.substring("http://".length()).replaceFirst(":(80|3000)(?=/|$)", "");
        }
        return url;
    }

    // estilo, teselas, fuentes e íconos del mapa base
    @GetMapping("/maps/**")
    public ResponseEntity<byte[]> map(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String path = uri.substring(uri.indexOf(MAPS_PREFIX) + MAPS_PREFIX.length());
        String baseUrl = publicBaseUrl(request);
        MapResource resource = mapProxyService.get(path, baseUrl, currentUserId());

        byte[] body = resource.body();
        String encoding = resource.contentEncoding();
        // el proveedor la entrega comprimida; si el cliente no acepta gzip, se envía descomprimida
        if ("gzip".equalsIgnoreCase(encoding) && !acceptsGzip(request)) {
            body = gunzip(body);
            encoding = null;
        }
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(resource.contentType()));
        if (encoding != null) headers.set(HttpHeaders.CONTENT_ENCODING, encoding);
        // la caché del teléfono evita volver a pedir lo mismo (y gastar créditos) en cada visita al mapa
        long maxAge = path.endsWith(".json") ? 3600 : resource.maxAgeSeconds();
        headers.setCacheControl(CacheControl.maxAge(maxAge, TimeUnit.SECONDS).cachePrivate());
        return new ResponseEntity<>(body, headers, HttpStatus.OK);
    }

    private static boolean acceptsGzip(HttpServletRequest request) {
        String accept = request.getHeader(HttpHeaders.ACCEPT_ENCODING);
        return accept != null && accept.toLowerCase(java.util.Locale.ROOT).contains("gzip");
    }

    private static byte[] gunzip(byte[] data) {
        try (java.util.zip.GZIPInputStream in = new java.util.zip.GZIPInputStream(new java.io.ByteArrayInputStream(data))) {
            return in.readAllBytes();
        } catch (java.io.IOException e) {
            throw new GeoServiceException(GeoServiceException.Reason.UNAVAILABLE, "El recurso del mapa llegó dañado.");
        }
    }

    // consumo del día (solo administradores; ver SecurityConfig)
    @GetMapping("/usage")
    public Map<String, Object> usage() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("usage", geoService.usage());
        body.put("geocoding_cache_entries", geoService.cachedEntries());
        body.put("map_cache_entries", mapProxyService.cachedEntries());
        body.put("map_cache_bytes", mapProxyService.cachedBytes());
        return body;
    }

    @ExceptionHandler(GeoServiceException.class)
    public ResponseEntity<Map<String, Object>> handleGeo(GeoServiceException e) {
        return error(e.getReason().status(), e.getReason().code(), e.getMessage());
    }

    private static ResponseEntity<Map<String, Object>> error(HttpStatus status, String code, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", message);
        body.put("statusCode", status.value());
        body.put("code", code);
        return ResponseEntity.status(status).body(body);
    }

    private static Long currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof User user ? user.getId() : null;
    }
}
