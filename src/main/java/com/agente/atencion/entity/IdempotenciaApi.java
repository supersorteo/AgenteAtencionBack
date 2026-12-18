package com.agente.atencion.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

@Entity
@Table(name = "idempotencia_api",
    uniqueConstraints = @UniqueConstraint(name = "uq_idempotencia_api", columnNames = {"api_key_id", "clave"}))
@Data
public class IdempotenciaApi {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "api_key_id", nullable = false)
    private Long apiKeyId;

    @Column(nullable = false, length = 64)
    private String clave;

    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    @Column(name = "turno_id", nullable = false)
    private Long turnoId;

    @Column(name = "creada_at", nullable = false)
    private LocalDateTime creadaAt;
}
