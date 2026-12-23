-- Horarios estructurados del negocio (días abiertos por tenant)
-- Solo existen filas para los días abiertos; días cerrados no tienen fila.
CREATE TABLE IF NOT EXISTS horarios_negocio (
    id          BIGSERIAL    NOT NULL,
    tenant_id   VARCHAR(255) NOT NULL,
    dia_semana  INTEGER      NOT NULL,
    hora_inicio VARCHAR(5)   NOT NULL,
    hora_fin    VARCHAR(5)   NOT NULL,
    CONSTRAINT pk_horarios_negocio PRIMARY KEY (id),
    CONSTRAINT uq_horario_negocio UNIQUE (tenant_id, dia_semana)
);
