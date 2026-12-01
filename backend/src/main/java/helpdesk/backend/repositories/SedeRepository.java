package helpdesk.backend.repositories;

import helpdesk.backend.entities.Sede;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SedeRepository extends JpaRepository<Sede, Integer> {
    Optional<Sede> findByNombreIgnoreCase(String nombre);

    // Solo los activos, para las listas desplegables
    List<Sede> findByActivoTrue(Sort sort);
}
