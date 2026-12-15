ALTER TABLE tareas_calendario ADD COLUMN IF NOT EXISTS accion VARCHAR(10) NOT NULL DEFAULT 'CREAR';
ALTER TABLE tareas_calendario DROP CONSTRAINT IF EXISTS uq_tareas_calendario;
ALTER TABLE tareas_calendario ADD CONSTRAINT uq_tareas_calendario UNIQUE (turno_id, accion);
