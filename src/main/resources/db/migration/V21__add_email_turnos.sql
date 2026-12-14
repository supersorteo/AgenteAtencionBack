ALTER TABLE turnos ADD COLUMN IF NOT EXISTS email VARCHAR(120);
CREATE INDEX IF NOT EXISTS idx_correos_destinatario ON correos (destinatario, tipo, creado_at);
