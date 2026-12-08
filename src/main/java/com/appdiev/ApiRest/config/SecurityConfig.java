package com.appdiev.ApiRest.config;


import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAutenticationFilter jwtFilter;
    private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    private final CustomAccesDeniedHandler customAccesDeniedHandler;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth
                        // "/error" público: si no, un 404/405/500 llega al cliente disfrazado de 401 "token invalido"
                        // chat y devoluciones: exigen JWT; PrivateImageGuard valida además que sean del usuario
                        .requestMatchers("/uploads/support/**", "/uploads/returns/**",
                                "/thumbs/*/support/**", "/thumbs/*/returns/**").authenticated()
                        .requestMatchers( "/auth/**", "/uploads/**", "/thumbs/**", "/error").permitAll()
                        // el WebSocket valida el JWT en su propio handshake (?token=)
                        .requestMatchers("/ws/**").permitAll()
                        // posventa: bandeja de soporte, gestión de devoluciones y reembolsos manuales
                        .requestMatchers(HttpMethod.GET, "/support/conversations").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/returns").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/returns/*/approve", "/returns/*/reject").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/orders/*/refunds", "/orders/pickup/confirm").hasRole("ADMIN")
                        // puntos de recogida: todos los ven, solo el admin los gestiona
                        .requestMatchers(HttpMethod.GET, "/pickup-points/all").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/pickup-points").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/pickup-points/**").hasRole("ADMIN")
                        // solo lo que llama Mercado Pago es público; el checkout exige sesión
                        .requestMatchers(HttpMethod.POST, "/payment/webhook").permitAll()
                        .requestMatchers(HttpMethod.GET, "/payment/return/*").permitAll()
                        .requestMatchers(HttpMethod.DELETE, "/products/*", "/categories/*").hasRole("ADMIN")
                        // crear y editar catálogo: solo administradores
                        .requestMatchers(HttpMethod.POST, "/products", "/categories").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/products/**", "/categories/**").hasRole("ADMIN")
                        // inventario, cupones y configuración de la tienda
                        .requestMatchers("/inventory/**", "/coupons/**", "/admin/**", "/reports/**").hasRole("ADMIN")
                        // favoritos, reseñas y alertas son del cliente (el backend usa el usuario del token)
                        .requestMatchers(HttpMethod.PUT, "/settings/store").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/products/trash", "/categories/trash").hasRole("ADMIN")
                        // listado de todos los pedidos: solo administradores; GET /orders/user/{id} valida dueño o ADMIN en el servicio
                        .requestMatchers(HttpMethod.GET, "/orders").hasRole("ADMIN")
                        // cambiar el estado de un pedido: solo administradores (el envío lo hace una transportadora)
                        .requestMatchers(HttpMethod.PUT, "/orders/*/status").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/products/*/restore", "/categories/*/restore").hasRole("ADMIN")
                        // consumo de Geoapify del día: solo administradores; el resto de /geo/** exige sesión
                        .requestMatchers(HttpMethod.GET, "/geo/usage").hasRole("ADMIN")
                        .anyRequest().authenticated()
                        )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(jwtAuthenticationEntryPoint)
                        .accessDeniedHandler(customAccesDeniedHandler)

                )
                .sessionManagement(sesion -> sesion.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
