-- Código de renovación específico por tenant (distinto a código de invitación genérico)
ALTER TABLE codigos_invitacion ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(255);
