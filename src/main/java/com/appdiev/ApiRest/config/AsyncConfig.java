package com.appdiev.ApiRest.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

// las notificaciones push se envían en segundo plano para no frenar el webhook ni las respuestas
@Configuration
@EnableAsync
@org.springframework.scheduling.annotation.EnableScheduling
public class AsyncConfig {
}
