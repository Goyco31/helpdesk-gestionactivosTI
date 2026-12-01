package helpdesk.backend.repositories;

import helpdesk.backend.entities.CategoriaActivo;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CategoriaActivoRepository extends JpaRepository<CategoriaActivo, Integer> {
    Optional<CategoriaActivo> findByNombreIgnoreCase(String nombre);

    // Solo los activos, para las listas desplegables
    List<CategoriaActivo> findByActivoTrue(Sort sort);
}
