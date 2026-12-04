-- Ubicación de las direcciones (Google Maps + DIVIPOLA). Solo agrega columnas opcionales: no modifica ni elimina
-- columnas ni datos existentes (neighborhood se conserva). Las direcciones anteriores quedan con estos campos en NULL.
-- Hibernate (ddl-auto: update) aplica el mismo cambio automáticamente; este script sirve para aplicarlo manualmente.
ALTER TABLE address
    ADD COLUMN department_code   VARCHAR(2)   NULL,
    ADD COLUMN department        VARCHAR(100) NULL,
    ADD COLUMN municipality_code VARCHAR(5)   NULL,
    ADD COLUMN municipality      VARCHAR(100) NULL,
    ADD COLUMN latitude          DOUBLE       NULL,
    ADD COLUMN longitude         DOUBLE       NULL;
