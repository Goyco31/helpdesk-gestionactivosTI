package helpdesk.backend.auditoria;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/**
 * El pool de conexiones informa al trigger de auditoria quien hace el cambio
 * y desde que IP (set_config de app.usuario y app.ip en cada conexion).
 */
@ExtendWith(MockitoExtension.class)
class AuditoriaDataSourceTest {

    @Mock DataSource pool;
    @Mock Connection conexion;
    @Mock PreparedStatement ps;

    AuditoriaDataSource dataSource;

    @BeforeEach
    void setUp() throws SQLException {
        dataSource = new AuditoriaDataSource(pool);
        lenient().when(pool.getConnection()).thenReturn(conexion);
        lenient().when(conexion.prepareStatement(AuditoriaDataSource.SQL)).thenReturn(ps);
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    private void solicitud(String xForwardedFor, String remoteAddr) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        if (xForwardedFor != null) req.addHeader("X-Forwarded-For", xForwardedFor);
        req.setRemoteAddr(remoteAddr);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));
    }

    @Test
    @DisplayName("Con sesion: registra el correo del JWT y la IP real del cliente (X-Forwarded-For de Azure)")
    void usuarioAutenticado() throws SQLException {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                "admin@terpel.pe", null, AuthorityUtils.createAuthorityList("ROLE_ADMIN")));
        solicitud("190.236.10.20:51234, 169.254.1.1", "169.254.1.1");

        Connection c = dataSource.getConnection();

        assertThat(c).isSameAs(conexion);
        verify(ps).setString(1, "admin@terpel.pe");
        verify(ps).setString(2, "190.236.10.20");
        verify(ps).execute();
    }

    @Test
    @DisplayName("Sin sesion (login, tareas internas): app.usuario e app.ip quedan vacios, nunca los de otra solicitud")
    void sinSesion() throws SQLException {
        dataSource.getConnection();

        verify(ps).setString(1, "");
        verify(ps).setString(2, "");
    }

    @Test
    @DisplayName("Un usuario anonimo no se registra como usuario de la aplicacion")
    void anonimo() throws SQLException {
        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
                "clave", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
        solicitud(null, "127.0.0.1");

        dataSource.getConnection();

        verify(ps).setString(1, "");
        verify(ps).setString(2, "127.0.0.1");
    }

    @Test
    @DisplayName("Si no se puede fijar el contexto, la conexion se devuelve al pool y el error se propaga")
    void falloCierraConexion() throws SQLException {
        when(ps.execute()).thenThrow(new SQLException("sin conexion"));

        assertThatThrownBy(() -> dataSource.getConnection()).isInstanceOf(SQLException.class);
        verify(conexion).close();
    }

    @Test
    @DisplayName("Quita el puerto de la IP en IPv4 e IPv6")
    void ipSinPuerto() {
        assertThat(AuditoriaDataSource.sinPuerto("190.236.10.20:51234")).isEqualTo("190.236.10.20");
        assertThat(AuditoriaDataSource.sinPuerto("190.236.10.20")).isEqualTo("190.236.10.20");
        assertThat(AuditoriaDataSource.sinPuerto("[2001:db8::1]:443")).isEqualTo("2001:db8::1");
        assertThat(AuditoriaDataSource.sinPuerto("2001:db8::1")).isEqualTo("2001:db8::1");
    }
}
