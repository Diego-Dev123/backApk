# Despliegue del backend

## Variables de entorno

| Variable | Qué es |
|---|---|
| `PORT` | Puerto HTTP (por defecto 3000) |
| `DB_URL` | JDBC de MySQL, p. ej. `jdbc:mysql://HOST:3306/apirest_db?useSSL=true&serverTimezone=UTC` |
| `DB_USERNAME` / `DB_PASSWORD` | Usuario y clave de MySQL |
| `JWT_SECRET` | Secreto de los tokens (mínimo 32 caracteres aleatorios). Cambiarlo cierra todas las sesiones |
| `APP_PUBLIC_URL` | URL pública del backend con `/` al final (enlaces de imágenes), p. ej. `https://api.midominio.com/` |
| `MP_ACCESS_TOKEN` | Token de Mercado Pago |
| `MP_PUBLIC_URL` | URL pública del backend que usa Mercado Pago para el webhook y el retorno (normalmente la misma de `APP_PUBLIC_URL` sin `/` final) |
| `GEOAPIFY_API_KEY` | Clave de Geoapify (mapas) |
| `FIREBASE_CREDENTIALS` | Ruta al JSON de la cuenta de servicio de Firebase (push) |
| `SHOW_SQL` | `true` solo para depurar |

## Docker

```bash
docker build -t dievapp-api .
docker run -d -p 3000:3000 --env-file prod.env \
  -v dievapp-uploads:/app/uploads \
  -v /ruta/firebase-service-account.json:/app/firebase-service-account.json:ro \
  dievapp-api
```

- `uploads/` guarda las fotos: debe ser un volumen persistente.
- Las tablas se crean/actualizan solas (`ddl-auto: update`); la nueva tabla `cart_items` también.
- Caché en memoria (Caffeine): catálogo 30 s y ajustes 10 min; se vacía sola cuando el admin cambia productos,
  categorías, stock o el IVA. Carrito, pedidos, direcciones y chat siempre se leen de la BD.

## Precios

El precio que guarda el admin es **sin IVA**. El cliente ve y paga `precio + IVA` (tarifa del producto o la general
de Ajustes). Los productos creados antes de este cambio tenían el IVA incluido: revisa sus precios en el panel.

## App Android

En `app/build.gradle.kts` cambia `API_URL` del build `release` a la URL pública (`https://...`, con `/` al final).
