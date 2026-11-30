package helpdesk.backend.controllers;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;

/**
 * Modulo de Ayuda: manuales del sistema en PDF, servidos solo a usuarios con sesion.
 * Manual de usuario: todos los roles. Manual tecnico: personal de TI (SecurityConfig).
 */
@RestController
@RequestMapping("/api/ayuda")
public class AyudaController {

    @GetMapping("/manual-usuario")
    public ResponseEntity<byte[]> manualUsuario() throws IOException {
        return pdf("ayuda/manual-usuario.pdf", "Manual de Usuario - Helpdesk TI Terpel.pdf");
    }

    @GetMapping("/manual-tecnico")
    public ResponseEntity<byte[]> manualTecnico() throws IOException {
        return pdf("ayuda/manual-tecnico.pdf", "Manual Tecnico - Helpdesk TI Terpel.pdf");
    }

    private static ResponseEntity<byte[]> pdf(String recurso, String nombre) throws IOException {
        try (InputStream in = new ClassPathResource(recurso).getInputStream()) {
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_PDF)
                    .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePrivate())
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.inline().filename(nombre).build().toString())
                    .body(in.readAllBytes());
        }
    }
}
