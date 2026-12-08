package com.appdiev.ApiRest.controllers;

import com.appdiev.ApiRest.utils.ImageStorage;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Versiones reducidas de las imágenes de /uploads, en WebP:
 *   /thumbs/sm/products/1/a.png  -> lado mayor 200 px  (avatares, chat, filas pequeñas)
 *   /thumbs/md/products/1/a.png  -> lado mayor 480 px  (tarjetas de listados)
 *   /thumbs/lg/products/1/a.png  -> lado mayor 1080 px (pantallas de detalle)
 * Se generan la primera vez y quedan guardadas en uploads/.thumbs (volumen persistente).
 * Mismas reglas de acceso que /uploads: chat y devoluciones solo para su dueño o un admin (PrivateImageGuard).
 */
@RestController
public class ThumbnailController {

    private static final Logger log = LoggerFactory.getLogger(ThumbnailController.class);
    private static final Map<String, Integer> SIZES = Map.of("sm", 200, "md", 480, "lg", 1080);
    private static final float QUALITY = 0.8f;

    private final Path root = Paths.get("uploads").toAbsolutePath().normalize();
    private final Path cacheRoot = root.resolve(".thumbs");
    private final Map<Path, Object> locks = new ConcurrentHashMap<>();
    private final boolean webp = ImageIO.getImageWritersByMIMEType("image/webp").hasNext();
    private final com.appdiev.ApiRest.config.PrivateImageGuard privateImages;

    public ThumbnailController(com.appdiev.ApiRest.config.PrivateImageGuard privateImages) {
        this.privateImages = privateImages;
    }

    @GetMapping("/thumbs/{size}/**")
    public ResponseEntity<Resource> thumb(@PathVariable String size, HttpServletRequest request) {
        Integer maxSide = SIZES.get(size);
        if (maxSide == null) return ResponseEntity.notFound().build();

        String prefix = "/thumbs/" + size + "/";
        String uri = URLDecoder.decode(request.getRequestURI(), StandardCharsets.UTF_8);
        int at = uri.indexOf(prefix);
        if (at < 0) return ResponseEntity.notFound().build();
        String relative = uri.substring(at + prefix.length());

        Path source = root.resolve(relative).normalize();
        if (!source.startsWith(root) || source.startsWith(cacheRoot) || !Files.isRegularFile(source)) {
            return ResponseEntity.notFound().build();
        }
        if (ImageStorage.isPrivate(relative) && !privateImages.canRead(root.relativize(source).toString())) {
            return ResponseEntity.notFound().build();
        }

        try {
            long srcModified = Files.getLastModifiedTime(source).toMillis();
            String etag = "\"" + size + "-" + Long.toHexString(Files.size(source)) + "-" + Long.toHexString(srcModified) + "\"";
            CacheControl cache = ImageStorage.isPrivate(relative)
                    ? CacheControl.maxAge(7, TimeUnit.DAYS).cachePrivate()
                    : CacheControl.maxAge(30, TimeUnit.DAYS).cachePublic();

            String ifNoneMatch = request.getHeader(HttpHeaders.IF_NONE_MATCH);
            if (etag.equals(ifNoneMatch)) {
                return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).cacheControl(cache).build();
            }

            String ext = webp ? ".webp" : ".jpg";
            Path out = cacheRoot.resolve(size).resolve(relative + ext).normalize();
            if (!Files.exists(out) || Files.getLastModifiedTime(out).toMillis() < srcModified) {
                synchronized (locks.computeIfAbsent(out, k -> new Object())) {
                    if (!Files.exists(out) || Files.getLastModifiedTime(out).toMillis() < srcModified) {
                        generate(source, out, maxSide);
                    }
                }
                locks.remove(out);
            }
            return ResponseEntity.ok()
                    .eTag(etag)
                    .cacheControl(cache)
                    .contentType(webp ? MediaType.parseMediaType("image/webp") : MediaType.IMAGE_JPEG)
                    .body(new FileSystemResource(out));
        } catch (Exception e) {
            // si no se puede reducir (formato raro, imagen corrupta) se sirve el original
            log.warn("Miniatura no generada para {}: {}", relative, e.getMessage());
            return ResponseEntity.ok()
                    .cacheControl(CacheControl.noCache())
                    .body(new FileSystemResource(source));
        }
    }

    private void generate(Path source, Path out, int maxSide) throws IOException {
        BufferedImage src = ImageIO.read(source.toFile());
        if (src == null) throw new IOException("formato no soportado");
        BufferedImage scaled = scale(src, maxSide);

        Files.createDirectories(out.getParent());
        Path tmp = Files.createTempFile(out.getParent(), "thumb", ".tmp");
        try {
            if (webp) writeWebp(scaled, tmp);
            else ImageIO.write(flatten(scaled), "jpg", tmp.toFile());
            Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static void writeWebp(BufferedImage img, Path target) throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByMIMEType("image/webp");
        ImageWriter writer = writers.next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionType("Lossy");
        param.setCompressionQuality(QUALITY);
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(target.toFile())) {
            writer.setOutput(ios);
            writer.write(null, new IIOImage(img, null, null), param);
        } finally {
            writer.dispose();
        }
    }

    // reduce a pasos de la mitad (bilineal): mucho más nítido que un solo salto grande
    private static BufferedImage scale(BufferedImage src, int maxSide) {
        int w = src.getWidth(), h = src.getHeight();
        double ratio = Math.min(1.0, (double) maxSide / Math.max(w, h));
        int tw = Math.max(1, (int) Math.round(w * ratio));
        int th = Math.max(1, (int) Math.round(h * ratio));
        boolean alpha = src.getColorModel().hasAlpha();
        int type = alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;

        BufferedImage current = src;
        int cw = w, ch = h;
        do {
            cw = Math.max(tw, cw / 2);
            ch = Math.max(th, ch / 2);
            if (ratio == 1.0) { cw = w; ch = h; }
            BufferedImage next = new BufferedImage(cw, ch, type);
            Graphics2D g = next.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(current, 0, 0, cw, ch, null);
            g.dispose();
            current = next;
        } while (cw != tw || ch != th);
        return current;
    }

    // JPEG no admite transparencia: se pinta sobre blanco
    private static BufferedImage flatten(BufferedImage img) {
        if (!img.getColorModel().hasAlpha()) return img;
        BufferedImage rgb = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        g.drawImage(img, 0, 0, null);
        g.dispose();
        return rgb;
    }
}
