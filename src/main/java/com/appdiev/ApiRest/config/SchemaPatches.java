package com.appdiev.ApiRest.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

// cambios que ddl-auto=update no aplica (relajar NOT NULL); idempotentes
@Component
public class SchemaPatches implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SchemaPatches.class);
    private final JdbcTemplate jdbc;

    public SchemaPatches(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            // recogida en tienda: el pedido no tiene dirección
            List<String> nullable = jdbc.queryForList(
                    "SELECT IS_NULLABLE FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = DATABASE() " +
                            "AND TABLE_NAME = 'orders' AND COLUMN_NAME = 'id_address'", String.class);
            if (!nullable.isEmpty() && "NO".equals(nullable.get(0))) {
                jdbc.execute("ALTER TABLE orders MODIFY id_address BIGINT NULL");
                log.info("orders.id_address ahora admite NULL (recogida en tienda)");
            }
        } catch (Exception e) {
            log.warn("No se pudo aplicar el parche de esquema: {}", e.getMessage());
        }
    }
}
