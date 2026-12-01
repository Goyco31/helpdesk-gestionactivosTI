package helpdesk.backend.entities;

import jakarta.persistence.*;
import lombok.Data;

/** Departamento del colaborador (Sistemas, Legal, Contabilidad...). */
@Data
@Entity
@Table(name = "area")
public class Area implements Catalogo {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, unique = true)
    private String nombre;

    // false = desactivado: no se ofrece para nuevos registros (V12)
    @Column(nullable = false)
    private boolean activo = true;
}
