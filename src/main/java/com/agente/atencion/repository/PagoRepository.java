package com.agente.atencion.repository;

import com.agente.atencion.entity.Pago;
import com.agente.atencion.entity.ProveedorPago;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PagoRepository extends JpaRepository<Pago, Long>, PagoRelectura {
    Optional<Pago> findByReferencia(String referencia);

    Optional<Pago> findByProveedorAndExternalId(ProveedorPago proveedor, String externalId);

    List<Pago> findByTenantIdOrderByCreadoAtDesc(String tenantId);

    List<Pago> findTop100ByOrderByCreadoAtDesc();

    List<Pago> findTop100ByEmailContainingIgnoreCaseOrderByCreadoAtDesc(String email);

    Optional<Pago> findFirstByProveedorAndPayloadContaining(ProveedorPago proveedor, String fragmento);

    List<Pago> findTop50ByEstadoAndCreadoAtBetweenOrderByCreadoAtDesc(
        com.agente.atencion.entity.EstadoPago estado, java.time.LocalDateTime desde, java.time.LocalDateTime hasta);

    @org.springframework.data.jpa.repository.Modifying
    @Query("DELETE FROM Pago p WHERE p.estado = com.agente.atencion.entity.EstadoPago.PENDIENTE AND p.creadoAt < :limite")
    int eliminarPendientesAnterioresA(@Param("limite") java.time.LocalDateTime limite);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Pago p WHERE p.referencia = :referencia")
    Optional<Pago> bloquearPorReferencia(@Param("referencia") String referencia);
}
