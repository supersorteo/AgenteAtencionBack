package com.agente.atencion.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

@Entity
@Table(name = "google_conexiones")
@Data
public class GoogleConexion {
    @Id
    @Column(name = "tenant_id")
    private String tenantId;

    @Column(name = "refresh_token", nullable = false, length = 2048)
    private String refreshToken;

    @Column(name = "conectado_at", nullable = false)
    private LocalDateTime conectadoAt;
}
