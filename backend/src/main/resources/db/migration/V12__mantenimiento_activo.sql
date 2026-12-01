-- =====================================================================
-- V12: Mantenimiento (CRUD) de catalogos y usuarios
--
-- Los catalogos (area, sede, sociedad, categoria de activo) y los usuarios
-- no se borran: se desactivan. Un registro desactivado deja de aparecer en
-- las listas para nuevos registros, pero los activos, actas y movimientos
-- que ya lo usan lo conservan (integridad referencial e historial).
-- Un usuario desactivado no puede iniciar sesion.
--
-- Se aplica sola al arrancar la API (Flyway). Idempotente.
-- =====================================================================

ALTER TABLE area             ADD COLUMN IF NOT EXISTS activo boolean NOT NULL DEFAULT true;
ALTER TABLE sede             ADD COLUMN IF NOT EXISTS activo boolean NOT NULL DEFAULT true;
ALTER TABLE sociedad         ADD COLUMN IF NOT EXISTS activo boolean NOT NULL DEFAULT true;
ALTER TABLE categoria_activo ADD COLUMN IF NOT EXISTS activo boolean NOT NULL DEFAULT true;
ALTER TABLE usuario          ADD COLUMN IF NOT EXISTS activo boolean NOT NULL DEFAULT true;

COMMENT ON COLUMN usuario.activo IS 'false = cuenta desactivada: no puede iniciar sesion ni recibir activos';
