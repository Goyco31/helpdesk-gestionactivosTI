package helpdesk.backend.services;

import helpdesk.backend.dtos.ComentarioDto;
import helpdesk.backend.dtos.TicketRequest;
import helpdesk.backend.entities.TicketComentario;
import helpdesk.backend.repositories.TicketComentarioRepository;
import helpdesk.backend.entities.Ticket;
import helpdesk.backend.entities.Usuario;
import helpdesk.backend.exceptions.ApiException;
import helpdesk.backend.repositories.TicketRepository;
import helpdesk.backend.repositories.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class TicketService {

    private static final Set<String> PRIORIDADES = Set.of("Baja", "Media", "Alta");
    private static final Set<String> ESTADOS = Set.of(
            Ticket.ABIERTO, Ticket.EN_PROCESO, Ticket.RESUELTO, Ticket.CERRADO);
    private static final Set<String> CODIGOS_SOLICITUD = Set.of(
            "SOL-01", "SOL-02", "SOL-03", "SOL-04", "SOL-05", "SOL-06");

    private final TicketRepository ticketRepository;
    private final UsuarioRepository usuarioRepository;
    private final TicketComentarioRepository comentarioRepository;

    @Transactional
    public Ticket crearTicket(TicketRequest request, String correoUsuario) {
        Usuario autor = usuarioRepository.findByCorreo(correoUsuario)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Usuario no encontrado en la base de datos"));

        if (esVacio(request.getAsunto()) || esVacio(request.getCategoria())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "El asunto y la categoría son obligatorios");
        }
        if (request.getPrioridad() == null || !PRIORIDADES.contains(request.getPrioridad())) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Prioridad no válida. Valores permitidos: " + String.join(", ", PRIORIDADES));
        }

        String codigo = esVacio(request.getCodigoSolicitud()) ? null : request.getCodigoSolicitud().trim().toUpperCase();
        if (codigo != null && !CODIGOS_SOLICITUD.contains(codigo)) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Código de solicitud no válido. Valores permitidos: SOL-01 a SOL-06");
        }

        Ticket nuevoTicket = new Ticket();
        nuevoTicket.setCodigoSolicitud(codigo);
        nuevoTicket.setUsuario(autor);
        nuevoTicket.setAsunto(request.getAsunto().trim());
        nuevoTicket.setDescripcion(request.getDescripcion() == null || request.getDescripcion().isBlank()
                ? null : request.getDescripcion().trim());
        nuevoTicket.setCategoria(request.getCategoria().trim());
        nuevoTicket.setPrioridad(request.getPrioridad());
        nuevoTicket.setEstado(Ticket.ABIERTO);

        return ticketRepository.save(nuevoTicket);
    }

    /**
     * Control de acceso a nivel de datos: un USUARIO solo ve los tickets que el mismo creo.
     */
    @Transactional(readOnly = true)
    public List<Ticket> listarSegunRol(Authentication auth) {
        return listarSegunRol(auth, null, null);
    }

    /**
     * Tickets visibles para el rol, con busqueda: texto libre (n.° de ticket, asunto,
     * descripcion, categoria, codigo de solicitud o solicitante) y prioridad.
     * USUARIO solo encuentra sus propios tickets. Lo mas reciente primero.
     */
    @Transactional(readOnly = true)
    public List<Ticket> listarSegunRol(Authentication auth, String texto, String prioridad) {
        Integer soloDelUsuario = esPersonalTI(auth) ? null : usuarioAutenticado(auth).getId();
        return ticketRepository.findAll(especificacion(soloDelUsuario, texto, prioridad),
                Sort.by(Sort.Direction.DESC, "id"));
    }

    static Specification<Ticket> especificacion(Integer usuarioId, String texto, String prioridad) {
        return (root, query, cb) -> {
            List<Predicate> condiciones = new ArrayList<>();
            if (usuarioId != null) {
                condiciones.add(cb.equal(root.get("usuario").get("id"), usuarioId));
            }
            if (Busqueda.tieneTexto(prioridad)) {
                condiciones.add(cb.equal(root.get("prioridad"), prioridad.trim()));
            }
            if (Busqueda.tieneTexto(texto)) {
                Join<Ticket, Usuario> solicitante = root.join("usuario", JoinType.LEFT);
                Predicate porTexto = Busqueda.algunCampoContiene(cb, Busqueda.patron(texto),
                        root.get("asunto"), root.get("descripcion"), root.get("categoria"), root.get("codigoSolicitud"),
                        solicitante.get("nombres"), solicitante.get("apellidos"), solicitante.get("correo"));
                Integer id = Busqueda.comoId(texto);
                condiciones.add(id == null ? porTexto : cb.or(porTexto, cb.equal(root.get("id"), id)));
            }
            return cb.and(condiciones.toArray(Predicate[]::new));
        };
    }

    @Transactional(readOnly = true)
    public Ticket obtener(Integer id, Authentication auth) {
        Ticket ticket = buscar(id);
        if (!esPersonalTI(auth) && !ticket.getUsuario().getId().equals(usuarioAutenticado(auth).getId())) {
            // Se responde 404 para no revelar que el ticket existe
            throw new ApiException(HttpStatus.NOT_FOUND, "No existe el ticket #" + id);
        }
        return ticket;
    }

    /**
     * RF10: Soporte/Admin actualiza el estado del ticket. Al resolverlo o cerrarlo se registra
     * fecha_finalizacion, que alimenta los KPI de cumplimiento de SLA y MTTR.
     */
    @Transactional
    public Ticket actualizarEstado(Integer id, String nuevoEstado, String correoTecnico) {
        if (nuevoEstado == null || !ESTADOS.contains(nuevoEstado)) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Estado no válido. Valores permitidos: " + String.join(", ", ESTADOS));
        }
        Ticket ticket = buscar(id);
        if (Ticket.CERRADO.equals(ticket.getEstado())) {
            throw new ApiException(HttpStatus.CONFLICT, "El ticket #" + id + " está Cerrado y no puede modificarse");
        }
        // Control de aprobacion (seccion 8.1.4): un acceso privilegiado no avanza sin aprobacion registrada
        if (!ticket.isAprobado() && !Ticket.ABIERTO.equals(nuevoEstado)) {
            throw new ApiException(HttpStatus.CONFLICT, "El ticket #" + id + " es una solicitud de acceso privilegiado ("
                    + ticket.getCodigoSolicitud() + "): registre la aprobación de la Jefatura de TI antes de pasarlo a "
                    + nuevoEstado);
        }

        boolean finaliza = Ticket.RESUELTO.equals(nuevoEstado) || Ticket.CERRADO.equals(nuevoEstado);
        if (finaliza && ticket.getFechaFinalizacion() == null) {
            ticket.setFechaFinalizacion(LocalDateTime.now());
        } else if (!finaliza) {
            ticket.setFechaFinalizacion(null); // reabierto
        }
        ticket.setEstado(nuevoEstado);

        if (ticket.getTecnico() == null) {
            ticket.setTecnico(usuarioRepository.findByCorreo(correoTecnico).orElse(null));
        }
        return ticketRepository.save(ticket);
    }

    /**
     * Registra la aprobacion de la Jefatura de TI (rol Administrador) para una solicitud de
     * acceso privilegiado. Guarda quien aprobo, cuando y la evidencia (ej. correo de aprobacion),
     * y deja un comentario en el ticket para la trazabilidad.
     */
    @Transactional
    public Ticket registrarAprobacion(Integer id, String evidencia, String correoAprobador) {
        Ticket ticket = buscar(id);
        if (!ticket.isRequiereAprobacion()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "El ticket #" + id
                    + " no es una solicitud de acceso privilegiado (SOL-04 o SOL-05); no requiere aprobación");
        }
        if (ticket.getAprobadoPor() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "El ticket #" + id + " ya tiene la aprobación registrada");
        }
        if (Ticket.CERRADO.equals(ticket.getEstado())) {
            throw new ApiException(HttpStatus.CONFLICT, "El ticket #" + id + " está Cerrado");
        }
        if (esVacio(evidencia) || evidencia.trim().length() < 10) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Indique la evidencia de la aprobación (por ejemplo, asunto y fecha del correo de la Jefatura de TI)");
        }
        if (evidencia.length() > 300) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "La evidencia no puede superar 300 caracteres");
        }
        Usuario aprobador = usuarioRepository.findByCorreo(correoAprobador)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Usuario no encontrado en la base de datos"));

        ticket.setAprobadoPor(aprobador);
        ticket.setFechaAprobacion(LocalDateTime.now());
        ticket.setEvidenciaAprobacion(evidencia.trim());
        Ticket guardado = ticketRepository.save(ticket);

        TicketComentario c = new TicketComentario();
        c.setTicket(guardado);
        c.setAutor(aprobador);
        c.setTexto("Aprobación de la Jefatura de TI registrada. Evidencia: " + evidencia.trim());
        comentarioRepository.save(c);
        return guardado;
    }

    // ------------------------------------------------------------------
    // Comentarios (seguimiento y resolucion)
    // ------------------------------------------------------------------

    /** Comentarios del ticket. El colaborador solo ve los de sus propios tickets. */
    @Transactional(readOnly = true)
    public List<ComentarioDto> comentarios(Integer ticketId, Authentication auth) {
        obtener(ticketId, auth); // valida acceso (404 si no es suyo)
        return comentarioRepository.findByTicketIdOrderByFechaAscIdAsc(ticketId)
                .stream().map(ComentarioDto::de).toList();
    }

    @Transactional
    public ComentarioDto comentar(Integer ticketId, String texto, Authentication auth) {
        Ticket ticket = obtener(ticketId, auth);
        if (texto == null || texto.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "El comentario no puede estar vacío");
        }
        if (texto.length() > 1000) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "El comentario no puede superar 1000 caracteres");
        }
        if (Ticket.CERRADO.equals(ticket.getEstado())) {
            throw new ApiException(HttpStatus.CONFLICT, "El ticket #" + ticketId + " está Cerrado");
        }
        TicketComentario c = new TicketComentario();
        c.setTicket(ticket);
        c.setAutor(usuarioAutenticado(auth));
        c.setTexto(texto.trim());
        return ComentarioDto.de(comentarioRepository.save(c));
    }

    private Ticket buscar(Integer id) {
        return ticketRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No existe el ticket #" + id));
    }

    private Usuario usuarioAutenticado(Authentication auth) {
        return usuarioRepository.findByCorreo(auth.getName())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Usuario no encontrado en la base de datos"));
    }

    private static boolean esPersonalTI(Authentication auth) {
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(r -> r.equals("ROLE_ADMIN") || r.equals("ROLE_SOPORTE"));
    }

    private static boolean esVacio(String s) {
        return s == null || s.isBlank();
    }
}
