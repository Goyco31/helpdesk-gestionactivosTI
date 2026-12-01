package helpdesk.backend.services;

import helpdesk.backend.dtos.CatalogoItem;
import helpdesk.backend.entities.Area;
import helpdesk.backend.entities.Catalogo;
import helpdesk.backend.entities.CategoriaActivo;
import helpdesk.backend.entities.Sede;
import helpdesk.backend.entities.Sociedad;
import helpdesk.backend.exceptions.ApiException;
import helpdesk.backend.repositories.ActivoRepository;
import helpdesk.backend.repositories.AreaRepository;
import helpdesk.backend.repositories.CategoriaActivoRepository;
import helpdesk.backend.repositories.SedeRepository;
import helpdesk.backend.repositories.SociedadRepository;
import helpdesk.backend.repositories.UsuarioRepository;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Mantenimiento (CRUD) de los catalogos: areas, sedes, sociedades y categorias de activo.
 *
 * Reglas:
 *  - El nombre es obligatorio, unico (sin distinguir mayusculas) y respeta el largo de la columna.
 *  - No se borra: se desactiva. Los registros que ya lo usan lo conservan; deja de
 *    ofrecerse en las listas para registros nuevos (CatalogoService lo rechaza).
 *  - Renombrar actualiza el nombre en todos los registros que lo usan (es una referencia por id).
 *  - Las actas ya emitidas no cambian: guardan su propia copia de los datos.
 */
@Service
public class MantenimientoCatalogoService {

    /** Definicion de cada catalogo mantenible. */
    private record Tipo(String etiqueta, int largoMaximo, JpaRepository<Catalogo, Integer> repositorio,
                        Supplier<Catalogo> nuevo, Function<Integer, Long> usos) {}

    private final Map<String, Tipo> tipos;

    @SuppressWarnings({"unchecked", "rawtypes"})
    public MantenimientoCatalogoService(AreaRepository areas, SedeRepository sedes, SociedadRepository sociedades,
                                        CategoriaActivoRepository categorias, ActivoRepository activos,
                                        UsuarioRepository usuarios) {
        this.tipos = Map.of(
                "areas", new Tipo("área", 50, (JpaRepository) areas, Area::new, usuarios::countByAreaId),
                "sedes", new Tipo("sede", 50, (JpaRepository) sedes, Sede::new,
                        id -> activos.countBySedeId(id) + usuarios.countBySedeId(id)),
                "sociedades", new Tipo("sociedad", 100, (JpaRepository) sociedades, Sociedad::new,
                        id -> activos.countBySociedadId(id) + usuarios.countBySociedadId(id)),
                "categorias", new Tipo("categoría", 50, (JpaRepository) categorias, CategoriaActivo::new,
                        activos::countByCategoriaId));
    }

    @Transactional(readOnly = true)
    public List<CatalogoItem> listar(String tipo) {
        Tipo t = tipo(tipo);
        return t.repositorio().findAll(Sort.by("nombre")).stream().map(c -> item(t, c)).toList();
    }

    @Transactional
    public CatalogoItem crear(String tipo, String nombre) {
        Tipo t = tipo(tipo);
        String limpio = validarNombre(t, nombre, null);
        Catalogo c = t.nuevo().get();
        c.setNombre(limpio);
        c.setActivo(true);
        return item(t, t.repositorio().save(c));
    }

    @Transactional
    public CatalogoItem renombrar(String tipo, Integer id, String nombre) {
        Tipo t = tipo(tipo);
        Catalogo c = buscar(t, id);
        c.setNombre(validarNombre(t, nombre, id));
        return item(t, t.repositorio().save(c));
    }

    @Transactional
    public CatalogoItem cambiarEstado(String tipo, Integer id, Boolean activo) {
        if (activo == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Indica si el valor queda activo (true) o desactivado (false)");
        }
        Tipo t = tipo(tipo);
        Catalogo c = buscar(t, id);
        if (!activo && c.isActivo()) {
            long activosRestantes = t.repositorio().findAll().stream().filter(Catalogo::isActivo).count() - 1;
            if (activosRestantes < 1) {
                throw new ApiException(HttpStatus.CONFLICT,
                        "Debe quedar al menos un valor activo de " + t.etiqueta() + " para poder registrar.");
            }
        }
        c.setActivo(activo);
        return item(t, t.repositorio().save(c));
    }

    // ------------------------------------------------------------------

    private Tipo tipo(String tipo) {
        Tipo t = tipo == null ? null : tipos.get(tipo.toLowerCase());
        if (t == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Catálogo no válido: use areas, sedes, sociedades o categorias");
        }
        return t;
    }

    private static Catalogo buscar(Tipo t, Integer id) {
        return t.repositorio().findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No existe el valor " + id + " de " + t.etiqueta()));
    }

    private static String validarNombre(Tipo t, String nombre, Integer idActual) {
        String limpio = nombre == null ? "" : nombre.trim().replaceAll("\\s+", " ");
        if (limpio.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "El nombre de la " + t.etiqueta() + " es obligatorio");
        }
        if (limpio.length() > t.largoMaximo()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "El nombre no puede superar " + t.largoMaximo() + " caracteres");
        }
        boolean repetido = t.repositorio().findAll().stream()
                .anyMatch(c -> c.getNombre().equalsIgnoreCase(limpio) && !c.getId().equals(idActual));
        if (repetido) {
            throw new ApiException(HttpStatus.CONFLICT, "Ya existe una " + t.etiqueta() + " llamada «" + limpio + "»");
        }
        return limpio;
    }

    private static CatalogoItem item(Tipo t, Catalogo c) {
        return new CatalogoItem(c.getId(), c.getNombre(), c.isActivo(), t.usos().apply(c.getId()));
    }
}
