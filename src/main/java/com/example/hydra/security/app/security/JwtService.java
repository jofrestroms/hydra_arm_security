package com.example.hydra.security.app.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

@Service
public class JwtService {

    private final SecretKey key;
    private final long accessExpMs;
    private final long refreshExpMs;

    public JwtService(
            @Value("${jwt.secret}") String secret,
            @Value("${jwt.access-expiration-ms:3600000}") long accessExpMs,
            @Value("${jwt.refresh-expiration-ms:604800000}") long refreshExpMs) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("Falta configurar la variable de entorno JWT_SECRET");
        }
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET debe tener al menos 32 bytes");
        }
        this.key = Keys.hmacShaKeyFor(bytes);
        this.accessExpMs = accessExpMs;
        this.refreshExpMs = refreshExpMs;
    }

    public long getAccessExpirationSeconds() {
        return accessExpMs / 1000;
    }

    public String generateAccessToken(String subject, String rol, String run, String nombre) {
        return build(subject, rol, run, nombre, "access", accessExpMs);
    }

    public String generateRefreshToken(String subject, String rol, String run, String nombre) {
        return build(subject, rol, run, nombre, "refresh", refreshExpMs);
    }

    private String build(String subject, String rol, String run, String nombre, String typ, long expMs) {
        Date now = new Date();
        return Jwts.builder()
                .subject(subject)
                .claim("rol", rol)
                .claim("run", run)
                .claim("nombre", nombre)
                .claim("typ", typ)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expMs))
                .signWith(key)
                .compact();
    }

    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
