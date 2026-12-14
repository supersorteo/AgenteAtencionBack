package com.agente.atencion.repository;

import com.agente.atencion.entity.Pago;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

class PagoRelecturaImpl implements PagoRelectura {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public void releer(Pago pago) {
        entityManager.refresh(pago);
    }
}
