package com.appdiev.ApiRest.utils;


import com.appdiev.ApiRest.models.User;
import io.jsonwebtoken.security.Keys;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import io.jsonwebtoken.*;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Date;

@Component
public class JwtUtil {

    private final SecretKey key;

    public JwtUtil(@Value("${jwt.secret}") String secret) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public Claims getClaims(String token){
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
    public String extractUsername(String token){
        return getClaims(token).getSubject();
    }
    private boolean istokenExpired(String token){
        return getClaims(token).getExpiration().before(new Date());
    }

    // tokens viejos sin "tv" cuentan como versión 0
    public int tokenVersion(String token) {
        Object tv = getClaims(token).get("tv");
        return tv instanceof Number n ? n.intValue() : 0;
    }

    public boolean isTokenValid(String token, UserDetails userDetails) {
        String username = extractUsername(token);
        return username.equals(userDetails.getUsername()) && !istokenExpired(token);

    }

    // id de sesión del dispositivo (null en tokens viejos)
    public String sessionId(String token) {
        Object sid = getClaims(token).get("sid");
        return sid instanceof String s ? s : null;
    }

    public String generateToken(User user, String sessionId){
        long expirationMillis  = 1000 * 60 * 60 * 24;
        Date now  = new Date();
        Date expiry = new Date(now.getTime() + expirationMillis);
        return Jwts.builder()
                .subject(user.getEmail())
                .claim("tv", user.getTokenVersion())
                .claim("sid", sessionId)
                .issuedAt(now)
                .expiration(expiry)
                .signWith(key)
                .compact();
    }

    public String generateToken(User user){
        long expirationMillis  = 1000 * 60 * 60 * 24;
        Date now  = new Date();
        Date expiry = new Date(now.getTime() + expirationMillis);
        return Jwts.builder()
                .subject(user.getEmail())
                // versión de sesión: si el admin cambia permisos o cierra sesiones, deja de valer
                .claim("tv", user.getTokenVersion())
                .issuedAt(now)
                .expiration(expiry)
                .signWith(key)
                .compact();
    }
}
