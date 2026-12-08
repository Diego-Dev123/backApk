-- Se aplica sola al arrancar (SchemaPatches); queda aquí como referencia.
-- Recogida en tienda: los pedidos sin envío no tienen dirección.
ALTER TABLE orders MODIFY id_address BIGINT NULL;
