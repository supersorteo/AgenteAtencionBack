-- Agregar PLAN_TRIAL a los CHECK constraints de tipo en codigos_invitacion y plan_precios
ALTER TABLE codigos_invitacion DROP CONSTRAINT IF EXISTS codigos_invitacion_tipo_check;
ALTER TABLE codigos_invitacion
    ADD CONSTRAINT codigos_invitacion_tipo_check
    CHECK (tipo IN ('PLAN_TRIAL', 'PLAN_EMPRENDEDOR', 'PLAN_PROFESIONAL'));

ALTER TABLE plan_precios DROP CONSTRAINT IF EXISTS plan_precios_tipo_check;
ALTER TABLE plan_precios
    ADD CONSTRAINT plan_precios_tipo_check
    CHECK (tipo IN ('PLAN_TRIAL', 'PLAN_EMPRENDEDOR', 'PLAN_PROFESIONAL'));
