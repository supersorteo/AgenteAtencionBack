package com.agente.atencion.service;

import com.agente.atencion.entity.PlanPrecio;
import com.agente.atencion.entity.TipoCodigo;
import com.agente.atencion.repository.PlanPrecioRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class PlanPrecioInitializer {

    private final PlanPrecioRepository repo;

    public PlanPrecioInitializer(PlanPrecioRepository repo) {
        this.repo = repo;
    }

    @PostConstruct
    public void seedDefaults() {
        if (repo.count() > 0) return;

        Object[][] defaults = {
            { TipoCodigo.PLAN_EMPRENDEDOR, new BigDecimal("9.99"),  new BigDecimal("399"), new BigDecimal("9990") },
            { TipoCodigo.PLAN_PROFESIONAL, new BigDecimal("19.99"), new BigDecimal("799"), new BigDecimal("19990") },
        };

        for (Object[] row : defaults) {
            PlanPrecio p = new PlanPrecio();
            p.setTipo((TipoCodigo) row[0]);
            p.setPrecioUsd((BigDecimal) row[1]);
            p.setPrecioUyu((BigDecimal) row[2]);
            p.setPrecioArs((BigDecimal) row[3]);
            repo.save(p);
        }
    }
}
