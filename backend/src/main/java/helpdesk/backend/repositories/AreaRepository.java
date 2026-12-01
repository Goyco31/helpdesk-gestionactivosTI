package helpdesk.backend.repositories;

import helpdesk.backend.entities.Area;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AreaRepository extends JpaRepository<Area, Integer> {
    Optional<Area> findByNombreIgnoreCase(String nombre);

    // Solo los activos, para las listas desplegables
    List<Area> findByActivoTrue(Sort sort);
}
