CREATE TABLE IF NOT EXISTS clientes_notas (
    id        BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(255) NOT NULL,
    nombre    VARCHAR(255) NOT NULL,
    notas     TEXT,
    CONSTRAINT uq_cliente_nota UNIQUE (tenant_id, nombre)
);
CREATE INDEX IF NOT EXISTS idx_clientes_notas_tenant ON clientes_notas(tenant_id);
