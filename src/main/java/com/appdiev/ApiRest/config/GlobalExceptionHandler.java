package com.appdiev.ApiRest.config;

import com.appdiev.ApiRest.exceptions.ConflictException;
import com.appdiev.ApiRest.exceptions.ForbiddenException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

// errores de validación con el mismo formato que el resto de la API: {statusCode, message}
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler({IllegalArgumentException.class, IllegalStateException.class})
    public ResponseEntity<?> badRequest(RuntimeException e) {
        return body(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<?> forbidden(ForbiddenException e) {
        return body(HttpStatus.FORBIDDEN, e.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<?> conflict(ConflictException e) {
        return body(HttpStatus.CONFLICT, e.getMessage());
    }

    // dos admins editando el mismo registro a la vez
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<?> optimistic(ObjectOptimisticLockingFailureException e) {
        return body(HttpStatus.CONFLICT, "El registro cambió mientras lo editabas, vuelve a intentarlo");
    }

    private ResponseEntity<?> body(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of(
                "statusCode", status.value(),
                "message", message == null ? status.getReasonPhrase() : message));
    }
}
