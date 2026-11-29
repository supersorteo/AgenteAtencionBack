-- ============================================================
-- V10 — Renombrar planes de duración a planes de capacidades
-- Mapping: PLAN_1M/3M → PLAN_EMPRENDEDOR, PLAN_6M/12M → PLAN_PROFESIONAL
-- ============================================================

-- Hibernate generó CHECK constraints con los valores viejos; hay que quitarlos
-- antes de los UPDATEs y recrearlos con los nuevos valores al final.

ALTER TABLE codigos_invitacion DROP CONSTRAINT IF EXISTS codigos_invitacion_tipo_check;
ALTER TABLE plan_precios        DROP CONSTRAINT IF EXISTS plan_precios_tipo_check;

-- codigos_invitacion
UPDATE codigos_invitacion
SET tipo = 'PLAN_EMPRENDEDOR'
WHERE tipo IN ('PLAN_1M', 'PLAN_3M');

UPDATE codigos_invitacion
SET tipo = 'PLAN_PROFESIONAL'
WHERE tipo IN ('PLAN_6M', 'PLAN_12M');

-- tenants
UPDATE tenants
SET plan_tipo = 'PLAN_EMPRENDEDOR'
WHERE plan_tipo IN ('PLAN_1M', 'PLAN_3M');

UPDATE tenants
SET plan_tipo = 'PLAN_PROFESIONAL'
WHERE plan_tipo IN ('PLAN_6M', 'PLAN_12M');

-- pagos
UPDATE pagos
SET tipo_plan = 'PLAN_EMPRENDEDOR'
WHERE tipo_plan IN ('PLAN_1M', 'PLAN_3M');

UPDATE pagos
SET tipo_plan = 'PLAN_PROFESIONAL'
WHERE tipo_plan IN ('PLAN_6M', 'PLAN_12M');

-- plan_precios (PK = tipo, reemplazar filas antiguas)
DELETE FROM plan_precios
WHERE tipo IN ('PLAN_1M', 'PLAN_3M', 'PLAN_6M', 'PLAN_12M');

INSERT INTO plan_precios (tipo, precio_usd, precio_uyu, precio_ars)
VALUES
    ('PLAN_EMPRENDEDOR', 9.99,  399, 9990),
    ('PLAN_PROFESIONAL', 19.99, 799, 19990)
ON CONFLICT (tipo) DO NOTHING;

-- Recrear los CHECK constraints con los nuevos valores
ALTER TABLE codigos_invitacion
    ADD CONSTRAINT codigos_invitacion_tipo_check
    CHECK (tipo IN ('PLAN_EMPRENDEDOR', 'PLAN_PROFESIONAL'));

ALTER TABLE plan_precios
    ADD CONSTRAINT plan_precios_tipo_check
    CHECK (tipo IN ('PLAN_EMPRENDEDOR', 'PLAN_PROFESIONAL'));
