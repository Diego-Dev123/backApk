package com.appdiev.ApiRest.models;

// SOLICITADA -> APROBADA (reembolso hecho) | RECHAZADA; REEMBOLSO_FALLIDO si Mercado Pago no lo aceptó
public enum ReturnStatus {
    SOLICITADA,
    APROBADA,
    RECHAZADA,
    REEMBOLSO_FALLIDO;

    public boolean open() {
        return this == SOLICITADA || this == REEMBOLSO_FALLIDO;
    }
}
