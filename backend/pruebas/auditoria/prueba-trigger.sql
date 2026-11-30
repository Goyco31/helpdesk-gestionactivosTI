-- =====================================================================
-- Prueba del trigger de auditoria (migracion V11, que Flyway aplica al arrancar la API).
-- Ejecutar en DBeaver (Alt+X).
-- Todo corre dentro de una transaccion que termina en ROLLBACK:
-- no deja datos de prueba en la base.
-- =====================================================================
BEGIN;

-- La API fija estos valores en cada conexion (AuditoriaDataSource)
SELECT set_config('app.usuario', 'prueba.auditoria@terpel.pe', true),
       set_config('app.ip', '190.236.10.20', true);

-- 1. INSERT: alta de un activo de prueba
INSERT INTO activo (codigo_patrimonial, marca, modelo, categoria_id, estado_id)
VALUES ('AUD-PRUEBA-01', 'Lenovo', 'ThinkPad E14',
        (SELECT min(id) FROM categoria_activo), (SELECT min(id) FROM estado_activo));

-- 2. UPDATE: cambio de modelo (debe listar solo el campo "modelo")
UPDATE activo SET modelo = 'ThinkPad E16' WHERE codigo_patrimonial = 'AUD-PRUEBA-01';

-- 3. UPDATE sin cambios reales: no debe registrarse
UPDATE activo SET modelo = 'ThinkPad E16' WHERE codigo_patrimonial = 'AUD-PRUEBA-01';

-- 4. DELETE
DELETE FROM activo WHERE codigo_patrimonial = 'AUD-PRUEBA-01';

-- Resultado esperado: 3 filas (INSERT, UPDATE con "modelo", DELETE)
SELECT id, fecha, tabla, operacion, registro_id, usuario_app, ip_origen,
       campos_modificados,
       datos_anteriores ->> 'modelo' AS modelo_anterior,
       datos_nuevos     ->> 'modelo' AS modelo_nuevo
  FROM auditoria
 WHERE tabla = 'activo' AND usuario_app = 'prueba.auditoria@terpel.pe'
 ORDER BY id;

-- 5. La auditoria es inalterable: esta sentencia debe fallar con
--    "La auditoria es inalterable: no se permite DELETE sobre la tabla auditoria"
--    (descomentar para probarlo; al fallar, la transaccion se aborta)
-- DELETE FROM auditoria WHERE usuario_app = 'prueba.auditoria@terpel.pe';

ROLLBACK;
