package helpdesk.backend.entities;

import jakarta.persistence.*;
import lombok.Getter;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;

/**
 * Registro de auditoria (tabla auditoria, V11). Lo escribe el trigger fn_auditoria
 * de PostgreSQL; la aplicacion solo lo lee.
 */
@Getter
@Entity
@Immutable
@Table(name = "auditoria")
public class Auditoria {
    @Id
    private Long id;

    private OffsetDateTime fecha;

    private String tabla;

    private String operacion;

    @Column(name = "registro_id")
    private Integer registroId;

    @Column(name = "usuario_app")
    private String usuarioApp;

    @Column(name = "usuario_bd")
    private String usuarioBd;

    @Column(name = "ip_origen")
    private String ipOrigen;

    @Column(name = "campos_modificados")
    private String camposModificados;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "datos_anteriores", columnDefinition = "jsonb")
    private String datosAnteriores;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "datos_nuevos", columnDefinition = "jsonb")
    private String datosNuevos;
}
