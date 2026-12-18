package com.agente.atencion.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

@Entity
@Table(name = "api_keys",
    uniqueConstraints = @UniqueConstraint(name = "uq_api_keys_hash", columnNames = "key_hash"))
@Data
public class ApiKey {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false, length = 100)
    private String tenantId;

    @Column(nullable = false, length = 60)
    private String nombre;

    @Column(nullable = false, length = 16)
    private String prefijo;

    @JsonIgnore
    @Column(name = "key_hash", nullable = false, length = 64)
    private String keyHash;

    @Column(nullable = false)
    private boolean activa = true;

    @Column(name = "creada_at", nullable = false)
    private LocalDateTime creadaAt;

    @Column(name = "ultimo_uso_at")
    private LocalDateTime ultimoUsoAt;

    @Column(name = "revocada_at")
    private LocalDateTime revocadaAt;
}
