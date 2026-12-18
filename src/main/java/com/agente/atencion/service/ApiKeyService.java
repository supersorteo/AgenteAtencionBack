package com.agente.atencion.service;

import com.agente.atencion.entity.ApiKey;
import com.agente.atencion.entity.Tenant;
import com.agente.atencion.repository.ApiKeyRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

@Service
public class ApiKeyService {

    public static final String PREFIJO_CLAVE = "crt_live_";
    public static final int MAXIMO_ACTIVAS = 5;
    static final int LARGO_PREFIJO_VISIBLE = PREFIJO_CLAVE.length() + 4;
    private static final int LARGO_MAXIMO_CLAVE = 100;
    private static final Duration INTERVALO_REGISTRO_USO = Duration.ofMinutes(1);

    public record ClaveCreada(ApiKey clave, String valor) {}

    private final ApiKeyRepository claves;
    private final TenantConfigService tenantConfigService;
    private final SecureRandom aleatorio = new SecureRandom();

    public ApiKeyService(ApiKeyRepository claves, TenantConfigService tenantConfigService) {
        this.claves = claves;
        this.tenantConfigService = tenantConfigService;
    }

    // El valor completo solo existe en esta respuesta: en la base queda únicamente su hash
    @Transactional
    public ClaveCreada crear(String tenantId, String nombre) {
        String limpio = nombre == null ? "" : nombre.trim();
        if (limpio.isEmpty() || limpio.length() > 60) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre debe tener entre 1 y 60 caracteres.");
        }
        Tenant tenant = tenantConfigService.getTenant(tenantId);
        if (tenant == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Negocio no encontrado.");
        if (SuscripcionService.DEMO_SLUG.equals(tenantId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "La barbería demo no puede crear claves.");
        }
        if (SuscripcionService.estado(tenant) != SuscripcionService.EstadoAcceso.ACTIVO) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Barbería desactivada");
        }
        if (claves.countByTenantIdAndActivaTrue(tenantId) >= MAXIMO_ACTIVAS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Se alcanzó el máximo de " + MAXIMO_ACTIVAS + " claves activas. Revocá alguna antes de crear otra.");
        }
        byte[] bytes = new byte[32];
        aleatorio.nextBytes(bytes);
        String valor = PREFIJO_CLAVE + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        ApiKey clave = new ApiKey();
        clave.setTenantId(tenantId);
        clave.setNombre(limpio);
        clave.setPrefijo(valor.substring(0, LARGO_PREFIJO_VISIBLE));
        clave.setKeyHash(hash(valor));
        clave.setActiva(true);
        clave.setCreadaAt(LocalDateTime.now());
        return new ClaveCreada(claves.save(clave), valor);
    }

    @Transactional
    public Optional<ApiKey> validar(String valor) {
        if (valor == null || valor.length() > LARGO_MAXIMO_CLAVE || !valor.startsWith(PREFIJO_CLAVE)) {
            return Optional.empty();
        }
        Optional<ApiKey> encontrada = claves.findByKeyHash(hash(valor))
            .filter(c -> c.isActiva() && c.getRevocadaAt() == null);
        encontrada.ifPresent(this::registrarUso);
        return encontrada;
    }

    @Transactional(readOnly = true)
    public List<ApiKey> listar(String tenantId) {
        return claves.findByTenantIdOrderByCreadaAtDesc(tenantId);
    }

    @Transactional
    public void revocar(String tenantId, Long id) {
        ApiKey clave = claves.findByIdAndTenantId(id, tenantId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Clave no encontrada."));
        if (clave.getRevocadaAt() != null) return;
        clave.setActiva(false);
        clave.setRevocadaAt(LocalDateTime.now());
        claves.save(clave);
    }

    // Escribir en cada petición cargaría la base sin valor; con un minuto de resolución alcanza para auditar
    private void registrarUso(ApiKey clave) {
        LocalDateTime ahora = LocalDateTime.now();
        if (clave.getUltimoUsoAt() == null || Duration.between(clave.getUltimoUsoAt(), ahora).compareTo(INTERVALO_REGISTRO_USO) >= 0) {
            clave.setUltimoUsoAt(ahora);
            claves.save(clave);
        }
    }

    static String hash(String valor) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(valor.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
