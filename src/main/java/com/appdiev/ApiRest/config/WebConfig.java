package com.appdiev.ApiRest.config;

import com.appdiev.ApiRest.utils.ImageStorage;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.concurrent.TimeUnit;


@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final PrivateImageGuard privateImages;

    public WebConfig(PrivateImageGuard privateImages) {
        this.privateImages = privateImages;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // originales privados: solo el dueño o un admin; a los demás 404 (no se revela si existe)
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                String uri = URLDecoder.decode(request.getRequestURI(), StandardCharsets.UTF_8);
                String relative = uri.substring(uri.indexOf("/uploads/") + "/uploads/".length());
                if (privateImages.canRead(relative)) return true;
                response.setStatus(HttpServletResponse.SC_NOT_FOUND);
                return false;
            }
        }).addPathPatterns("/uploads/support/**", "/uploads/returns/**");
    }
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry){
        // cada imagen subida recibe un nombre único: si cambia, cambia la URL. Por eso el original
        // se puede cachear mucho tiempo; el ETag permite revalidar con 304 sin volver a descargarlo.
        // Chat y devoluciones (rutas no adivinables) se cachean solo en el dispositivo (private).
        for (String folder : ImageStorage.PRIVATE_FOLDERS) {
            registry.addResourceHandler("/uploads/" + folder + "/**")
                    .addResourceLocations("file:uploads/" + folder + "/")
                    .setCacheControl(CacheControl.maxAge(7, TimeUnit.DAYS).cachePrivate())
                    .setEtagGenerator(ImageStorage::etag);
        }
        registry
                .addResourceHandler("/uploads/**")
                .addResourceLocations("file:uploads/")
                .setCacheControl(CacheControl.maxAge(30, TimeUnit.DAYS).cachePublic())
                .setEtagGenerator(ImageStorage::etag);
    }
}
