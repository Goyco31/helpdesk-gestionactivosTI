package helpdesk.backend.repositories;

import helpdesk.backend.entities.Ticket;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import java.util.List;

public interface TicketRepository extends JpaRepository<Ticket, Integer>, JpaSpecificationExecutor<Ticket> {
    // Permite listar los tickets de un usuario específico
    List<Ticket> findByUsuarioId(Integer usuarioId);
}