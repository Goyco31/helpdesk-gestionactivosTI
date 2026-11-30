# Scripts de base de datos

| Archivo | Uso |
|---|---|
| `esquema_completo.sql` | **Crea la base desde cero** con el esquema vigente: 15 tablas, llaves, restricciones, índices, triggers de inalterabilidad y datos de los catálogos. Es la línea base del proyecto. |
| `V2__…` a `V10__…` | Historial de cambios aplicados a la base existente en Azure, en orden. Ya están incluidos en `esquema_completo.sql`. |
| `../src/main/resources/db/migration/V11__auditoria.sql` | Primera migración con **Flyway** (se aplica sola al arrancar la API). Tabla `auditoria` y trigger `fn_auditoria` en las 15 tablas del sistema: registra cada INSERT, UPDATE y DELETE con el usuario, la IP y los datos anteriores y nuevos. La auditoría es inalterable. Prueba: `pruebas/auditoria/prueba-trigger.sql`. |

## Cómo usarlos
- **Base nueva** (otro servidor, pruebas, recuperación ante desastres): ejecutar solo `esquema_completo.sql` en DBeaver (Alt+X). Al arrancar, la API la toma como línea base (versión 10) y Flyway aplica las migraciones posteriores.
- **Base existente**: los cambios nuevos se agregan como la siguiente migración numerada en `src/main/resources/db/migration` (`V12__descripcion.sql`, …). Flyway las aplica en orden al desplegar y registra cada una en la tabla `flyway_schema_history`; no hace falta ejecutarlas a mano.

## Por qué no hay un archivo V1
La base empezó con scripts manuales que no se guardaron como migración, por lo que el estado exacto anterior a la V2 no puede reconstruirse con certeza. En su lugar, `esquema_completo.sql` se generó del esquema real de producción (DDL de DBeaver, 29/11/2026) y funciona como línea base: es la práctica habitual cuando una base existente adopta migraciones (en Flyway, `baseline`).

Probado en PostgreSQL 16 (el servidor de Azure usa la versión 18).
