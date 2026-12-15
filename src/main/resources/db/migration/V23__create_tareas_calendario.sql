CREATE TABLE IF NOT EXISTS tareas_calendario (
    id                 BIGSERIAL    NOT NULL,
    turno_id           BIGINT       NOT NULL,
    tenant_id          VARCHAR(255) NOT NULL,
    evento_id          VARCHAR(64)  NOT NULL,
    estado             VARCHAR(20)  NOT NULL,
    intentos           INTEGER      NOT NULL,
    proximo_intento_at TIMESTAMP    NOT NULL,
    error              VARCHAR(500),
    creado_at          TIMESTAMP    NOT NULL,
    CONSTRAINT pk_tareas_calendario PRIMARY KEY (id),
    CONSTRAINT uq_tareas_calendario UNIQUE (turno_id)
);
CREATE INDEX IF NOT EXISTS idx_tareas_calendario_pendientes ON tareas_calendario (estado, proximo_intento_at);
