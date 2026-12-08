package com.appdiev.ApiRest.config;

import com.appdiev.ApiRest.services.support.SupportSocketHub;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

// ws://host:3000/ws/support?token=<JWT>: el token se valida en el handshake
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final SupportSocketHub hub;

    public WebSocketConfig(SupportSocketHub hub) {
        this.hub = hub;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        // app nativa: no envía Origin de navegador
        registry.addHandler(hub, "/ws/support").addInterceptors(hub.handshake()).setAllowedOriginPatterns("*");
    }
}
