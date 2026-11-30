package helpdesk.backend.services;

import helpdesk.backend.dtos.ActivoResponse;
import helpdesk.backend.entities.Ticket;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Consultas y busquedas contra PostgreSQL real (en CI, el PostgreSQL temporal).
 * Cada prueba corre en una transaccion que se deshace al terminar.
 */
@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class BusquedaIntegracionTest {

    @Autowired JdbcTemplate jdbc;
    @Autowired ActivoService activoService;
    @Autowired TicketService ticketService;

    Integer ana;
    Integer luis;

    @BeforeEach
    void datos() {
        ana = jdbc.queryForObject("""
                INSERT INTO usuario (correo, password_hash, rol_id, nombres, apellidos, dni)
                VALUES ('ana.busqueda@terpel.pe', 'x', 3, 'Ana', 'Quispe Rojas', '40000001') RETURNING id""", Integer.class);
        luis = jdbc.queryForObject("""
                INSERT INTO usuario (correo, password_hash, rol_id, nombres, apellidos, dni)
                VALUES ('luis.busqueda@terpel.pe', 'x', 3, 'Luis', 'Torres', '40000002') RETURNING id""", Integer.class);
        // categoria 1 Laptop, 3 Monitor · estado 1 por asignar, 2 en uso, 7 de baja · sede 1 San Isidro, 2 Planta Callao
        jdbc.update("""
                INSERT INTO activo (codigo_patrimonial, marca, modelo, numero_serie, categoria_id, estado_id, sede_id, usuario_actual_id)
                VALUES ('BUS-0001', 'Lenovo', 'ThinkPad E14', 'PF-111', 1, 2, 1, ?),
                       ('BUS-0002', 'HP', 'ProBook 440', 'HP-222', 1, 1, 2, NULL),
                       ('BUS-0003', 'LG', '24MK430', 'LG-333', 3, 1, 1, NULL),
                       ('BUS-0004', 'Lenovo', 'ThinkPad T14', 'PF-444', 1, 7, 1, NULL)""", ana);
        jdbc.update("""
                INSERT INTO ticket (usuario_id, asunto, descripcion, categoria, prioridad, estado)
                VALUES (?, 'Impresora no imprime', 'Atasco de papel en el piso 3', 'Hardware', 'Media', 'Abierto'),
                       (?, 'Acceso a SAP', 'Necesito usuario de SAP', 'Accesos', 'Alta', 'Abierto')""", ana, luis);
    }

    private List<String> codigos(List<ActivoResponse> r) {
        return r.stream().map(ActivoResponse::codigoPatrimonial).filter(c -> c.startsWith("BUS-")).toList();
    }

    private static Authentication como(String correo, String rol) {
        return UsernamePasswordAuthenticationToken.authenticated(correo, null, AuthorityUtils.createAuthorityList("ROLE_" + rol));
    }

    @Test
    @DisplayName("Inventario: busca por marca sin distinguir mayusculas y oculta los dados de baja")
    void activosPorMarca() {
        assertThat(codigos(activoService.listar(false, "lenovo", null, null))).containsExactly("BUS-0001");
        assertThat(codigos(activoService.listar(true, "LENOVO", null, null))).containsExactly("BUS-0004", "BUS-0001");
    }

    @Test
    @DisplayName("Inventario: busca por colaborador asignado, numero de serie y combina categoria y sede")
    void activosPorColaboradorSerieCategoriaSede() {
        assertThat(codigos(activoService.listar(false, "quispe", null, null))).containsExactly("BUS-0001");
        assertThat(codigos(activoService.listar(false, "hp-222", null, null))).containsExactly("BUS-0002");
        assertThat(codigos(activoService.listar(false, null, "Laptop", "San Isidro"))).containsExactly("BUS-0001");
        assertThat(codigos(activoService.listar(false, "BUS-", "Monitor", null))).containsExactly("BUS-0003");
    }

    @Test
    @DisplayName("Inventario: los comodines % y _ escritos por el usuario se buscan como texto")
    void comodinesEscapados() {
        assertThat(codigos(activoService.listar(true, "%", null, null))).isEmpty();
        assertThat(codigos(activoService.listar(true, "BUS_000", null, null))).isEmpty();
    }

    @Test
    @DisplayName("Tickets: Soporte busca por texto, solicitante, numero y prioridad")
    void ticketsSoporte() {
        Authentication soporte = como("soporte@terpel.pe", "SOPORTE");
        assertThat(ticketService.listarSegunRol(soporte, "impresora", null)).extracting(Ticket::getAsunto)
                .containsExactly("Impresora no imprime");
        assertThat(ticketService.listarSegunRol(soporte, "torres", null)).extracting(Ticket::getAsunto)
                .containsExactly("Acceso a SAP");
        assertThat(ticketService.listarSegunRol(soporte, "sap", "Alta")).hasSize(1);
        assertThat(ticketService.listarSegunRol(soporte, "sap", "Baja")).isEmpty();

        Integer id = jdbc.queryForObject("SELECT id FROM ticket WHERE asunto = 'Acceso a SAP'", Integer.class);
        assertThat(ticketService.listarSegunRol(soporte, "#" + id, null)).extracting(Ticket::getId).contains(id);
    }

    @Test
    @DisplayName("Tickets: un colaborador solo encuentra sus propios tickets")
    void ticketsColaborador() {
        Authentication anaUsuario = como("ana.busqueda@terpel.pe", "USUARIO");
        assertThat(ticketService.listarSegunRol(anaUsuario, null, null)).extracting(Ticket::getAsunto)
                .containsExactly("Impresora no imprime");
        assertThat(ticketService.listarSegunRol(anaUsuario, "sap", null)).isEmpty();
    }
}
