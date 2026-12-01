package helpdesk.backend.services;

import helpdesk.backend.dtos.UsuarioDetalle;
import helpdesk.backend.dtos.UsuarioResumen;
import helpdesk.backend.dtos.UsuarioUpdateRequest;
import helpdesk.backend.repositories.ActivoRepository;
import helpdesk.backend.entities.Rol;
import helpdesk.backend.entities.Usuario;
import helpdesk.backend.exceptions.ApiException;
import helpdesk.backend.repositories.RolRepository;
import helpdesk.backend.repositories.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

/**
 * Gestion de usuarios y roles (HU-14, RF01).
 *
 * Reglas:
 *  - Solo un ADMIN cambia roles (ver UsuarioController).
 *  - Un administrador no puede cambiar su propio rol (evita quedarse sin acceso por error).
 *  - Siempre debe quedar al menos un administrador.
 *  - El cambio rige desde la siguiente peticion: el rol se lee de la BD en cada request.
 *
 * Mantenimiento de cuentas (V12):
 *  - Las cuentas no se borran (tienen tickets, actas y movimientos): se desactivan.
 *  - Una cuenta desactivada no inicia sesion, sus tokens dejan de valer y no recibe activos.
 *  - Nadie desactiva su propia cuenta y siempre queda al menos un administrador activo.
 *  - No se desactiva a quien tiene activos asignados: primero se registra la devolucion.
 */
@Service
@RequiredArgsConstructor
public class UsuarioService {

    private static final Logger log = LoggerFactory.getLogger(UsuarioService.class);
    private static final Set<String> ROLES_VALIDOS = Set.of("admin", "soporte", "usuario");

    private static final String FORMATO_DNI = "^\\d{8}$";

    private final UsuarioRepository usuarioRepository;
    private final RolRepository rolRepository;
    private final ActivoRepository activoRepository;
    private final CatalogoService catalogos;

    @Transactional(readOnly = true)
    public List<UsuarioResumen> listar() {
        return listar(false);
    }

    /** Por defecto solo cuentas activas (listas para asignar); el mantenimiento pide todas. */
    @Transactional(readOnly = true)
    public List<UsuarioResumen> listar(boolean incluirInactivos) {
        return usuarioRepository.findAll(Sort.by("apellidos", "nombres")).stream()
                .filter(u -> incluirInactivos || u.isActivo())
                .map(UsuarioResumen::de).toList();
    }

    @Transactional(readOnly = true)
    public UsuarioDetalle detalle(Integer id) {
        Usuario u = buscar(id);
        return UsuarioDetalle.de(u, activoRepository.countByUsuarioActualId(id));
    }

    @Transactional
    public UsuarioDetalle actualizar(Integer id, UsuarioUpdateRequest r, String correoAdmin) {
        Usuario u = buscar(id);
        if (r == null || vacio(r.nombres()) || vacio(r.apellidos())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Nombres y apellidos son obligatorios");
        }
        String dni = r.dni() == null ? "" : r.dni().trim();
        if (!dni.matches(FORMATO_DNI)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "El DNI debe tener exactamente 8 dígitos numéricos");
        }
        if (usuarioRepository.existsByDniAndIdNot(dni, id)) {
            throw new ApiException(HttpStatus.CONFLICT, "Ya existe otro usuario con ese DNI");
        }
        String celular = vacio(r.celular()) ? null : r.celular().trim();
        if (celular != null && !celular.matches("^[0-9+ ]{6,20}$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "El celular solo puede tener números, espacios y +");
        }
        u.setNombres(normalizar(r.nombres(), 100, "Nombres"));
        u.setApellidos(normalizar(r.apellidos(), 100, "Apellidos"));
        u.setDni(dni);
        u.setCargo(vacio(r.cargo()) ? null : normalizar(r.cargo(), 100, "Cargo"));
        u.setCelular(celular);
        // Un valor de catalogo desactivado se conserva si no se cambia; uno nuevo debe estar activo
        if (!CatalogoService.esElMismo(u.getArea(), r.area())) u.setArea(catalogos.area(r.area()));
        if (!CatalogoService.esElMismo(u.getSede(), r.sede())) u.setSede(catalogos.sede(r.sede()));
        if (!CatalogoService.esElMismo(u.getSociedad(), r.sociedad())) u.setSociedad(catalogos.sociedad(r.sociedad()));
        usuarioRepository.save(u);
        log.info("Datos de {} actualizados por {}", u.getCorreo(), correoAdmin);
        return UsuarioDetalle.de(u, activoRepository.countByUsuarioActualId(id));
    }

    @Transactional
    public UsuarioResumen cambiarEstado(Integer id, Boolean activo, String correoAdmin) {
        if (activo == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Indica si la cuenta queda activa (true) o desactivada (false)");
        }
        Usuario u = buscar(id);
        if (u.isActivo() == activo) {
            return UsuarioResumen.de(u);
        }
        if (!activo) {
            if (u.getCorreo().equalsIgnoreCase(correoAdmin)) {
                throw new ApiException(HttpStatus.CONFLICT, "No puedes desactivar tu propia cuenta.");
            }
            if (u.getRol().getNombre().equalsIgnoreCase("admin")
                    && usuarioRepository.countByRolNombreIgnoreCaseAndActivoTrue("admin") <= 1) {
                throw new ApiException(HttpStatus.CONFLICT, "Debe quedar al menos un administrador activo en el sistema.");
            }
            long asignados = activoRepository.countByUsuarioActualId(id);
            if (asignados > 0) {
                throw new ApiException(HttpStatus.CONFLICT, u.getNombreCompleto() + " tiene " + asignados
                        + (asignados == 1 ? " activo asignado" : " activos asignados")
                        + ". Registra la devolución antes de desactivar la cuenta.");
            }
        }
        u.setActivo(activo);
        usuarioRepository.save(u);
        log.info("Cuenta de {} {} por {}", u.getCorreo(), activo ? "activada" : "desactivada", correoAdmin);
        return UsuarioResumen.de(u);
    }

    private Usuario buscar(Integer id) {
        return usuarioRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No existe el usuario " + id));
    }

    private static boolean vacio(String s) {
        return s == null || s.isBlank();
    }

    private static String normalizar(String s, int max, String campo) {
        String limpio = s.trim().replaceAll("\\s+", " ");
        if (limpio.length() > max) {
            throw new ApiException(HttpStatus.BAD_REQUEST, campo + " no puede superar " + max + " caracteres");
        }
        return limpio;
    }

    @Transactional
    public UsuarioResumen cambiarRol(Integer id, String nuevoRol, String correoAdmin) {
        String nombreRol = nuevoRol == null ? "" : nuevoRol.trim().toLowerCase();
        if (!ROLES_VALIDOS.contains(nombreRol)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Rol inválido. Valores permitidos: admin, soporte, usuario");
        }

        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No existe el usuario " + id));

        if (usuario.getCorreo().equalsIgnoreCase(correoAdmin)) {
            throw new ApiException(HttpStatus.CONFLICT, "No puedes cambiar tu propio rol. Pídeselo a otro administrador.");
        }

        String rolActual = usuario.getRol().getNombre().toLowerCase();
        if (rolActual.equals(nombreRol)) {
            return UsuarioResumen.de(usuario);
        }
        if (rolActual.equals("admin") && usuario.isActivo()
                && usuarioRepository.countByRolNombreIgnoreCaseAndActivoTrue("admin") <= 1) {
            throw new ApiException(HttpStatus.CONFLICT, "Debe quedar al menos un administrador en el sistema.");
        }

        Rol rol = rolRepository.findByNombreIgnoreCase(nombreRol)
                .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "El rol '" + nombreRol + "' no existe en la base de datos"));
        usuario.setRol(rol);
        usuarioRepository.save(usuario);

        // Queda registro de quien hizo el cambio (auditoria basica en el log)
        log.info("Rol de {} cambiado de {} a {} por {}", usuario.getCorreo(), rolActual, nombreRol, correoAdmin);
        return UsuarioResumen.de(usuario);
    }
}
