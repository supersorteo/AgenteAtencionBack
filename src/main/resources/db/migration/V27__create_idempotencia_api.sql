CREATE TABLE IF NOT EXISTS idempotencia_api (
    id           BIGSERIAL   NOT NULL,
    api_key_id   BIGINT      NOT NULL,
    clave        VARCHAR(64) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    turno_id     BIGINT      NOT NULL,
    creada_at    TIMESTAMP   NOT NULL,
    CONSTRAINT pk_idempotencia_api PRIMARY KEY (id),
    CONSTRAINT uq_idempotencia_api UNIQUE (api_key_id, clave)
);
