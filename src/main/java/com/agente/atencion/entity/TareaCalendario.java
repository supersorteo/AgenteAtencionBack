package com.agente.atencion.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

@Entity
@Table(name = "tareas_calendario",
    uniqueConstraints = @UniqueConstraint(name = "uq_tareas_calendario", columnNames = {"turno_id", "accion"}))
@Data
public class TareaCalendario {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "turno_id", nullable = false)
    private Long turnoId;

    @Column(name = "tenant_id", nullable = false)
    private String tenantId;

    @Column(name = "evento_id", nullable = false, length = 64)
    private String eventoId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private AccionCalendario accion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoTarea estado;

    @Column(nullable = false)
    private int intentos;

    @Column(name = "proximo_intento_at", nullable = false)
    private LocalDateTime proximoIntentoAt;

    @Column(length = 500)
    private String error;

    @Column(name = "creado_at", nullable = false)
    private LocalDateTime creadoAt;
}
