CREATE TABLE IF NOT EXISTS api_keys (
    id            BIGSERIAL    NOT NULL,
    tenant_id     VARCHAR(100) NOT NULL,
    nombre        VARCHAR(60)  NOT NULL,
    prefijo       VARCHAR(16)  NOT NULL,
    key_hash      VARCHAR(64)  NOT NULL,
    activa        BOOLEAN      NOT NULL DEFAULT TRUE,
    creada_at     TIMESTAMP    NOT NULL,
    ultimo_uso_at TIMESTAMP,
    revocada_at   TIMESTAMP,
    CONSTRAINT pk_api_keys PRIMARY KEY (id),
    CONSTRAINT uq_api_keys_hash UNIQUE (key_hash)
);
CREATE INDEX IF NOT EXISTS idx_api_keys_tenant ON api_keys (tenant_id);
