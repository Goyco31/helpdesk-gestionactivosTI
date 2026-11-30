package helpdesk.backend.controllers;

import helpdesk.backend.dtos.AuditoriaResponse;
import helpdesk.backend.services.AuditoriaService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * Consulta de la auditoria de cambios (tabla auditoria + trigger, V11).
 * Ruta bajo /api/admin: solo ADMIN (SecurityConfig).
 */
@RestController
@RequestMapping("/api/admin/auditoria")
public class AuditoriaController {

    private final AuditoriaService auditoriaService;

    public AuditoriaController(AuditoriaService auditoriaService) {
        this.auditoriaService = auditoriaService;
    }

    // ?tabla=activo&operacion=UPDATE&usuario=admin&registroId=5&desde=2026-11-01&hasta=2026-11-30&pagina=0&tamano=25
    @GetMapping
    public ResponseEntity<AuditoriaResponse.Pagina> buscar(
            @RequestParam(required = false) String tabla,
            @RequestParam(required = false) String operacion,
            @RequestParam(required = false) String usuario,
            @RequestParam(required = false) Integer registroId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "25") int tamano) {
        var filtro = new AuditoriaService.Filtro(tabla, operacion, usuario, registroId, desde, hasta);
        return ResponseEntity.ok(auditoriaService.buscar(filtro, pagina, tamano));
    }
}
