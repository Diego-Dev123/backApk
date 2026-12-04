package com.appdiev.ApiRest.services.geo;

import com.appdiev.ApiRest.config.GeoapifyProperties;
import com.appdiev.ApiRest.exceptions.GeoServiceException;
import com.appdiev.ApiRest.utils.TtlLruCache;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeoInfrastructureTest {

    /** Reloj que se adelanta a mano. */
    static final class MutableClock extends Clock {
        long millis;

        MutableClock(long millis) {
            this.millis = millis;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(millis);
        }
    }

    @Test
    void mapProxyOnlyServesTheOsmBrightStyleAroundColombia() {
        assertTrue(MapProxyService.isAllowed("v1/styles/osm-bright/style.json"));
        assertTrue(MapProxyService.isAllowed("v1/styles/osm-bright/data.json"));
        assertTrue(MapProxyService.isAllowed("v1/styles/osm-bright/sprite@2x.png"));
        assertTrue(MapProxyService.isAllowed("v1/styles/osm-bright/fonts/Noto%20Sans%20Regular/0-255.pbf"));
        assertTrue(MapProxyService.isAllowed("v1/tile/vector/14/4580/8164.pbf"));  // costa pacífica de Nariño
        assertTrue(MapProxyService.isAllowed("v1/tile/vector/3/2/3.pbf"));        // vista de país: libre

        assertFalse(MapProxyService.isAllowed("v1/staticmap"));                     // otros servicios: no
        assertFalse(MapProxyService.isAllowed("v1/styles/dark-matter/style.json"));
        assertFalse(MapProxyService.isAllowed("v1/tile/vector/12/2048/1361.pbf"));  // Europa a zoom 12: no
        assertFalse(MapProxyService.isAllowed("v1/tile/vector/15/9160/16328.pbf")); // por encima del zoom máximo
        assertFalse(MapProxyService.isAllowed("v1/styles/osm-bright/../../v2/x"));
        assertFalse(MapProxyService.isAllowed(null));
    }

    @Test
    void styleRewritePointsToThisServerAndRemovesTheKey() {
        GeoapifyProperties props = new GeoapifyProperties("abc123secret", 100, 10, 10);
        MapProxyService proxy = new MapProxyService(null, null, props);
        String style = "{\"sources\":{\"default\":{\"url\":\"https://maps.geoapify.com/v1/styles/osm-bright/data.json?apiKey=abc123secret\"}},"
                + "\"glyphs\":\"https://maps.geoapify.com/v1/styles/osm-bright/fonts/{fontstack}/{range}.pbf?apiKey=abc123secret\"}";
        String out = new String(proxy.rewriteUrls(style.getBytes(StandardCharsets.UTF_8), "http://127.0.0.1:3000"), StandardCharsets.UTF_8);
        assertFalse(out.contains("abc123secret"));
        assertFalse(out.contains("geoapify.com"));
        assertTrue(out.contains("http://127.0.0.1:3000/geo/maps/v1/styles/osm-bright/data.json\""));
        assertTrue(out.contains("http://127.0.0.1:3000/geo/maps/v1/styles/osm-bright/fonts/{fontstack}/{range}.pbf\""));
    }

    @Test
    void cacheExpiresAndEvictsByWeight() {
        MutableClock clock = new MutableClock(0);
        TtlLruCache<String, byte[]> cache = new TtlLruCache<>(10, 10, v -> v.length, clock);
        cache.put("a", new byte[4], Duration.ofSeconds(10));
        cache.put("b", new byte[4], Duration.ofSeconds(10));
        cache.get("a");                                  // "a" pasa a ser la más reciente
        cache.put("c", new byte[4], Duration.ofSeconds(10)); // 12 bytes > 10: sale "b"
        assertNull(cache.get("b"));
        assertEquals(2, cache.size());
        clock.millis += 11_000;
        assertNull(cache.get("a"));
    }

    @Test
    void dailyBudgetAndPerUserLimitStopRequests() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-04T10:00:00Z").toEpochMilli());
        GeoapifyProperties props = new GeoapifyProperties("key", 2, 100, 100); // 2 créditos al día
        GeoUsageGuard guard = new GeoUsageGuard(props, clock);
        guard.beforeGeocoding(1L);
        guard.beforeGeocoding(1L);
        GeoServiceException quota = assertThrows(GeoServiceException.class, () -> guard.beforeGeocoding(2L));
        assertEquals(GeoServiceException.Reason.QUOTA_EXCEEDED, quota.getReason());
        assertEquals(2.0, guard.snapshot().creditsUsed());

        clock.millis += Duration.ofDays(1).toMillis(); // nuevo día UTC: se reinicia el tope
        guard.beforeGeocoding(2L);
        assertEquals(1.0, guard.snapshot().creditsUsed());

        GeoUsageGuard perUser = new GeoUsageGuard(new GeoapifyProperties("key", 1000, 2, 100), clock);
        perUser.beforeGeocoding(7L);
        clock.millis += 300;
        perUser.beforeGeocoding(7L);
        GeoServiceException rate = assertThrows(GeoServiceException.class, () -> perUser.beforeGeocoding(7L));
        assertEquals(GeoServiceException.Reason.RATE_LIMITED, rate.getReason());
        perUser.beforeGeocoding(8L); // otro usuario no se ve afectado
    }

    @Test
    void missingKeyIsReportedAsNotConfigured() {
        GeoUsageGuard guard = new GeoUsageGuard(new GeoapifyProperties("", 100, 10, 10), Clock.systemUTC());
        GeoServiceException e = assertThrows(GeoServiceException.class, () -> guard.beforeMapResource(1L));
        assertEquals(GeoServiceException.Reason.NOT_CONFIGURED, e.getReason());
    }
}
