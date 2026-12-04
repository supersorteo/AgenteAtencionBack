package com.agente.atencion.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.time.LocalDateTime;

@Entity
@Table(name = "config_global")
@Data
public class ConfigGlobal {
    @Id
    private String clave;
    private String valor;
    @Column(name = "actualizado_en")
    private LocalDateTime actualizadoEn;
}
