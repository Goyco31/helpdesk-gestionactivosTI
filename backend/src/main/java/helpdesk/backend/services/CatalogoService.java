package helpdesk.backend.services;

import helpdesk.backend.entities.Area;
import helpdesk.backend.entities.Catalogo;
import helpdesk.backend.entities.CategoriaActivo;
import helpdesk.backend.entities.Sede;
import helpdesk.backend.entities.Sociedad;
import helpdesk.backend.exceptions.ApiException;
import helpdesk.backend.repositories.AreaRepository;
import helpdesk.backend.repositories.CategoriaActivoRepository;
import helpdesk.backend.repositories.SedeRepository;
import helpdesk.backend.repositories.SociedadRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.function.Function;

/**
 * Busca valores de los catalogos por nombre. Si el nombre no existe responde 400,
 * asi nunca se guarda un texto libre distinto a los valores oficiales.
 * Un valor desactivado por el administrador (V12) no se acepta en registros nuevos.
 */
@Service
@RequiredArgsConstructor
public class CatalogoService {

    private final AreaRepository areaRepository;
    private final SedeRepository sedeRepository;
    private final SociedadRepository sociedadRepository;
    private final CategoriaActivoRepository categoriaRepository;

    public Area area(String nombre) {
        return buscar(nombre, "área", areaRepository::findByNombreIgnoreCase);
    }

    public Sede sede(String nombre) {
        return buscar(nombre, "sede", sedeRepository::findByNombreIgnoreCase);
    }

    public Sociedad sociedad(String nombre) {
        return buscar(nombre, "sociedad", sociedadRepository::findByNombreIgnoreCase);
    }

    public CategoriaActivo categoria(String nombre) {
        return buscar(nombre, "categoría", categoriaRepository::findByNombreIgnoreCase);
    }

    /** true si el nombre recibido es el valor que ya tiene el registro (se acepta aunque este desactivado). */
    public static boolean esElMismo(Catalogo actual, String nombre) {
        return actual != null && nombre != null && actual.getNombre().equalsIgnoreCase(nombre.trim());
    }

    private static <T extends Catalogo> T buscar(String nombre, String campo, Function<String, Optional<T>> finder) {
        if (nombre == null || nombre.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "El campo " + campo + " es obligatorio");
        }
        T valor = finder.apply(nombre.trim())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST,
                        "Valor de " + campo + " no válido: " + nombre));
        if (!valor.isActivo()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "El valor de " + campo + " «" + valor.getNombre() + "» está desactivado");
        }
        return valor;
    }
}
