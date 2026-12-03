-- ============================================================
-- V11 — Seed usuario barbero demo + credenciales para display
-- Hash BCrypt pre-computado de 'barbero123' con 10 rounds
-- (evita dependencia de pgcrypto que puede no estar instalado)
-- ============================================================

-- Crear un barbero demo si no existe ninguno activo en barberia-demo
INSERT INTO barberos (tenant_id, nombre, especialidad, activo)
SELECT 'barberia-demo', 'Marco Demo', 'Corte y barba', true
WHERE NOT EXISTS (
    SELECT 1 FROM barberos WHERE tenant_id = 'barberia-demo' AND activo = true
);

-- Crear usuario 'barbero' vinculado al primer barbero activo de la demo
-- Solo inserta si el username 'barbero' no existe (username es global-unique)
INSERT INTO usuarios (username, password, tenant_id, rol, barbero_id, activo)
SELECT
    'barbero',
    '$2b$10$2L3O8sZbBGvGAO/fEFnHFutXY/Ypa9t9FqV6LwjX4xTm9k2TolSNa',
    'barberia-demo',
    'BARBERO',
    b.id,
    true
FROM barberos b
WHERE b.tenant_id = 'barberia-demo' AND b.activo = true
  AND NOT EXISTS (SELECT 1 FROM usuarios WHERE username = 'barbero')
ORDER BY b.id
LIMIT 1;

-- Guardar credenciales en plaintext para mostrarlas en el login de la demo
INSERT INTO demo_credenciales (tenant_id, username, password)
VALUES ('barberia-demo-barbero', 'barbero', 'barbero123')
ON CONFLICT (tenant_id) DO NOTHING;
