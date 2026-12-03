-- ============================================================
-- V11 — Seed usuario barbero demo + credenciales para display
-- ============================================================

-- pgcrypto necesario para generar el hash BCrypt compatible con Spring Security
CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- Crear un barbero demo si no existe ninguno activo en barberia-demo
INSERT INTO barberos (tenant_id, nombre, especialidad, activo)
SELECT 'barberia-demo', 'Marco Demo', 'Corte y barba', true
WHERE NOT EXISTS (
    SELECT 1 FROM barberos WHERE tenant_id = 'barberia-demo' AND activo = true
);

-- Crear usuario 'barbero' vinculado al primer barbero activo de la demo
-- Solo inserta si el username no existe en ningún tenant (username es global-unique)
INSERT INTO usuarios (username, password, tenant_id, rol, barbero_id, activo)
SELECT
    'barbero',
    crypt('barbero123', gen_salt('bf', 10)),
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
