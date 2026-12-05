package co.edu.unal.apolo.servicios;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

import co.edu.unal.apolo.dominio.EstadoPqrs;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.persistencia.PqrsRepository;

/** Pruebas de las alertas de plazo (M24, CU-00-HU-05) con el Clock inyectado y DiasHabilesService mockeado. */
@ExtendWith(MockitoExtension.class)
class AlertasPlazoServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 11, 4);

    @Mock private PqrsRepository pqrsRepository;
    @Mock private DiasHabilesService diasHabiles;
    @Mock private NotificacionService notificacionService;

    private AlertasPlazoService servicio;

    @BeforeEach
    void preparar() {
        Clock reloj = Clock.fixed(Instant.parse("2026-11-04T12:00:00Z"), ZoneId.of("America/Bogota"));
        servicio = new AlertasPlazoService(pqrsRepository, diasHabiles, notificacionService, reloj);
    }

    private Pqrs pqrs(Long id, LocalDate fechaLimite) {
        Pqrs pqrs = new Pqrs();
        pqrs.setId(id);
        pqrs.setFechaLimite(fechaLimite);
        return pqrs;
    }

    @Test
    void notificaPlazoProximoCuandoFaltanDosDiasHabilesOMenos() {
        Pqrs caso = pqrs(1L, LocalDate.of(2026, 11, 6));
        when(pqrsRepository.findByEstadoNot(EstadoPqrs.RESUELTA)).thenReturn(List.of(caso));
        when(diasHabiles.diasHabilesRestantes(HOY, caso.getFechaLimite())).thenReturn(2);

        servicio.revisarPlazos();

        verify(notificacionService).notificarPlazoProximo(caso, 2);
        verify(notificacionService, never()).notificarCasoVencido(caso);
    }

    @Test
    void notificaCasoVencidoCuandoLaFechaLimiteYaPaso() {
        Pqrs caso = pqrs(2L, LocalDate.of(2026, 11, 1));
        when(pqrsRepository.findByEstadoNot(EstadoPqrs.RESUELTA)).thenReturn(List.of(caso));
        when(diasHabiles.diasHabilesRestantes(HOY, caso.getFechaLimite())).thenReturn(-1);

        servicio.revisarPlazos();

        verify(notificacionService).notificarCasoVencido(caso);
        verify(notificacionService, never()).notificarPlazoProximo(eq(caso), anyInt());
    }

    @Test
    void noNotificaCuandoFaltanMasDeDosDiasHabiles() {
        Pqrs caso = pqrs(3L, LocalDate.of(2026, 11, 20));
        when(pqrsRepository.findByEstadoNot(EstadoPqrs.RESUELTA)).thenReturn(List.of(caso));
        when(diasHabiles.diasHabilesRestantes(HOY, caso.getFechaLimite())).thenReturn(5);

        servicio.revisarPlazos();

        verify(notificacionService, never()).notificarPlazoProximo(eq(caso), anyInt());
        verify(notificacionService, never()).notificarCasoVencido(caso);
    }

    @Test
    void elDiaDelVencimientoAvisaComoPlazoProximoNoComoVencido() {
        Pqrs caso = pqrs(4L, HOY);
        when(pqrsRepository.findByEstadoNot(EstadoPqrs.RESUELTA)).thenReturn(List.of(caso));
        when(diasHabiles.diasHabilesRestantes(HOY, caso.getFechaLimite())).thenReturn(0);

        servicio.revisarPlazos();

        verify(notificacionService).notificarPlazoProximo(caso, 0);
        verify(notificacionService, never()).notificarCasoVencido(caso);
    }

    @Test
    void unFalloEnUnCasoNoDetieneLaRevisionDeLosDemas() {
        Pqrs malo = pqrs(5L, LocalDate.of(2026, 11, 1));
        Pqrs bueno = pqrs(6L, LocalDate.of(2026, 11, 5));
        when(pqrsRepository.findByEstadoNot(EstadoPqrs.RESUELTA)).thenReturn(List.of(malo, bueno));
        when(diasHabiles.diasHabilesRestantes(HOY, malo.getFechaLimite())).thenReturn(-1);
        when(diasHabiles.diasHabilesRestantes(HOY, bueno.getFechaLimite())).thenReturn(1);
        org.mockito.Mockito.doThrow(new RuntimeException("fallo")).when(notificacionService).notificarCasoVencido(malo);

        servicio.revisarPlazos();

        verify(notificacionService).notificarPlazoProximo(bueno, 1);
    }
}
