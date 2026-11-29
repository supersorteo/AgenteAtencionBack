package com.agente.atencion.service;

import com.agente.atencion.entity.TipoCodigo;
import com.agente.atencion.repository.BarberoRepository;
import com.agente.atencion.repository.GaleriaRepository;
import com.agente.atencion.repository.ServicioRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PlanLimitesService {

    private final TenantConfigService tenantConfig;
    private final BarberoRepository   barberoRepo;
    private final ServicioRepository  servicioRepo;
    private final GaleriaRepository   galeriaRepo;

    public PlanLimitesService(TenantConfigService tenantConfig,
                               BarberoRepository barberoRepo,
                               ServicioRepository servicioRepo,
                               GaleriaRepository galeriaRepo) {
        this.tenantConfig = tenantConfig;
        this.barberoRepo  = barberoRepo;
        this.servicioRepo = servicioRepo;
        this.galeriaRepo  = galeriaRepo;
    }

    public void validarNuevoBarbero(String tenantId) {
        TipoCodigo plan = plan(tenantId);
        if (plan.maxBarberos < 0) return;
        long usados = barberoRepo.countByTenantIdAndActivoTrue(tenantId);
        if (usados >= plan.maxBarberos)
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                "Tu plan " + nombre(plan) + " permite hasta " + plan.maxBarberos +
                " barberos. Contactanos para upgradear a Plan Profesional.");
    }

    public void validarNuevoServicio(String tenantId) {
        TipoCodigo plan = plan(tenantId);
        if (plan.maxServicios < 0) return;
        long usados = servicioRepo.countByTenantIdAndActivoTrue(tenantId);
        if (usados >= plan.maxServicios)
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                "Tu plan " + nombre(plan) + " permite hasta " + plan.maxServicios +
                " servicios. Contactanos para upgradear a Plan Profesional.");
    }

    public void validarNuevaFoto(String tenantId) {
        TipoCodigo plan = plan(tenantId);
        if (plan.maxFotos < 0) return;
        long usados = galeriaRepo.countByTenantIdAndActivoTrue(tenantId);
        if (usados >= plan.maxFotos)
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                "Tu plan " + nombre(plan) + " permite hasta " + plan.maxFotos +
                " fotos en la galería. Contactanos para upgradear a Plan Profesional.");
    }

    private TipoCodigo plan(String tenantId) {
        var tenant = tenantConfig.getTenant(tenantId);
        if (tenant == null)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Negocio no encontrado.");
        // NULL = demo o registro anterior a V10 → tratar como Emprendedor
        return tenant.getPlanTipo() != null ? tenant.getPlanTipo() : TipoCodigo.PLAN_EMPRENDEDOR;
    }

    private static String nombre(TipoCodigo plan) {
        return plan == TipoCodigo.PLAN_EMPRENDEDOR ? "Emprendedor" : "Profesional";
    }
}
