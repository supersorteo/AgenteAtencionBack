CREATE TABLE IF NOT EXISTS correos (
    id                 BIGSERIAL    NOT NULL,
    tipo               VARCHAR(30)  NOT NULL,
    referencia         VARCHAR(64)  NOT NULL,
    destinatario       VARCHAR(120) NOT NULL,
    estado             VARCHAR(20)  NOT NULL,
    intentos           INTEGER      NOT NULL,
    proximo_intento_at TIMESTAMP    NOT NULL,
    error              VARCHAR(500),
    creado_at          TIMESTAMP    NOT NULL,
    enviado_at         TIMESTAMP,
    CONSTRAINT pk_correos PRIMARY KEY (id),
    CONSTRAINT uq_correos UNIQUE (tipo, referencia)
);
CREATE INDEX IF NOT EXISTS idx_correos_pendientes ON correos (estado, proximo_intento_at);
