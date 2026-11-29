-- =====================================================================
-- Sistema Helpdesk y Gestion de Activos de TI - Terpel Peru
-- ESQUEMA COMPLETO DE LA BASE DE DATOS (PostgreSQL 14 o superior)
--
-- Crea desde cero la base tal como funciona hoy en Azure Database for
-- PostgreSQL (servidor db-helpdesk-goyco31), con:
--   * 15 tablas (catalogos, usuarios, activos, tickets, movimientos y actas)
--   * llaves primarias y foraneas, restricciones UNIQUE y CHECK, indices
--   * triggers que hacen inalterables el historial de movimientos, los
--     comentarios de tickets, el detalle de las actas y las actas firmadas
--   * datos iniciales de los catalogos (sin datos personales)
--
-- Se obtuvo del esquema real (DDL generado con DBeaver el 29/11/2026) y
-- equivale a aplicar el esquema inicial mas las migraciones V2 a V10 de
-- esta carpeta. Uso:
--   * Base NUEVA: ejecutar SOLO este archivo (DBeaver: Alt+X).
--   * Base EXISTENTE: no ejecutar; los cambios se aplican con la
--     siguiente migracion numerada (V11, V12, ...).
-- Todo corre en una transaccion: si algo falla, no se crea nada.
-- =====================================================================
BEGIN;

-- ---------------------------------------------------------------------
-- 1. Funciones de los triggers (reglas de inalterabilidad)
-- ---------------------------------------------------------------------

-- El historial de movimientos no se modifica, no se borra ni se vacia
CREATE OR REPLACE FUNCTION fn_movimiento_inalterable()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'TRUNCATE' THEN
        RAISE EXCEPTION 'El historial de movimientos es inalterable: no se permite vaciar la tabla';
    ELSIF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'El historial de movimientos es inalterable: no se permite eliminar (movimiento %)', OLD.id;
    END IF;
    RAISE EXCEPTION 'El historial de movimientos es inalterable: no se permite modificar (movimiento %)', OLD.id;
END;
$$;

-- Los comentarios forman parte del historial del ticket
CREATE OR REPLACE FUNCTION fn_comentario_inalterable()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Los comentarios de tickets no se modifican ni eliminan (operacion %)', TG_OP;
END;
$$;

-- El detalle de cada acta es una "foto" del equipo al emitirla
CREATE OR REPLACE FUNCTION fn_acta_detalle_inalterable()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'El detalle de las actas es inalterable (operacion %)', TG_OP;
END;
$$;

-- Un acta no se borra: solo puede anularse
CREATE OR REPLACE FUNCTION fn_acta_sin_borrado()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Las actas no se eliminan; usa estado = ''anulada'' (acta %)', OLD.id;
END;
$$;

-- Una vez firmada, el acta no cambia
CREATE OR REPLACE FUNCTION fn_acta_firmada_inalterable()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.estado = 'firmada' THEN
        RAISE EXCEPTION 'El acta % ya fue firmada y no puede modificarse', OLD.id;
    END IF;
    RETURN NEW;
END;
$$;

-- ---------------------------------------------------------------------
-- 2. Catalogos
-- ---------------------------------------------------------------------
CREATE TABLE rol (
    id     serial      PRIMARY KEY,
    nombre varchar(30) NOT NULL CONSTRAINT rol_nombre_key UNIQUE
);

CREATE TABLE area (
    id     serial      PRIMARY KEY,
    nombre varchar(50) NOT NULL CONSTRAINT uq_area_nombre UNIQUE
);

CREATE TABLE sede (
    id     serial      PRIMARY KEY,
    nombre varchar(50) NOT NULL CONSTRAINT uq_sede_nombre UNIQUE
);

CREATE TABLE sociedad (
    id               serial       PRIMARY KEY,
    nombre           varchar(100) NOT NULL CONSTRAINT uq_sociedad_nombre UNIQUE,
    prefijo_hostname varchar(20)
);

CREATE TABLE categoria_activo (
    id     serial      PRIMARY KEY,
    nombre varchar(50) NOT NULL CONSTRAINT uq_categoria_activo_nombre UNIQUE
);

CREATE TABLE estado_activo (
    id     serial      PRIMARY KEY,
    nombre varchar(50) NOT NULL CONSTRAINT uq_estado_activo_nombre UNIQUE
);

-- Reservada para la V2 (accesorios del acta)
CREATE TABLE tipo_item_acta (
    id     serial      PRIMARY KEY,
    nombre varchar(50) NOT NULL
);

-- ---------------------------------------------------------------------
-- 3. Usuarios (colaboradores, Soporte TI y Administrador)
-- ---------------------------------------------------------------------
CREATE TABLE usuario (
    id                  serial       PRIMARY KEY,
    correo              varchar(150) NOT NULL CONSTRAINT usuario_correo_key UNIQUE,
    password_hash       varchar(255) NOT NULL,                     -- BCrypt
    rol_id              integer      NOT NULL CONSTRAINT usuario_rol_id_fkey REFERENCES rol(id),
    dni                 varchar(8)            CONSTRAINT usuario_dni_key UNIQUE
                                              CONSTRAINT ck_usuario_dni CHECK (dni ~ '^[0-9]{8}$'),
    cargo               varchar(100),
    celular             varchar(20),
    codigo_2fa          varchar(6),
    area_id             integer      CONSTRAINT fk_user_area     REFERENCES area(id),
    sociedad_id         integer      CONSTRAINT fk_user_sociedad REFERENCES sociedad(id),
    nombres             varchar(100) NOT NULL,
    apellidos           varchar(100) NOT NULL,
    codigo_2fa_expira   timestamp,
    codigo_2fa_intentos smallint     NOT NULL DEFAULT 0,
    sede_id             integer      CONSTRAINT fk_user_sede     REFERENCES sede(id)
);
CREATE INDEX idx_usuario_area ON usuario(area_id);

-- ---------------------------------------------------------------------
-- 4. Activos de TI
--    usuario_actual_id es una sola columna: un activo nunca puede estar
--    asignado a dos colaboradores a la vez.
-- ---------------------------------------------------------------------
CREATE TABLE activo (
    id                 serial       PRIMARY KEY,
    codigo_patrimonial varchar(50)  NOT NULL CONSTRAINT activo_codigo_patrimonial_key UNIQUE,
    marca              varchar(50),
    modelo             varchar(50),
    numero_serie       varchar(100),
    categoria_id       integer      NOT NULL CONSTRAINT fk_activo_categoria REFERENCES categoria_activo(id),
    estado_id          integer      NOT NULL CONSTRAINT fk_activo_estado    REFERENCES estado_activo(id),
    sociedad_id        integer      CONSTRAINT fk_activo_sociedad       REFERENCES sociedad(id),
    usuario_actual_id  integer      CONSTRAINT fk_activo_usuario_actual REFERENCES usuario(id),
    fecha_registro     timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    sede_id            integer      CONSTRAINT fk_activo_sede           REFERENCES sede(id)
);
CREATE INDEX idx_activo_estado         ON activo(estado_id);
CREATE INDEX idx_activo_sede           ON activo(sede_id);
CREATE INDEX idx_activo_usuario_actual ON activo(usuario_actual_id);

-- ---------------------------------------------------------------------
-- 5. Tickets (incidentes y solicitudes del catalogo SOL-01 a SOL-06)
-- ---------------------------------------------------------------------
CREATE TABLE ticket (
    id                   serial       PRIMARY KEY,
    usuario_id           integer      NOT NULL CONSTRAINT ticket_usuario_id_fkey REFERENCES usuario(id),
    asunto               varchar(200) NOT NULL,
    categoria            varchar(50)  NOT NULL,
    prioridad            varchar(20)  NOT NULL,
    estado               varchar(30)  NOT NULL,
    fecha_creacion       timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,   -- inicio del SLA
    tecnico_id           integer      CONSTRAINT fk_ticket_tecnico REFERENCES usuario(id),
    fecha_finalizacion   timestamp,                                         -- fin del SLA
    descripcion          varchar(500),
    codigo_solicitud     varchar(6),
    aprobado_por_id      integer      CONSTRAINT ticket_aprobado_por_id_fkey REFERENCES usuario(id),
    fecha_aprobacion     timestamp,
    evidencia_aprobacion varchar(300),

    CONSTRAINT ck_ticket_estado
        CHECK (estado IN ('Abierto', 'En Proceso', 'Resuelto', 'Cerrado')),
    CONSTRAINT ck_ticket_prioridad
        CHECK (prioridad IN ('Baja', 'Media', 'Alta')),
    CONSTRAINT ck_ticket_finalizacion
        CHECK ((estado IN ('Resuelto', 'Cerrado')) = (fecha_finalizacion IS NOT NULL)),
    CONSTRAINT ck_ticket_codigo_solicitud
        CHECK (codigo_solicitud IS NULL OR codigo_solicitud IN
               ('SOL-01', 'SOL-02', 'SOL-03', 'SOL-04', 'SOL-05', 'SOL-06')),
    -- La aprobacion (SOL-04 / SOL-05) se registra completa o no se registra
    CONSTRAINT ck_ticket_aprobacion_completa
        CHECK ((aprobado_por_id IS NULL AND fecha_aprobacion IS NULL AND evidencia_aprobacion IS NULL)
            OR (aprobado_por_id IS NOT NULL AND fecha_aprobacion IS NOT NULL AND evidencia_aprobacion IS NOT NULL))
);
CREATE INDEX idx_ticket_usuario ON ticket(usuario_id);

CREATE TABLE ticket_activo (
    id        serial  PRIMARY KEY,
    ticket_id integer NOT NULL CONSTRAINT ticket_activo_ticket_id_fkey REFERENCES ticket(id),
    activo_id integer NOT NULL CONSTRAINT ticket_activo_activo_id_fkey REFERENCES activo(id),
    CONSTRAINT ticket_activo_ticket_id_activo_id_key UNIQUE (ticket_id, activo_id)
);

CREATE TABLE ticket_comentario (
    id        serial        PRIMARY KEY,
    ticket_id integer       NOT NULL CONSTRAINT ticket_comentario_ticket_id_fkey REFERENCES ticket(id),
    autor_id  integer       NOT NULL CONSTRAINT ticket_comentario_autor_id_fkey REFERENCES usuario(id),
    texto     varchar(1000) NOT NULL CONSTRAINT ticket_comentario_texto_check CHECK (length(trim(texto)) > 0),
    fecha     timestamp     NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_ticket_comentario_ticket ON ticket_comentario(ticket_id, fecha);

CREATE TRIGGER trg_comentario_inalterable
    BEFORE UPDATE OR DELETE ON ticket_comentario
    FOR EACH ROW EXECUTE FUNCTION fn_comentario_inalterable();

-- ---------------------------------------------------------------------
-- 6. Historial de movimientos (inalterable; ningun movimiento sin ticket)
-- ---------------------------------------------------------------------
CREATE TABLE movimiento (
    id                        serial      PRIMARY KEY,
    activo_id                 integer     NOT NULL CONSTRAINT movimiento_activo_id_fkey          REFERENCES activo(id),
    ticket_id                 integer     NOT NULL CONSTRAINT movimiento_ticket_id_fkey          REFERENCES ticket(id),
    tipo                      varchar(20) NOT NULL,
    usuario_origen_id         integer     CONSTRAINT movimiento_usuario_origen_id_fkey  REFERENCES usuario(id),
    usuario_destino_id        integer     CONSTRAINT movimiento_usuario_destino_id_fkey REFERENCES usuario(id),
    estado_anterior_id        integer     NOT NULL CONSTRAINT movimiento_estado_anterior_id_fkey REFERENCES estado_activo(id),
    estado_nuevo_id           integer     NOT NULL CONSTRAINT movimiento_estado_nuevo_id_fkey    REFERENCES estado_activo(id),
    registrado_por_id         integer     NOT NULL CONSTRAINT movimiento_registrado_por_id_fkey  REFERENCES usuario(id),
    fecha                     timestamp   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_devolucion_prevista date,                                  -- solo prestamos
    observacion               varchar(500),

    CONSTRAINT ck_mov_tipo CHECK (tipo IN
        ('asignacion', 'prestamo', 'devolucion', 'reasignacion', 'cambio_estado')),
    -- Coherencia de usuarios segun el tipo de movimiento
    CONSTRAINT ck_mov_usuarios CHECK (
        (tipo IN ('asignacion', 'prestamo') AND usuario_origen_id IS NULL     AND usuario_destino_id IS NOT NULL) OR
        (tipo = 'devolucion'                AND usuario_origen_id IS NOT NULL AND usuario_destino_id IS NULL)     OR
        (tipo = 'reasignacion'              AND usuario_origen_id IS NOT NULL AND usuario_destino_id IS NOT NULL
                                            AND usuario_origen_id <> usuario_destino_id)                          OR
        (tipo = 'cambio_estado'             AND usuario_origen_id IS NULL     AND usuario_destino_id IS NULL)
    ),
    CONSTRAINT ck_mov_prestamo CHECK ((tipo = 'prestamo') = (fecha_devolucion_prevista IS NOT NULL))
);
CREATE INDEX idx_movimiento_activo  ON movimiento(activo_id, fecha);
CREATE INDEX idx_movimiento_destino ON movimiento(usuario_destino_id);
CREATE INDEX idx_movimiento_ticket  ON movimiento(ticket_id);

CREATE TRIGGER trg_movimiento_inalterable
    BEFORE UPDATE OR DELETE ON movimiento
    FOR EACH ROW EXECUTE FUNCTION fn_movimiento_inalterable();
CREATE TRIGGER trg_movimiento_sin_truncate
    BEFORE TRUNCATE ON movimiento
    FOR EACH STATEMENT EXECUTE FUNCTION fn_movimiento_inalterable();

-- ---------------------------------------------------------------------
-- 7. Actas PDF (una por movimiento) y su detalle
-- ---------------------------------------------------------------------
CREATE TABLE acta (
    id               serial       PRIMARY KEY,
    ticket_id        integer      NOT NULL CONSTRAINT acta_ticket_id_fkey  REFERENCES ticket(id),
    usuario_id       integer      NOT NULL CONSTRAINT acta_usuario_id_fkey REFERENCES usuario(id),
    tipo_acta        varchar(20)  NOT NULL,
    fecha_generacion timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    url_pdf          varchar(255) CONSTRAINT uq_acta_url_pdf UNIQUE,
    estado           varchar(20)  NOT NULL DEFAULT 'pendiente_firma',
    movimiento_id    integer      NOT NULL CONSTRAINT fk_acta_movimiento REFERENCES movimiento(id),
    hash_pdf         varchar(64),                                   -- SHA-256 del PDF original
    firma_nombre     varchar(200),
    firma_fecha      timestamp,
    firma_ip         varchar(45),
    url_pdf_firmado  varchar(255) CONSTRAINT uq_acta_url_pdf_firmado UNIQUE,
    hash_pdf_firmado varchar(64),

    CONSTRAINT ck_acta_estado CHECK (estado IN ('pendiente_firma', 'firmada', 'anulada')),
    CONSTRAINT ck_acta_tipo   CHECK (tipo_acta IN ('Entrega', 'Devolucion', 'Prestamo')),
    -- Un acta firmada siempre tiene todos los datos de la firma
    CONSTRAINT ck_acta_firma CHECK (
        (estado = 'firmada') = (firma_fecha IS NOT NULL AND firma_nombre IS NOT NULL AND url_pdf_firmado IS NOT NULL)
    )
);
CREATE INDEX idx_acta_movimiento ON acta(movimiento_id);
CREATE INDEX idx_acta_usuario    ON acta(usuario_id);

CREATE TRIGGER trg_acta_sin_borrado
    BEFORE DELETE ON acta
    FOR EACH ROW EXECUTE FUNCTION fn_acta_sin_borrado();
CREATE TRIGGER trg_acta_firmada_inalterable
    BEFORE UPDATE ON acta
    FOR EACH ROW EXECUTE FUNCTION fn_acta_firmada_inalterable();

CREATE TABLE acta_detalle (
    id           serial       PRIMARY KEY,
    acta_id      integer      NOT NULL CONSTRAINT acta_detalle_acta_id_fkey   REFERENCES acta(id),
    activo_id    integer      NOT NULL CONSTRAINT acta_detalle_activo_id_fkey REFERENCES activo(id),
    marca        varchar(50),
    modelo       varchar(50),
    numero_serie varchar(100),
    tipo_item_id integer      CONSTRAINT fk_detalle_tipo REFERENCES tipo_item_acta(id)
);
CREATE INDEX idx_acta_detalle_acta ON acta_detalle(acta_id);

CREATE TRIGGER trg_acta_detalle_inalterable
    BEFORE UPDATE OR DELETE ON acta_detalle
    FOR EACH ROW EXECUTE FUNCTION fn_acta_detalle_inalterable();

-- ---------------------------------------------------------------------
-- 8. Datos iniciales de los catalogos (los mismos ids que en produccion)
-- ---------------------------------------------------------------------
INSERT INTO rol (id, nombre) VALUES
    (1, 'Admin'), (2, 'Soporte'), (3, 'Usuario');

INSERT INTO estado_activo (id, nombre) VALUES
    (1, 'por asignar'), (2, 'en uso'), (3, 'en préstamo'), (4, 'en mantenimiento'),
    (5, 'para donar'), (6, 'para baja'), (7, 'de baja');

INSERT INTO categoria_activo (id, nombre) VALUES
    (1, 'Laptop'), (2, 'CPU'), (3, 'Monitor'), (4, 'Impresora'), (5, 'TV'),
    (6, 'ClickShare'), (7, 'Router'), (8, 'Switch'), (9, 'Servidor');

INSERT INTO area (id, nombre) VALUES
    (1, 'Cartera'), (2, 'Contabilidad'), (3, 'Facturación'), (4, 'Gestión Humana'),
    (5, 'Legal'), (6, 'Marketing'), (7, 'Planeamiento'), (8, 'Sistemas');

INSERT INTO sede (id, nombre) VALUES
    (1, 'San Isidro'), (2, 'Planta Callao');

INSERT INTO sociedad (id, nombre) VALUES
    (1, 'Terpel Perú'), (2, 'Terpel Comercial Perú');

-- Las secuencias continuan despues de los ids insertados
SELECT setval(pg_get_serial_sequence('rol', 'id'),              (SELECT max(id) FROM rol));
SELECT setval(pg_get_serial_sequence('estado_activo', 'id'),    (SELECT max(id) FROM estado_activo));
SELECT setval(pg_get_serial_sequence('categoria_activo', 'id'), (SELECT max(id) FROM categoria_activo));
SELECT setval(pg_get_serial_sequence('area', 'id'),             (SELECT max(id) FROM area));
SELECT setval(pg_get_serial_sequence('sede', 'id'),             (SELECT max(id) FROM sede));
SELECT setval(pg_get_serial_sequence('sociedad', 'id'),         (SELECT max(id) FROM sociedad));

COMMIT;

-- =====================================================================
-- Primer usuario Administrador (ejecutar aparte, despues del script).
-- El password_hash debe ser un hash BCrypt; generarlo con la API o con
-- cualquier herramienta BCrypt. No guardar contrasenas en este archivo.
--
-- INSERT INTO usuario (nombres, apellidos, correo, password_hash, rol_id)
-- VALUES ('Nombre', 'Apellido', 'admin@empresa.com', '<hash BCrypt>',
--         (SELECT id FROM rol WHERE nombre = 'Admin'));
-- =====================================================================
