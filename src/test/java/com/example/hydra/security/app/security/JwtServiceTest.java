package com.example.hydra.security.app.security;

import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JwtServiceTest {

    private final JwtService jwtService = new JwtService(
            "secreto-de-prueba-con-al-menos-32-caracteres", 3600000L, 604800000L);

    @Test
    void accessTokenConservaClaims() {
        String token = jwtService.generateAccessToken("admin@hydra.cl", "ADMIN", "run-enc", "Admin Test");

        Claims claims = jwtService.parse(token);

        assertEquals("admin@hydra.cl", claims.getSubject());
        assertEquals("ADMIN", claims.get("rol", String.class));
        assertEquals("run-enc", claims.get("run", String.class));
        assertEquals("access", claims.get("typ", String.class));
    }

    @Test
    void refreshTokenConservaRunYNombre() {
        String token = jwtService.generateRefreshToken("run-enc", "PACIENTE", "run-enc", "Paciente Test");

        Claims claims = jwtService.parse(token);

        assertEquals("refresh", claims.get("typ", String.class));
        assertEquals("PACIENTE", claims.get("rol", String.class));
        assertEquals("run-enc", claims.get("run", String.class));
        assertEquals("Paciente Test", claims.get("nombre", String.class));
    }
}
