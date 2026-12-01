package helpdesk.backend.services;

import helpdesk.backend.dtos.CatalogoItem;
import helpdesk.backend.dtos.UsuarioUpdateRequest;
import helpdesk.backend.exceptions.ApiException;
import helpdesk.backend.repositories.SedeRepository;
import helpdesk.backend.security.CustomUserDetailsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Mantenimiento (CRUD) de catalogos y cuentas contra PostgreSQL real (migracion V12 aplicada por Flyway).
 * Cada prueba se deshace al terminar.
 */
@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class MantenimientoIntegracionTest {

    @Autowired JdbcTemplate jdbc;
    @Autowired MantenimientoCatalogoService catalogos;
    @Autowired CatalogoService catalogoService;
    @Autowired SedeRepository sedeRepository;
    @Autowired UsuarioService usuarioService;
    @Autowired CustomUserDetailsService userDetailsService;

    Integer admin;
    Integer colaborador;

    @BeforeEach
    void datos() {
        admin = jdbc.queryForObject("""
                INSERT INTO usuario (correo, password_hash, rol_id, nombres, apellidos, dni, area_id, sede_id, sociedad_id)
                VALUES ('admin.crud@terpel.pe', 'x', 1, 'Admin', 'Prueba', '50000001', 8, 1, 1) RETURNING id""", Integer.class);
        colaborador = jdbc.queryForObject("""
                INSERT INTO usuario (correo, password_hash, rol_id, nombres, apellidos, dni, area_id, sede_id, sociedad_id)
                VALUES ('colab.crud@terpel.pe', 'x', 3, 'Rosa', 'Mendoza', '50000002', 1, 1, 1) RETURNING id""", Integer.class);
    }

    private static HttpStatus estado(Throwable e) {
        return ((ApiException) e).getStatus();
    }

    @Test
    @DisplayName("Catálogo: crear, rechazar duplicado sin distinguir mayúsculas y renombrar")
    void crearYRenombrar() {
        CatalogoItem nueva = catalogos.crear("sedes", "  Sede   Arequipa ");
        assertThat(nueva.nombre()).isEqualTo("Sede Arequipa");
        assertThat(nueva.activo()).isTrue();
        assertThat(nueva.enUso()).isZero();

        assertThatThrownBy(() -> catalogos.crear("sedes", "sede arequipa"))
                .satisfies(e -> assertThat(estado(e)).isEqualTo(HttpStatus.CONFLICT));

        assertThat(catalogos.renombrar("sedes", nueva.id(), "Sede Arequipa Centro").nombre()).isEqualTo("Sede Arequipa Centro");
        assertThat(catalogos.listar("sedes")).extracting(CatalogoItem::nombre).contains("Sede Arequipa Centro");
    }

    @Test
    @DisplayName("Catálogo desactivado: desaparece de las listas y no se acepta en registros nuevos")
    void desactivarCatalogo() {
        CatalogoItem nueva = catalogos.crear("sedes", "Sede Temporal");
        catalogos.cambiarEstado("sedes", nueva.id(), false);

        assertThat(sedeRepository.findByActivoTrue(Sort.by("id"))).extracting("nombre").doesNotContain("Sede Temporal");
        assertThatThrownBy(() -> catalogoService.sede("Sede Temporal"))
                .satisfies(e -> assertThat(estado(e)).isEqualTo(HttpStatus.BAD_REQUEST))
                .hasMessageContaining("desactivad");

        catalogos.cambiarEstado("sedes", nueva.id(), true);
        assertThat(catalogoService.sede("Sede Temporal").getNombre()).isEqualTo("Sede Temporal");
    }

    @Test
    @DisplayName("Catálogo: cuenta cuántos registros lo usan y no deja desactivar el último valor activo")
    void usoYUltimoActivo() {
        CatalogoItem sistemas = catalogos.listar("areas").stream().filter(a -> a.nombre().equals("Sistemas")).findFirst().orElseThrow();
        assertThat(sistemas.enUso()).isGreaterThanOrEqualTo(1);   // el admin de prueba es de Sistemas

        jdbc.update("UPDATE sociedad SET activo = false WHERE nombre <> 'Terpel Perú'");
        Integer terpel = jdbc.queryForObject("SELECT id FROM sociedad WHERE nombre = 'Terpel Perú'", Integer.class);
        assertThatThrownBy(() -> catalogos.cambiarEstado("sociedades", terpel, false))
                .satisfies(e -> assertThat(estado(e)).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    @DisplayName("Usuario: editar datos valida DNI y conserva el correo")
    void editarUsuario() {
        var r = usuarioService.actualizar(colaborador,
                new UsuarioUpdateRequest("Rosa María", "Mendoza Paz", "50000099", "Analista", "987 654 321",
                        "Contabilidad", "Planta Callao", "Terpel Perú"), "admin.crud@terpel.pe");
        assertThat(r.nombres()).isEqualTo("Rosa María");
        assertThat(r.correo()).isEqualTo("colab.crud@terpel.pe");
        assertThat(r.area()).isEqualTo("Contabilidad");

        assertThatThrownBy(() -> usuarioService.actualizar(colaborador,
                new UsuarioUpdateRequest("Rosa", "Mendoza", "50000001", null, null, "Cartera", "San Isidro", "Terpel Perú"),
                "admin.crud@terpel.pe"))
                .satisfies(e -> assertThat(estado(e)).isEqualTo(HttpStatus.CONFLICT));   // DNI del admin
    }

    @Test
    @DisplayName("Usuario desactivado: no puede iniciar sesión; no se desactiva a uno mismo ni a quien tiene activos")
    void desactivarUsuario() {
        assertThatThrownBy(() -> usuarioService.cambiarEstado(admin, false, "admin.crud@terpel.pe"))
                .hasMessageContaining("propia cuenta");

        jdbc.update("""
                INSERT INTO activo (codigo_patrimonial, categoria_id, estado_id, usuario_actual_id)
                VALUES ('CRUD-0001', 1, 2, ?)""", colaborador);
        assertThatThrownBy(() -> usuarioService.cambiarEstado(colaborador, false, "admin.crud@terpel.pe"))
                .hasMessageContaining("devolución");

        jdbc.update("UPDATE activo SET usuario_actual_id = NULL, estado_id = 1 WHERE codigo_patrimonial = 'CRUD-0001'");
        assertThat(usuarioService.cambiarEstado(colaborador, false, "admin.crud@terpel.pe").activo()).isFalse();
        assertThat(userDetailsService.loadUserByUsername("colab.crud@terpel.pe").isEnabled()).isFalse();
        assertThat(usuarioService.listar(false)).extracting("correo").doesNotContain("colab.crud@terpel.pe");
        assertThat(usuarioService.listar(true)).extracting("correo").contains("colab.crud@terpel.pe");
    }
}
