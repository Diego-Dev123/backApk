package com.appdiev.ApiRest.exceptions;

/** El usuario autenticado no puede operar sobre este recurso (HTTP 403). */
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
