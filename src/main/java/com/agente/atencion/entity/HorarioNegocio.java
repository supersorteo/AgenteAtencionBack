package com.agente.atencion.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.Data;

@Entity
@Table(name = "horarios_negocio")
@Data
public class HorarioNegocio {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String tenantId;
    @Min(1) @Max(7)
    private Integer diaSemana;
    @Pattern(regexp = "^([01]?\\d|2[0-3]):[0-5]\\d$", message = "formato HH:mm")
    private String horaInicio;
    @Pattern(regexp = "^([01]?\\d|2[0-3]):[0-5]\\d$", message = "formato HH:mm")
    private String horaFin;
}
