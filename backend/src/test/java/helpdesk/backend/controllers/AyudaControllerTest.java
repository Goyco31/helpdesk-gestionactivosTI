package helpdesk.backend.controllers;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;

/** Modulo de Ayuda: los dos manuales estan empaquetados en la API y se sirven como PDF. */
class AyudaControllerTest {

    private final AyudaController controller = new AyudaController();

    @Test
    @DisplayName("Manual de usuario: PDF que se abre en el navegador")
    void manualUsuario() throws Exception {
        var r = controller.manualUsuario();
        assertThat(r.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PDF);
        assertThat(r.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION)).startsWith("inline");
        assertThat(new String(r.getBody(), 0, 5)).isEqualTo("%PDF-");
    }

    @Test
    @DisplayName("Manual tecnico: PDF que se abre en el navegador")
    void manualTecnico() throws Exception {
        var r = controller.manualTecnico();
        assertThat(r.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PDF);
        assertThat(new String(r.getBody(), 0, 5)).isEqualTo("%PDF-");
    }
}
