package helpdesk.backend.controllers;

import helpdesk.backend.dtos.CambioRolRequest;
import helpdesk.backend.dtos.EstadoRequest;
import helpdesk.backend.dtos.UsuarioDetalle;
import helpdesk.backend.dtos.UsuarioResumen;
import helpdesk.backend.dtos.UsuarioUpdateRequest;
import helpdesk.backend.services.UsuarioService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/usuarios")
@RequiredArgsConstructor
public class UsuarioController {

    private final UsuarioService usuarioService;

    // Lista de usuarios (ADMIN y SOPORTE, ver SecurityConfig). Solo cuentas activas,
    // salvo ?incluirInactivos=true (pantalla de mantenimiento)
    @GetMapping
    public ResponseEntity<List<UsuarioResumen>> listar(@RequestParam(defaultValue = "false") boolean incluirInactivos) {
        return ResponseEntity.ok(usuarioService.listar(incluirInactivos));
    }

    // Mantenimiento: datos completos para editar (solo ADMIN)
    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UsuarioDetalle> detalle(@PathVariable Integer id) {
        return ResponseEntity.ok(usuarioService.detalle(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UsuarioDetalle> actualizar(@PathVariable Integer id, @RequestBody UsuarioUpdateRequest request,
                                                     Authentication auth) {
        return ResponseEntity.ok(usuarioService.actualizar(id, request, auth.getName()));
    }

    // Activar o desactivar la cuenta (no se borra: tiene tickets, actas y movimientos)
    @PatchMapping("/{id}/estado")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UsuarioResumen> cambiarEstado(@PathVariable Integer id, @RequestBody EstadoRequest request,
                                                        Authentication auth) {
        return ResponseEntity.ok(usuarioService.cambiarEstado(id, request.activo(), auth.getName()));
    }

    // HU-14: solo el administrador cambia roles
    @PatchMapping("/{id}/rol")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UsuarioResumen> cambiarRol(@PathVariable Integer id,
                                                     @RequestBody CambioRolRequest request,
                                                     Authentication auth) {
        return ResponseEntity.ok(usuarioService.cambiarRol(id, request.rol(), auth.getName()));
    }
}
