package com.appdiev.ApiRest.services.geo;

import com.appdiev.ApiRest.config.GeoapifyProperties;
import com.appdiev.ApiRest.exceptions.GeoServiceException;
import com.appdiev.ApiRest.exceptions.GeoServiceException.Reason;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Controla el consumo de Geoapify antes de cada solicitud real al proveedor (los aciertos de caché no cuentan):
 * - tope diario propio de créditos, por debajo de la cuota gratuita (geocodificación = 1 crédito, recurso de mapa = 0,25);
 * - ritmo global por segundo, por debajo del límite del plan (5 solicitudes/s; 20/s para teselas);
 * - límite por usuario por minuto, para que un solo cliente no agote la cuota de todos;
 * - pausa tras un 429 del proveedor.
 */
@Component
public class GeoUsageGuard {

    // los créditos se cuentan en cuartos para manejar el 0,25 de las teselas con enteros
    private static final int GEOCODING_UNITS = 4;
    private static final int MAP_UNITS = 1;
    private static final long PROVIDER_BACKOFF_MS = 60_000;

    private final GeoapifyProperties properties;
    private final Clock clock;
    private final TokenBucket geocodingRate;
    private final TokenBucket mapRate;
    private final Map<Long, Deque<Long>> userGeocoding = new ConcurrentHashMap<>();
    private final Map<Long, Deque<Long>> userMap = new ConcurrentHashMap<>();

    private LocalDate day;
    private long usedUnits;
    private long geocodingRequests;
    private long mapRequests;
    private volatile long providerBlockedUntil;

    @Autowired
    public GeoUsageGuard(GeoapifyProperties properties) {
        this(properties, Clock.systemUTC());
    }

    GeoUsageGuard(GeoapifyProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        this.geocodingRate = new TokenBucket(4, 4, clock);
        this.mapRate = new TokenBucket(16, 32, clock);
        this.day = LocalDate.now(clock.withZone(ZoneOffset.UTC));
    }

    /** Antes de una geocodificación real (autocompletado, búsqueda o inversa). */
    public void beforeGeocoding(Long userId) {
        checkConfigured();
        checkProviderPause();
        checkUser(userGeocoding, userId, properties.userGeocodingPerMinute(),
                "Demasiadas búsquedas seguidas. Espera unos segundos e inténtalo de nuevo.");
        if (!geocodingRate.acquire(1500)) {
            throw new GeoServiceException(Reason.RATE_LIMITED, "El servicio de direcciones está ocupado. Inténtalo de nuevo.");
        }
        charge(GEOCODING_UNITS, true);
    }

    /** Antes de pedir al proveedor un recurso del mapa (estilo, tesela, fuente o íconos). */
    public void beforeMapResource(Long userId) {
        checkConfigured();
        checkProviderPause();
        checkUser(userMap, userId, properties.userMapRequestsPerMinute(), "Demasiadas solicitudes del mapa.");
        if (!mapRate.acquire(3000)) {
            throw new GeoServiceException(Reason.RATE_LIMITED, "El mapa está ocupado. Inténtalo de nuevo.");
        }
        charge(MAP_UNITS, false);
    }

    /** El proveedor respondió 429: se deja de consultar un minuto para no empeorar el bloqueo. */
    public void onProviderRateLimited() {
        providerBlockedUntil = clock.millis() + PROVIDER_BACKOFF_MS;
    }

    public synchronized UsageSnapshot snapshot() {
        rollDay();
        return new UsageSnapshot(day.toString(), usedUnits / 4.0, properties.dailyCreditBudget(),
                geocodingRequests, mapRequests);
    }

    public record UsageSnapshot(String day, double creditsUsed, int dailyBudget, long geocodingRequests, long mapRequests) {
    }

    private void checkConfigured() {
        if (!properties.isConfigured()) {
            throw new GeoServiceException(Reason.NOT_CONFIGURED, "El servicio de mapas no está configurado en el servidor.");
        }
    }

    private void checkProviderPause() {
        if (clock.millis() < providerBlockedUntil) {
            throw new GeoServiceException(Reason.QUOTA_EXCEEDED,
                    "El servicio de mapas alcanzó su límite. Escribe la dirección manualmente.");
        }
    }

    private synchronized void charge(int units, boolean geocoding) {
        rollDay();
        long budget = properties.dailyCreditBudget() * 4L;
        if (usedUnits + units > budget) {
            throw new GeoServiceException(Reason.QUOTA_EXCEEDED,
                    "Se alcanzó el límite diario del servicio de mapas. Escribe la dirección manualmente.");
        }
        usedUnits += units;
        if (geocoding) geocodingRequests++;
        else mapRequests++;
    }

    private void rollDay() {
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        if (!today.equals(day)) {
            day = today;
            usedUnits = 0;
            geocodingRequests = 0;
            mapRequests = 0;
        }
    }

    private void checkUser(Map<Long, Deque<Long>> windows, Long userId, int perMinute, String message) {
        if (userId == null || perMinute <= 0) return;
        long now = clock.millis();
        Deque<Long> window = windows.computeIfAbsent(userId, id -> new ArrayDeque<>());
        synchronized (window) {
            while (!window.isEmpty() && window.peekFirst() <= now - 60_000) window.pollFirst();
            if (window.size() >= perMinute) {
                throw new GeoServiceException(Reason.RATE_LIMITED, message);
            }
            window.addLast(now);
        }
    }

    /** Cubeta de fichas: `rate` solicitudes por segundo con ráfagas de hasta `capacity`. */
    static final class TokenBucket {
        private final double rate;
        private final double capacity;
        private final Clock clock;
        private double tokens;
        private long last;

        TokenBucket(double rate, double capacity, Clock clock) {
            this.rate = rate;
            this.capacity = capacity;
            this.clock = clock;
            this.tokens = capacity;
            this.last = clock.millis();
        }

        boolean acquire(long maxWaitMs) {
            long deadline = clock.millis() + maxWaitMs;
            while (true) {
                long wait;
                synchronized (this) {
                    refill();
                    if (tokens >= 1) {
                        tokens -= 1;
                        return true;
                    }
                    wait = (long) Math.ceil((1 - tokens) / rate * 1000);
                }
                if (clock.millis() + wait > deadline) return false;
                try {
                    Thread.sleep(Math.max(wait, 5));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }
        }

        private void refill() {
            long now = clock.millis();
            tokens = Math.min(capacity, tokens + (now - last) * rate / 1000.0);
            last = now;
        }
    }
}
