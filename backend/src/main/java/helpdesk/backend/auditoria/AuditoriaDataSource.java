package helpdesk.backend.auditoria;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

/**
 * Envuelve el pool de conexiones para que el trigger de auditoria (V11) sepa
 * quien hizo cada cambio. Cada vez que la API toma una conexion del pool, fija
 * en la sesion de PostgreSQL:
 *
 *   app.usuario = correo del usuario autenticado (JWT), o vacio si no hay sesion
 *   app.ip      = IP de origen de la solicitud (X-Forwarded-For en Azure)
 *
 * Los valores se fijan siempre, tambien vacios, para que una conexion reutilizada
 * nunca conserve el usuario de la solicitud anterior.
 */
public class AuditoriaDataSource extends DelegatingDataSource {

    static final String SQL = "SELECT set_config('app.usuario', ?, false), set_config('app.ip', ?, false)";

    public AuditoriaDataSource(DataSource destino) {
        super(destino);
    }

    @Override
    public Connection getConnection() throws SQLException {
        return conContexto(super.getConnection());
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        return conContexto(super.getConnection(username, password));
    }

    private Connection conContexto(Connection conexion) throws SQLException {
        try (PreparedStatement ps = conexion.prepareStatement(SQL)) {
            ps.setString(1, usuarioActual());
            ps.setString(2, ipActual());
            ps.execute();
            return conexion;
        } catch (SQLException | RuntimeException e) {
            conexion.close();
            throw e;
        }
    }

    /** Correo del usuario autenticado (el "sub" del JWT), o "" si la solicitud no tiene sesion. */
    static String usuarioActual() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return "";
        }
        return recortar(auth.getName(), 150);
    }

    /** IP del cliente. En Azure App Service llega en X-Forwarded-For como "ip:puerto". */
    static String ipActual() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (!(attrs instanceof ServletRequestAttributes sra)) {
            return "";
        }
        HttpServletRequest request = sra.getRequest();
        String reenviada = request.getHeader("X-Forwarded-For");
        String ip = (reenviada != null && !reenviada.isBlank())
                ? reenviada.split(",")[0].trim()
                : request.getRemoteAddr();
        return recortar(sinPuerto(ip), 45);
    }

    static String sinPuerto(String ip) {
        if (ip == null) return "";
        if (ip.startsWith("[")) {                       // IPv6 con puerto: [::1]:443
            int fin = ip.indexOf(']');
            return fin > 0 ? ip.substring(1, fin) : ip;
        }
        int dosPuntos = ip.indexOf(':');
        if (dosPuntos > 0 && dosPuntos == ip.lastIndexOf(':')) {   // IPv4 con puerto: 1.2.3.4:5678
            return ip.substring(0, dosPuntos);
        }
        return ip;                                      // IPv4 sin puerto o IPv6 sin corchetes
    }

    private static String recortar(String valor, int max) {
        if (valor == null) return "";
        return valor.length() > max ? valor.substring(0, max) : valor;
    }
}
