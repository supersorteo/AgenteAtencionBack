package com.agente.atencion.service;

import com.agente.atencion.repository.*;
import com.agente.atencion.security.AuthCacheService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

@Service
public class DemoResetService {

    private static final String TENANT_ID = "barberia-demo";

    private final TurnoRepository turnoRepo;
    private final BloqueoHorarioRepository bloqueoRepo;
    private final UsuarioRepository usuarioRepo;
    private final DemoCredencialService demoCredenciales;
    private final TenantConfigService tenantConfigService;
    private final AuthCacheService authCache;
    private final PasswordEncoder encoder;

    public DemoResetService(TurnoRepository turnoRepo, BloqueoHorarioRepository bloqueoRepo,
                            UsuarioRepository usuarioRepo, DemoCredencialService demoCredenciales,
                            TenantConfigService tenantConfigService, AuthCacheService authCache,
                            PasswordEncoder encoder) {
        this.turnoRepo = turnoRepo;
        this.bloqueoRepo = bloqueoRepo;
        this.usuarioRepo = usuarioRepo;
        this.demoCredenciales = demoCredenciales;
        this.tenantConfigService = tenantConfigService;
        this.authCache = authCache;
        this.encoder = encoder;
    }

    @Transactional
    public void resetear() {
        // Solo eliminar datos de prueba — barberos, servicios y galería se conservan
        turnoRepo.deleteByTenantId(TENANT_ID);
        bloqueoRepo.deleteByTenantId(TENANT_ID);

        // Resetear contraseña admin → admin123
        usuarioRepo.findByTenantIdAndActivoTrue(TENANT_ID).stream()
            .filter(u -> "ADMIN".equals(u.getRol()))
            .findFirst()
            .ifPresent(admin -> {
                admin.setPassword(encoder.encode("admin123"));
                admin.setPasswordChangedAt(LocalDateTime.now(ZoneOffset.UTC)
                    .truncatedTo(ChronoUnit.SECONDS));
                usuarioRepo.save(admin);
                authCache.evict(admin.getUsername());
                demoCredenciales.actualizar(admin.getUsername(), "admin123");
            });

        tenantConfigService.evictTenant(TENANT_ID);
        tenantConfigService.evictNegocioConfig(TENANT_ID);
    }
}
