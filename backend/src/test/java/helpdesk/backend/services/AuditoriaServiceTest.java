package helpdesk.backend.services;

import helpdesk.backend.exceptions.ApiException;
import helpdesk.backend.repositories.AuditoriaRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Consulta de la auditoria: validacion de filtros y orden (lo mas reciente primero). */
@ExtendWith(MockitoExtension.class)
class AuditoriaServiceTest {

    @Mock AuditoriaRepository repository;
    @InjectMocks AuditoriaService service;

    private static AuditoriaService.Filtro filtro(String operacion, LocalDate desde, LocalDate hasta) {
        return new AuditoriaService.Filtro(null, operacion, null, null, desde, hasta);
    }

    @Test
    @DisplayName("Devuelve la pagina pedida, ordenada de lo mas reciente a lo mas antiguo")
    @SuppressWarnings("unchecked")
    void ordenDescendente() {
        when(repository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());

        var r = service.buscar(filtro("update", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)), 2, 25);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findAll(any(Specification.class), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isEqualTo(2);
        assertThat(pageable.getValue().getPageSize()).isEqualTo(25);
        assertThat(pageable.getValue().getSort().getOrderFor("fecha").getDirection()).isEqualTo(Sort.Direction.DESC);
        assertThat(r.total()).isZero();
    }

    @Test
    @DisplayName("Rechaza una operacion que no es INSERT, UPDATE ni DELETE")
    void operacionInvalida() {
        assertThatThrownBy(() -> service.buscar(filtro("DROP", null, null), 0, 25))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("Rechaza un rango de fechas invertido y un tamano de pagina fuera de limite")
    void rangoYTamanoInvalidos() {
        assertThatThrownBy(() -> service.buscar(filtro(null, LocalDate.of(2026, 11, 30), LocalDate.of(2026, 11, 1)), 0, 25))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.buscar(filtro(null, null, null), 0, 500))
                .isInstanceOf(ApiException.class);
        verifyNoInteractions(repository);
    }
}
