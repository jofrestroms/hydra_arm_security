package com.example.hydra.security.app.controller;

import com.example.hydra.security.app.Services.EncryptionService;
import com.example.hydra.security.app.security.JwtService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@CrossOrigin(origins = "*")
public class AuthController {

    private static final Logger log = LoggerFactory.getLogger(AuthController.class);
    private static final String ERROR_DESCIFRADO = "Error, no se pudo desencriptar";

    private final EncryptionService encryptionService;
    private final JwtService jwtService;
    private final ObjectMapper objectMapper;
    private final RestClient http = RestClient.create();
    private final String crudBaseUrl;

    public AuthController(EncryptionService encryptionService, JwtService jwtService,
            ObjectMapper objectMapper,
            @Value("${app.crud.base-url:https://hydra-crud.onrender.com/api}") String crudBaseUrl) {
        this.encryptionService = encryptionService;
        this.jwtService = jwtService;
        this.objectMapper = objectMapper;
        this.crudBaseUrl = crudBaseUrl.endsWith("/")
                ? crudBaseUrl.substring(0, crudBaseUrl.length() - 1)
                : crudBaseUrl;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest req) {
        if (req == null || req.email == null || req.password == null) {
            return ResponseEntity.badRequest().body(error("Debes enviar email y password"));
        }

        JsonNode encontrado = null;
        for (JsonNode emp : listar("/empleados")) {
            if (coincide(texto(emp, "correo"), req.email, true)) {
                encontrado = emp;
                break;
            }
        }

        if (encontrado == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(error("Correo o contrasena incorrectos"));
        }
        if (!coincide(texto(encontrado, "password"), req.password, false)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(error("Correo o contrasena incorrectos"));
        }

        String rol = rolDe(encontrado.path("rolIdRol").asInt(-1));
        String run = texto(encontrado, "run");
        String nombre = nombreCompleto(encontrado);

        String accessToken = jwtService.generateAccessToken(req.email, rol, run, nombre);
        String refreshToken = jwtService.generateRefreshToken(req.email, rol, run, nombre);

        Map<String, Object> body = respuesta(accessToken, refreshToken, rol);
        body.put("run", run);
        JsonNode sucursal = encontrado.path("sucursalIdSucursal");
        if (sucursal.isNumber()) {
            body.put("sucursal", sucursal.asInt());
        }
        return ResponseEntity.ok(body);
    }

    @PostMapping("/refresh")
    public ResponseEntity<?> refresh(@RequestBody RefreshRequest req) {
        if (req == null || req.refreshToken == null || req.refreshToken.isBlank()) {
            return ResponseEntity.badRequest().body(error("Falta el refreshToken"));
        }
        try {
            Claims claims = jwtService.parse(req.refreshToken);
            if (!"refresh".equals(claims.get("typ"))) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(error("Token invalido"));
            }
            String email = claims.getSubject();
            String rol = claims.get("rol", String.class);
            String run = claims.get("run", String.class);
            String nombre = claims.get("nombre", String.class);

            String accessToken = jwtService.generateAccessToken(email, rol, run, nombre);
            String refreshToken = jwtService.generateRefreshToken(email, rol, run, nombre);

            Map<String, Object> body = respuesta(accessToken, refreshToken, rol);
            body.put("run", run);
            return ResponseEntity.ok(body);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(error("Refresh token invalido o vencido"));
        }
    }

    @PostMapping("/login-paciente")
    public ResponseEntity<?> loginPaciente(@RequestBody LoginPacienteRequest req) {
        if (req == null || req.run == null || req.password == null) {
            return ResponseEntity.badRequest().body(error("Debes enviar run y password"));
        }

        JsonNode encontrado = null;
        for (JsonNode paciente : listar("/pacientes")) {
            if (coincide(texto(paciente, "runP"), req.run, false)) {
                encontrado = paciente;
                break;
            }
        }

        if (encontrado == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(error("RUN o contrasena incorrectos"));
        }
        if (!coincide(texto(encontrado, "password"), req.password, false)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(error("RUN o contrasena incorrectos"));
        }

        String run = texto(encontrado, "runP");
        String nombre = nombreCompleto(encontrado);
        String accessToken = jwtService.generateAccessToken(run, "PACIENTE", run, nombre);
        String refreshToken = jwtService.generateRefreshToken(run, "PACIENTE", run, nombre);

        Map<String, Object> body = respuesta(accessToken, refreshToken, "PACIENTE");
        body.put("run", run);
        return ResponseEntity.ok(body);
    }

    @PostMapping("/login-familiar")
    public ResponseEntity<?> loginFamiliar(@RequestBody LoginFamiliarRequest req) {
        if (req == null || req.run == null || req.password == null) {
            return ResponseEntity.badRequest().body(error("Debes enviar run y password"));
        }

        JsonNode encontrado = null;
        for (JsonNode familiar : listar("/familiares")) {
            if (coincide(texto(familiar, "run"), req.run, false)) {
                encontrado = familiar;
                break;
            }
        }

        if (encontrado == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(error("RUN o contrasena incorrectos"));
        }
        if (!coincide(texto(encontrado, "password"), req.password, false)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(error("RUN o contrasena incorrectos"));
        }

        String run = texto(encontrado, "run");
        String nombre = nombreCompleto(encontrado);
        String accessToken = jwtService.generateAccessToken(run, "FAMILIAR", run, nombre);
        String refreshToken = jwtService.generateRefreshToken(run, "FAMILIAR", run, nombre);

        Map<String, Object> body = respuesta(accessToken, refreshToken, "FAMILIAR");
        body.put("run", run);
        return ResponseEntity.ok(body);
    }

    private List<JsonNode> listar(String ruta) {
        String cuerpo;
        try {
            cuerpo = http.get()
                    .uri(crudBaseUrl + ruta)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(String.class);
        } catch (Exception e) {
            log.warn("Auth: no se pudo consultar {}: {}", ruta, e.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Servicio de datos no disponible");
        }
        if (cuerpo == null || cuerpo.isBlank()) {
            return List.of();
        }
        try {
            JsonNode raiz = objectMapper.readTree(cuerpo);
            if (raiz.isArray()) {
                List<JsonNode> salida = new ArrayList<>();
                raiz.forEach(salida::add);
                return salida;
            }
            JsonNode embedded = raiz.path("_embedded");
            if (embedded.isObject()) {
                Iterator<JsonNode> campos = embedded.elements();
                if (campos.hasNext()) {
                    JsonNode arreglo = campos.next();
                    if (arreglo.isArray()) {
                        List<JsonNode> salida = new ArrayList<>();
                        arreglo.forEach(salida::add);
                        return salida;
                    }
                }
            }
            return List.of();
        } catch (Exception e) {
            log.warn("Auth: respuesta invalida desde {}: {}", ruta, e.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Respuesta invalida del servicio de datos");
        }
    }

    private Map<String, Object> respuesta(String accessToken, String refreshToken, String rol) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("accessToken", accessToken);
        body.put("refreshToken", refreshToken);
        body.put("tokenType", "Bearer");
        body.put("expiresIn", jwtService.getAccessExpirationSeconds());
        body.put("role", rol);
        return body;
    }

    private Map<String, Object> error(String mensaje) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", mensaje);
        body.put("message", mensaje);
        return body;
    }

    private boolean coincide(String almacenado, String valor, boolean ignorarMayusculas) {
        if (almacenado == null || valor == null) {
            return false;
        }
        String descifrado = encryptionService.Desencriptar(almacenado);
        String candidato = descifrado == null || descifrado.startsWith(ERROR_DESCIFRADO)
                ? almacenado
                : descifrado;
        return ignorarMayusculas
                ? candidato.equalsIgnoreCase(valor)
                : candidato.equals(valor);
    }

    private String texto(JsonNode nodo, String campo) {
        if (nodo == null) {
            return null;
        }
        JsonNode valor = nodo.path(campo);
        return valor.isMissingNode() || valor.isNull() ? null : valor.asText(null);
    }

    private String nombreCompleto(JsonNode nodo) {
        String nombre = texto(nodo, "nombre");
        String apellido = texto(nodo, "apellidoPaterno");
        String completo = ((nombre == null ? "" : nombre) + " " + (apellido == null ? "" : apellido)).trim();
        return completo.isBlank() ? null : completo;
    }

    private String rolDe(int rolIdRol) {
        return switch (rolIdRol) {
            case 1 -> "ADMIN";
            case 2 -> "MEDICO";
            case 3 -> "AUTORIZADOR";
            case 4 -> "CUIDADOR";
            default -> "DESCONOCIDO";
        };
    }

    public static class LoginRequest {
        public String email;
        public String password;
        public String rol;
        public String runP;
    }

    public static class RefreshRequest {
        public String refreshToken;
    }

    public static class LoginPacienteRequest {
        public String run;
        public String password;
    }

    public static class LoginFamiliarRequest {
        public String run;
        public String password;
    }
}
