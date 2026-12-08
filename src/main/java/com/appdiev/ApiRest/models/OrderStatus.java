package com.appdiev.ApiRest.models;

// estados de un pedido; PAGADO es de pedidos viejos y se trata igual que EMPACANDO
public enum OrderStatus {
    PENDIENTE_PAGO,
    EMPACANDO,
    EN_CAMINO,
    // recogida en tienda: listo para que el cliente lo recoja con su código
    LISTO_RECOGER,
    ENTREGADO,
    // reembolsado completo
    REEMBOLSADO,
    // no se pagó a tiempo: se liberó el stock
    CANCELADO,
    PAGADO;

    public static OrderStatus from(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return OrderStatus.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // cambios que el admin puede hacer a mano: empacando -> en camino -> entregado
    public boolean canMoveTo(OrderStatus next) {
        return switch (this) {
            case EMPACANDO, PAGADO -> next == EN_CAMINO || next == LISTO_RECOGER;
            case EN_CAMINO -> next == ENTREGADO;
            default -> false;
        };
    }
}
