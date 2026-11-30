package helpdesk.backend.dtos;

import com.fasterxml.jackson.annotation.JsonRawValue;
import helpdesk.backend.entities.Auditoria;

import java.time.OffsetDateTime;
import java.util.List;

/** Un registro de auditoria tal como lo muestra la pantalla «Auditoría». */
public record AuditoriaResponse(
        Long id,
        OffsetDateTime fecha,
        String tabla,
        String operacion,
        Integer registroId,
        String usuario,          // correo del usuario del sistema; null si el cambio se hizo directo en la BD
        String usuarioBd,
        String ip,
        List<String> camposModificados,
        @JsonRawValue String datosAnteriores,
        @JsonRawValue String datosNuevos) {

    public static AuditoriaResponse de(Auditoria a) {
        List<String> campos = a.getCamposModificados() == null ? List.of()
                : List.of(a.getCamposModificados().split(",\\s*"));
        return new AuditoriaResponse(a.getId(), a.getFecha(), a.getTabla(), a.getOperacion(),
                a.getRegistroId(), a.getUsuarioApp(), a.getUsuarioBd(), a.getIpOrigen(), campos,
                a.getDatosAnteriores(), a.getDatosNuevos());
    }

    /** Pagina de resultados con el total para el paginador. */
    public record Pagina(List<AuditoriaResponse> registros, long total, int pagina, int totalPaginas) {}
}
