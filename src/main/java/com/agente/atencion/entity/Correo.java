package com.agente.atencion.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

@Entity
@Table(name = "correos",
    uniqueConstraints = @UniqueConstraint(name = "uq_correos", columnNames = {"tipo", "referencia"}))
@Data
public class Correo {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TipoCorreo tipo;

    @Column(nullable = false, length = 64)
    private String referencia;

    @Column(nullable = false, length = 120)
    private String destinatario;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoCorreo estado;

    @Column(nullable = false)
    private int intentos;

    @Column(name = "proximo_intento_at", nullable = false)
    private LocalDateTime proximoIntentoAt;

    @Column(length = 500)
    private String error;

    @Column(name = "creado_at", nullable = false)
    private LocalDateTime creadoAt;

    @Column(name = "enviado_at")
    private LocalDateTime enviadoAt;
}
