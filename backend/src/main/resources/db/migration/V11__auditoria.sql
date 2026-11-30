-- =====================================================================
-- V11: Auditoria de cambios (tabla auditoria + trigger)
--
-- Cada INSERT, UPDATE o DELETE sobre las tablas del sistema queda
-- registrado en la tabla auditoria por un trigger de PostgreSQL, con:
--   - quien lo hizo: usuario de la aplicacion (correo del JWT) y usuario de BD
--   - desde donde: IP de origen de la solicitud
--   - que cambio: datos anteriores y nuevos (JSON) y la lista de campos modificados
--
-- La API indica el usuario y la IP en cada conexion con
--   set_config('app.usuario', ...), set_config('app.ip', ...)
-- (clase AuditoriaDataSource). Un cambio hecho directamente en la BD
-- (DBeaver, psql) tambien se registra: app.usuario queda vacio y se
-- conserva el usuario de BD que lo hizo.
--
-- Los datos sensibles NO se copian a la auditoria: hash de la contrasena
-- y codigo 2FA. Un UPDATE que solo toca esos campos (cada inicio de
-- sesion genera un codigo 2FA) no deja registro.
--
-- La auditoria es inalterable: no se modifica, no se borra, no se vacia.
--
-- Se aplica sola al arrancar la API (Flyway, dentro de una transaccion).
-- Es idempotente: si ya se ejecuto a mano, volver a correrla no falla.
-- =====================================================================

-- Si existe una tabla auditoria que no fue creada por este script (por ejemplo,
-- generada por Hibernate sin secuencia ni valores por defecto), se reemplaza:
-- sin trigger nunca pudo recibir registros, y con ella el trigger fallaria.
DO $$
BEGIN
    IF to_regclass('public.auditoria') IS NOT NULL AND NOT EXISTS (
        SELECT 1 FROM information_schema.columns
         WHERE table_schema = 'public' AND table_name = 'auditoria'
           AND column_name = 'id' AND column_default LIKE 'nextval(%')
    THEN
        DROP TABLE auditoria;
    END IF;
END;
$$;

CREATE TABLE IF NOT EXISTS auditoria (
    id                 bigserial    PRIMARY KEY,
    fecha              timestamptz  NOT NULL DEFAULT now(),
    tabla              varchar(50)  NOT NULL,
    operacion          varchar(6)   NOT NULL,
    registro_id        integer,
    usuario_app        varchar(150),                 -- correo del usuario del sistema
    usuario_bd         varchar(100) NOT NULL DEFAULT current_user,
    ip_origen          varchar(45),
    campos_modificados text,                         -- solo en UPDATE: "estado_id, usuario_actual_id"
    datos_anteriores   jsonb,                        -- UPDATE y DELETE
    datos_nuevos       jsonb,                        -- INSERT y UPDATE

    CONSTRAINT ck_auditoria_operacion CHECK (operacion IN ('INSERT', 'UPDATE', 'DELETE'))
);
CREATE INDEX IF NOT EXISTS idx_auditoria_fecha    ON auditoria(fecha DESC);
CREATE INDEX IF NOT EXISTS idx_auditoria_tabla    ON auditoria(tabla, registro_id);
CREATE INDEX IF NOT EXISTS idx_auditoria_usuario  ON auditoria(usuario_app);

COMMENT ON TABLE auditoria IS 'Registro inalterable de los cambios en las tablas del sistema (trigger fn_auditoria)';

-- ---------------------------------------------------------------------
-- Funcion del trigger de auditoria (generica para todas las tablas)
-- ---------------------------------------------------------------------
CREATE OR REPLACE FUNCTION fn_auditoria()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    -- Columnas que nunca se copian a la auditoria
    sensibles   text[] := ARRAY['password_hash', 'codigo_2fa', 'codigo_2fa_expira', 'codigo_2fa_intentos'];
    anterior    jsonb;
    nuevo       jsonb;
    campos      text;
BEGIN
    IF TG_OP IN ('UPDATE', 'DELETE') THEN
        anterior := to_jsonb(OLD) - sensibles;
    END IF;
    IF TG_OP IN ('INSERT', 'UPDATE') THEN
        nuevo := to_jsonb(NEW) - sensibles;
    END IF;

    IF TG_OP = 'UPDATE' THEN
        SELECT string_agg(n.key, ', ' ORDER BY n.key)
          INTO campos
          FROM jsonb_each(nuevo) n
         WHERE n.value IS DISTINCT FROM anterior -> n.key;
        -- Sin cambios visibles (por ejemplo, solo se renovo el codigo 2FA): no se registra
        IF campos IS NULL THEN
            RETURN NULL;
        END IF;
    END IF;

    INSERT INTO auditoria (tabla, operacion, registro_id, usuario_app, ip_origen,
                           campos_modificados, datos_anteriores, datos_nuevos)
    VALUES (TG_TABLE_NAME,
            TG_OP,
            (COALESCE(nuevo, anterior) ->> 'id')::integer,
            NULLIF(current_setting('app.usuario', true), ''),
            NULLIF(current_setting('app.ip', true), ''),
            campos,
            anterior,
            nuevo);
    RETURN NULL;   -- trigger AFTER: el valor de retorno se ignora
END;
$$;

-- La auditoria no se modifica, no se borra ni se vacia
CREATE OR REPLACE FUNCTION fn_auditoria_inalterable()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'La auditoria es inalterable: no se permite % sobre la tabla auditoria', TG_OP;
END;
$$;

DROP TRIGGER IF EXISTS trg_auditoria_inalterable ON auditoria;
CREATE TRIGGER trg_auditoria_inalterable
    BEFORE UPDATE OR DELETE ON auditoria
    FOR EACH ROW EXECUTE FUNCTION fn_auditoria_inalterable();
DROP TRIGGER IF EXISTS trg_auditoria_sin_truncate ON auditoria;
CREATE TRIGGER trg_auditoria_sin_truncate
    BEFORE TRUNCATE ON auditoria
    FOR EACH STATEMENT EXECUTE FUNCTION fn_auditoria_inalterable();

-- ---------------------------------------------------------------------
-- Tablas auditadas: todas las del sistema
-- ---------------------------------------------------------------------
DO $$
DECLARE
    t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['usuario', 'rol', 'area', 'sede', 'sociedad',
                             'categoria_activo', 'estado_activo', 'tipo_item_acta',
                             'activo', 'ticket', 'ticket_activo', 'ticket_comentario',
                             'movimiento', 'acta', 'acta_detalle']
    LOOP
        EXECUTE format('DROP TRIGGER IF EXISTS trg_auditoria_%1$s ON %1$I', t);
        EXECUTE format('CREATE TRIGGER trg_auditoria_%1$s
                            AFTER INSERT OR UPDATE OR DELETE ON %1$I
                            FOR EACH ROW EXECUTE FUNCTION fn_auditoria()', t);
    END LOOP;
END;
$$;

