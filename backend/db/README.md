# Scripts de base de datos

| Archivo | Uso |
|---|---|
| `esquema_completo.sql` | **Crea la base desde cero** con el esquema vigente: 15 tablas, llaves, restricciones, índices, triggers de inalterabilidad y datos de los catálogos. Es la línea base del proyecto. |
| `V2__…` a `V10__…` | Historial de cambios aplicados a la base existente en Azure, en orden. Ya están incluidos en `esquema_completo.sql`. |
| `V11__auditoria.sql` | Tabla `auditoria` y trigger `fn_auditoria` en las 15 tablas del sistema: registra cada INSERT, UPDATE y DELETE con el usuario, la IP y los datos anteriores y nuevos. La auditoría es inalterable. Prueba: `pruebas/auditoria/prueba-trigger.sql`. |

## Cómo usarlos
- **Base nueva** (otro servidor, pruebas, recuperación ante desastres): ejecutar `esquema_completo.sql` y luego las migraciones posteriores a la línea base (`V11__auditoria.sql`) en DBeaver (Alt+X). Cada script corre en una transacción.
- **Base existente**: los cambios nuevos se agregan como la siguiente migración numerada (`V11__descripcion.sql`, …) y se ejecutan en orden antes de publicar el código que los necesita.

## Por qué no hay un archivo V1
La base empezó con scripts manuales que no se guardaron como migración, por lo que el estado exacto anterior a la V2 no puede reconstruirse con certeza. En su lugar, `esquema_completo.sql` se generó del esquema real de producción (DDL de DBeaver, 29/11/2026) y funciona como línea base: es la práctica habitual cuando una base existente adopta migraciones (en Flyway, `baseline`).

Probado en PostgreSQL 16 (el servidor de Azure usa la versión 18).
