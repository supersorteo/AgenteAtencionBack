CREATE TABLE IF NOT EXISTS google_conexiones (
    tenant_id     VARCHAR(255)  NOT NULL,
    refresh_token VARCHAR(2048) NOT NULL,
    conectado_at  TIMESTAMP     NOT NULL,
    CONSTRAINT pk_google_conexiones PRIMARY KEY (tenant_id)
);
