package com.appdiev.ApiRest.utils;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.UUID;

// guarda imágenes subidas con nombre aleatorio: la URL no se puede adivinar y cambia en cada
// reemplazo, así la caché del celular nunca muestra una imagen vieja
public final class ImageStorage {

    private static final long MAX_BYTES = 6L * 1024 * 1024;

    // carpetas de uploads con contenido de un usuario concreto (chat de soporte, evidencias de devoluciones)
    public static final List<String> PRIVATE_FOLDERS = List.of("support", "returns");

    private ImageStorage() {
    }

    // devuelve la ruta relativa servida en /uploads/**
    public static String save(MultipartFile file, String folder) {
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("La imagen está vacía");
        if (file.getSize() > MAX_BYTES) throw new IllegalArgumentException("La imagen supera 6 MB");
        // el formato sale de la firma real del archivo (no del content-type ni del nombre que manda el cliente)
        String ext;
        try (InputStream in = file.getInputStream()) {
            ext = extension(in.readNBytes(12));
        } catch (IOException e) {
            throw new IllegalArgumentException("No se pudo leer la imagen");
        }
        if (ext == null) throw new IllegalArgumentException("Formato no permitido (JPG, PNG o WEBP)");
        Path dir = Paths.get("uploads", folder);
        Path target = dir.resolve(UUID.randomUUID() + ext);
        try (InputStream in = file.getInputStream()) {
            Files.createDirectories(dir);
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo guardar la imagen");
        }
        return "/" + target.toString().replace("\\", "/");
    }

    private static String extension(byte[] h) {
        if (h.length >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF) return ".jpg";
        if (h.length >= 8 && (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G') return ".png";
        if (h.length >= 12 && h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F'
                && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P') return ".webp";
        return null;
    }

    // ETag débil a partir de tamaño y fecha: barato (no lee el archivo) y cambia si el archivo cambia
    public static String etag(Resource resource) {
        try {
            return Long.toHexString(resource.contentLength()) + "-" + Long.toHexString(resource.lastModified());
        } catch (IOException e) {
            return null;
        }
    }

    public static boolean isPrivate(String relativeToUploads) {
        String p = relativeToUploads.replace("\\", "/").replaceFirst("^/+", "");
        return PRIVATE_FOLDERS.stream().anyMatch(f -> p.startsWith(f + "/"));
    }

    public static String publicUrl(String relative) {
        if (relative == null) return null;
        return com.appdiev.ApiRest.config.APIConfig.BASE_URL + relative.replaceFirst("^/+", "");
    }
}
