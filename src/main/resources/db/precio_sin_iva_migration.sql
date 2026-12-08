-- OPCIONAL, ejecutar UNA sola vez y solo si quieres que los clientes paguen lo mismo que antes.
-- Antes el precio guardado traía el IVA incluido; ahora el precio guardado es SIN IVA y el IVA se suma.
-- Este script quita el IVA de los precios actuales (precio y precio de preventa), así el precio final no cambia.
-- Haz una copia de la tabla antes:  CREATE TABLE products_backup AS SELECT * FROM products;

UPDATE products p
CROSS JOIN (SELECT general_tax_rate AS rate FROM store_settings WHERE id = 1) s
SET p.price = ROUND(p.price * 100 / (100 + COALESCE(p.tax_rate, s.rate)), 2),
    p.presale_price = CASE WHEN p.presale_price IS NULL THEN NULL
                           ELSE ROUND(p.presale_price * 100 / (100 + COALESCE(p.tax_rate, s.rate)), 2) END;
