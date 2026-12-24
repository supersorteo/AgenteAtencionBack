package com.agente.atencion.controller;

import com.agente.atencion.entity.HorarioNegocio;
import com.agente.atencion.entity.NegocioConfig;
import com.agente.atencion.entity.TipoCodigo;
import com.agente.atencion.repository.HorarioNegocioRepository;
import com.agente.atencion.repository.NegocioConfigRepository;
import com.agente.atencion.repository.TenantRepository;
import com.agente.atencion.security.UsuarioAutenticado;
import com.agente.atencion.service.SuscripcionService;
import com.agente.atencion.service.TenantClockService;
import com.agente.atencion.service.TenantConfigService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/config")
public class NegocioConfigController {

    @Autowired private NegocioConfigRepository repo;
    @Autowired private TenantRepository tenantRepo;
    @Autowired private TenantClockService tenantClockService;
    @Autowired private TenantConfigService tenantConfigService;
    @Autowired private HorarioNegocioRepository horarioNegocioRepo;

    @GetMapping("/{tenantId}")
    public ResponseEntity<?> get(@PathVariable String tenantId, Authentication auth) {
        return tenantRepo.findById(tenantId)
            .map(tenant -> {
                SuscripcionService.EstadoAcceso estado = SuscripcionService.estado(tenant);
                if (estado == SuscripcionService.EstadoAcceso.VENCIDO) {
                    boolean esAdmin = auth != null
                        && auth.getPrincipal() instanceof UsuarioAutenticado u
                        && tenantId.equals(u.tenantId())
                        && "ADMIN".equals(u.rol());
                    if (esAdmin) {
                        // Admin autenticado en modo lectura — retorna config con flag
                        return repo.findById(tenantId)
                            .map(c -> {
                                enrichConfig(c, tenant);
                                c.setModoLectura(true);
                                return ResponseEntity.ok((Object) c);
                            })
                            .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).build());
                    } else {
                        // Visita pública (landing) — deshabilitar reservas
                        String pais = repo.findById(tenantId)
                            .map(c -> c.getPaisCodigo()).orElse("UY");
                        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                            .body((Object) Map.of(
                                "error", "Suscripción vencida",
                                "code", "SUBSCRIPTION_EXPIRED",
                                "nombre", tenant.getNombre() != null ? tenant.getNombre() : "",
                                "paisCodigo", pais != null ? pais : "UY"
                            ));
                    }
                }
                if (estado != SuscripcionService.EstadoAcceso.ACTIVO) {
                    return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body((Object) Map.of("error", "Barbería desactivada", "code", "TENANT_INACTIVE"));
                }
                return repo.findById(tenantId)
                    .map(c -> {
                        enrichConfig(c, tenant);
                        return ResponseEntity.ok((Object) c);
                    })
                    .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).build());
            })
            .orElse(ResponseEntity.notFound().build());
    }

    private void enrichConfig(NegocioConfig c, com.agente.atencion.entity.Tenant tenant) {
        TipoCodigo planTipo = tenant.getPlanTipo();
        boolean trial = (planTipo == null || planTipo.esTrial());
        c.setEsTrial(trial);
        if (trial) {
            String obj = tenant.getPlanObjetivo();
            if ("PLAN_PROFESIONAL".equals(obj)) c.setPlanNombre("Prueba Plan Profesional");
            else if ("PLAN_EMPRENDEDOR".equals(obj)) c.setPlanNombre("Prueba Plan Emprendedor");
            else c.setPlanNombre("Período de prueba");
        } else {
            c.setPlanNombre(planTipo == TipoCodigo.PLAN_EMPRENDEDOR ? "Plan Emprendedor" : "Plan Profesional");
        }
        int diasTotal = trial ? 14 : (planTipo.meses * 30);
        c.setDiasTotalesPeriodo(diasTotal);
        if (tenant.getFechaVencimientoSuscripcion() != null) {
            long dias = ChronoUnit.DAYS.between(LocalDate.now(), tenant.getFechaVencimientoSuscripcion());
            c.setDiasRestantes((int) dias);
        }
    }

    @PutMapping("/{tenantId}")
    public ResponseEntity<NegocioConfig> save(@PathVariable String tenantId,
                                               @jakarta.validation.Valid @RequestBody NegocioConfig config,
                                               Authentication auth) {
        if (!(auth.getPrincipal() instanceof UsuarioAutenticado u)
                || !tenantId.equals(u.tenantId())
                || !"ADMIN".equals(u.rol())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        config.setTenantId(tenantId);
        NegocioConfig saved = repo.save(config);
        tenantClockService.invalidate(tenantId);
        tenantConfigService.evictNegocioConfig(tenantId);
        return ResponseEntity.ok(saved);
    }

    @GetMapping("/{tenantId}/horario-negocio")
    public ResponseEntity<List<HorarioNegocio>> getHorarioNegocio(@PathVariable String tenantId) {
        return ResponseEntity.ok(horarioNegocioRepo.findByTenantId(tenantId));
    }

    @PutMapping("/{tenantId}/horario-negocio")
    @Transactional
    public ResponseEntity<List<HorarioNegocio>> setHorarioNegocio(
            @PathVariable String tenantId,
            @RequestBody List<@Valid HorarioNegocio> dias,
            Authentication auth) {
        boolean esSuperAdmin = auth != null
            && auth.getPrincipal() instanceof UsuarioAutenticado u
            && "SUPER_ADMIN".equals(u.rol());
        boolean esAdmin = auth != null
            && auth.getPrincipal() instanceof UsuarioAutenticado u2
            && tenantId.equals(u2.tenantId())
            && "ADMIN".equals(u2.rol());
        if (!esAdmin && !esSuperAdmin)
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        // ADMINs regulares no pueden escribir sobre el tenant demo
        if (esAdmin && !esSuperAdmin && SuscripcionService.DEMO_SLUG.equals(tenantId))
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        horarioNegocioRepo.deleteByTenantId(tenantId);
        dias.forEach(d -> { d.setId(null); d.setTenantId(tenantId); });
        return ResponseEntity.ok(horarioNegocioRepo.saveAll(dias));
    }
}
