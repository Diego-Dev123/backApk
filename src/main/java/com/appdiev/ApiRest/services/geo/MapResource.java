package com.appdiev.ApiRest.services.geo;

/** Recurso del mapa (estilo, TileJSON, tesela vectorial, fuente o íconos) tal como lo entrega el proveedor. */
public record MapResource(byte[] body, String contentType, String contentEncoding, long maxAgeSeconds) {

    public MapResource withBody(byte[] newBody) {
        return new MapResource(newBody, contentType, contentEncoding, maxAgeSeconds);
    }
}
