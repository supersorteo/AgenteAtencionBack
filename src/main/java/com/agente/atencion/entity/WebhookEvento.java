package com.agente.atencion.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

@Entity
@Table(name = "webhook_eventos",
    uniqueConstraints = @UniqueConstraint(name = "uq_webhook_eventos", columnNames = {"proveedor", "event_id"}))
@Data
public class WebhookEvento {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProveedorPago proveedor;

    @Column(name = "event_id", nullable = false, length = 150)
    private String eventId;

    @Column(length = 60)
    private String tipo;

    @Column(name = "recurso_id", length = 100)
    private String recursoId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoWebhook estado;

    @Column(nullable = false)
    private int intentos;

    @Column(length = 500)
    private String error;

    @Column(name = "recibido_at", nullable = false)
    private LocalDateTime recibidoAt;

    @Column(name = "actualizado_at", nullable = false)
    private LocalDateTime actualizadoAt;
}
