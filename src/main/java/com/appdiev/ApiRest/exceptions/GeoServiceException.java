package com.appdiev.ApiRest.exceptions;

import org.springframework.http.HttpStatus;

/**
 * Error del servicio de mapas y geocodificación. El código viaja a la app para que decida qué hacer
 * (por ejemplo, permitir escribir la dirección a mano cuando se agotó la cuota).
 */
public class GeoServiceException extends RuntimeException {

    public enum Reason {
        INVALID_REQUEST(HttpStatus.BAD_REQUEST, "GEO_INVALID_REQUEST"),
        RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "GEO_RATE_LIMITED"),
        QUOTA_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS, "GEO_QUOTA_EXCEEDED"),
        NOT_CONFIGURED(HttpStatus.SERVICE_UNAVAILABLE, "GEO_NOT_CONFIGURED"),
        PROVIDER_REJECTED(HttpStatus.SERVICE_UNAVAILABLE, "GEO_PROVIDER_REJECTED"),
        UNAVAILABLE(HttpStatus.BAD_GATEWAY, "GEO_UNAVAILABLE");

        private final HttpStatus status;
        private final String code;

        Reason(HttpStatus status, String code) {
            this.status = status;
            this.code = code;
        }

        public HttpStatus status() {
            return status;
        }

        public String code() {
            return code;
        }
    }

    private final Reason reason;

    public GeoServiceException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public GeoServiceException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
