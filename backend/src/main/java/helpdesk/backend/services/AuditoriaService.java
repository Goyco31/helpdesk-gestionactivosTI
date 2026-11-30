package helpdesk.backend.services;

import helpdesk.backend.dtos.AuditoriaResponse;
import helpdesk.backend.entities.Auditoria;
import helpdesk.backend.exceptions.ApiException;
import helpdesk.backend.repositories.AuditoriaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Set;

/** Consulta de la tabla auditoria (solo lectura; la escribe el trigger de la BD). */
@Service
public class AuditoriaService {

    static final ZoneId LIMA = ZoneId.of("America/Lima");
    static final Set<String> OPERACIONES = Set.of("INSERT", "UPDATE", "DELETE");
    static final int MAX_TAMANO = 100;

    private final AuditoriaRepository repository;

    public AuditoriaService(AuditoriaRepository repository) {
        this.repository = repository;
    }

    public record Filtro(String tabla, String operacion, String usuario, Integer registroId,
                         LocalDate desde, LocalDate hasta) {}

    @Transactional(readOnly = true)
    public AuditoriaResponse.Pagina buscar(Filtro f, int pagina, int tamano) {
        if (pagina < 0 || tamano < 1 || tamano > MAX_TAMANO) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Página o tamaño inválidos (tamaño máximo " + MAX_TAMANO + ")");
        }
        if (f.desde() != null && f.hasta() != null && f.hasta().isBefore(f.desde())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "La fecha «hasta» no puede ser anterior a «desde»");
        }
        Page<Auditoria> page = repository.findAll(especificacion(f),
                PageRequest.of(pagina, tamano, Sort.by(Sort.Direction.DESC, "fecha", "id")));
        return new AuditoriaResponse.Pagina(page.map(AuditoriaResponse::de).getContent(),
                page.getTotalElements(), page.getNumber(), page.getTotalPages());
    }

    static Specification<Auditoria> especificacion(Filtro f) {
        Specification<Auditoria> spec = (root, q, cb) -> cb.conjunction();
        if (tieneTexto(f.tabla())) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("tabla"), f.tabla().trim()));
        }
        if (tieneTexto(f.operacion())) {
            String op = f.operacion().trim().toUpperCase();
            if (!OPERACIONES.contains(op)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Operación inválida: use INSERT, UPDATE o DELETE");
            }
            spec = spec.and((root, q, cb) -> cb.equal(root.get("operacion"), op));
        }
        if (tieneTexto(f.usuario())) {
            String patron = "%" + f.usuario().trim().toLowerCase() + "%";
            spec = spec.and((root, q, cb) -> cb.like(cb.lower(root.<String>get("usuarioApp")), patron));
        }
        if (f.registroId() != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("registroId"), f.registroId()));
        }
        if (f.desde() != null) {
            var inicio = f.desde().atStartOfDay(LIMA).toOffsetDateTime();
            spec = spec.and((root, q, cb) -> cb.greaterThanOrEqualTo(root.<OffsetDateTime>get("fecha"), inicio));
        }
        if (f.hasta() != null) {
            var fin = f.hasta().plusDays(1).atStartOfDay(LIMA).toOffsetDateTime();
            spec = spec.and((root, q, cb) -> cb.lessThan(root.<OffsetDateTime>get("fecha"), fin));
        }
        return spec;
    }

    private static boolean tieneTexto(String s) {
        return s != null && !s.isBlank();
    }
}
