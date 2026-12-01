package helpdesk.backend.controllers;

import helpdesk.backend.dtos.CatalogoItem;
import helpdesk.backend.dtos.CatalogoRequest;
import helpdesk.backend.dtos.EstadoRequest;
import helpdesk.backend.services.MantenimientoCatalogoService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Mantenimiento de catalogos (areas, sedes, sociedades, categorias).
 * Ruta bajo /api/admin: solo ADMIN (SecurityConfig).
 */
@RestController
@RequestMapping("/api/admin/catalogos/{tipo}")
public class MantenimientoCatalogoController {

    private final MantenimientoCatalogoService service;

    public MantenimientoCatalogoController(MantenimientoCatalogoService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<List<CatalogoItem>> listar(@PathVariable String tipo) {
        return ResponseEntity.ok(service.listar(tipo));
    }

    @PostMapping
    public ResponseEntity<CatalogoItem> crear(@PathVariable String tipo, @RequestBody CatalogoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.crear(tipo, request.nombre()));
    }

    @PutMapping("/{id}")
    public ResponseEntity<CatalogoItem> renombrar(@PathVariable String tipo, @PathVariable Integer id,
                                                  @RequestBody CatalogoRequest request) {
        return ResponseEntity.ok(service.renombrar(tipo, id, request.nombre()));
    }

    @PatchMapping("/{id}/estado")
    public ResponseEntity<CatalogoItem> cambiarEstado(@PathVariable String tipo, @PathVariable Integer id,
                                                      @RequestBody EstadoRequest request) {
        return ResponseEntity.ok(service.cambiarEstado(tipo, id, request.activo()));
    }
}
