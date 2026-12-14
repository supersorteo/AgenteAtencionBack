CREATE TABLE IF NOT EXISTS webhook_eventos (
    id             BIGSERIAL    NOT NULL,
    proveedor      VARCHAR(20)  NOT NULL,
    event_id       VARCHAR(150) NOT NULL,
    tipo           VARCHAR(60),
    recurso_id     VARCHAR(100),
    estado         VARCHAR(20)  NOT NULL,
    intentos       INTEGER      NOT NULL,
    error          VARCHAR(500),
    recibido_at    TIMESTAMP    NOT NULL,
    actualizado_at TIMESTAMP    NOT NULL,
    CONSTRAINT pk_webhook_eventos PRIMARY KEY (id),
    CONSTRAINT uq_webhook_eventos UNIQUE (proveedor, event_id)
);
