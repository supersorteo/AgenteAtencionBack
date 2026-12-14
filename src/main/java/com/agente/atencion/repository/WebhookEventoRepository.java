package com.agente.atencion.repository;

import com.agente.atencion.entity.ProveedorPago;
import com.agente.atencion.entity.WebhookEvento;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

public interface WebhookEventoRepository extends JpaRepository<WebhookEvento, Long> {
    Optional<WebhookEvento> findByProveedorAndEventId(ProveedorPago proveedor, String eventId);

    @Transactional
    @Modifying
    @Query("UPDATE WebhookEvento e SET e.intentos = e.intentos + 1, e.actualizadoAt = :ahora WHERE e.id = :id")
    void sumarIntento(@Param("id") Long id, @Param("ahora") LocalDateTime ahora);

    @Transactional
    @Modifying
    @Query("UPDATE WebhookEvento e SET e.estado = com.agente.atencion.entity.EstadoWebhook.PROCESADO, "
        + "e.error = null, e.actualizadoAt = :ahora WHERE e.id = :id")
    void marcarProcesado(@Param("id") Long id, @Param("ahora") LocalDateTime ahora);

    @Transactional
    @Modifying
    @Query("UPDATE WebhookEvento e SET e.estado = com.agente.atencion.entity.EstadoWebhook.FALLIDO, "
        + "e.error = :error, e.actualizadoAt = :ahora "
        + "WHERE e.id = :id AND e.estado <> com.agente.atencion.entity.EstadoWebhook.PROCESADO")
    void marcarFallido(@Param("id") Long id, @Param("error") String error, @Param("ahora") LocalDateTime ahora);
}
