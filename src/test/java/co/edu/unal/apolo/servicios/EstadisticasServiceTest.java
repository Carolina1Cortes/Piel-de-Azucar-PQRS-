package co.edu.unal.apolo.servicios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;

import co.edu.unal.apolo.dominio.EstadoPqrs;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.Prioridad;
import co.edu.unal.apolo.dominio.Rol;
import co.edu.unal.apolo.dominio.TipoAccion;
import co.edu.unal.apolo.dominio.Usuario;
import co.edu.unal.apolo.persistencia.BitacoraRepository;
import co.edu.unal.apolo.persistencia.PqrsRepository;
import co.edu.unal.apolo.persistencia.UsuarioRepository;

@ExtendWith(MockitoExtension.class)
class EstadisticasServiceTest {

    @Mock private PqrsRepository pqrsRepository;
    @Mock private BitacoraRepository bitacoraRepository;
    @Mock private UsuarioRepository usuarioRepository;

    private final ZoneId zona = ZoneId.of("America/Bogota");
    private final Clock reloj = Clock.fixed(Instant.parse("2026-10-20T15:00:00Z"), zona);

    private EstadisticasService servicio;

    private final Usuario ana = usuario(2L, "Ana");
    private final Usuario beto = usuario(3L, "Beto");

    @BeforeEach
    void preparar() {
        servicio = new EstadisticasService(pqrsRepository, bitacoraRepository, usuarioRepository, reloj);
    }

    @Test
    void calculaCadaMetricaPorOperadorYLaFilaDeTotales() {
        LocalDate desde = LocalDate.of(2026, 10, 1);
        LocalDate hasta = LocalDate.of(2026, 10, 31);
        LocalDateTime desdeHora = desde.atStartOfDay();
        LocalDateTime hastaHora = hasta.atTime(LocalTime.MAX);
        LocalDate hoy = LocalDate.of(2026, 10, 20);

        when(usuarioRepository.findAll(Sort.by("nombre"))).thenReturn(List.of(ana, beto));

        // Ana: 3 tomados, 2 respuestas, 2 resueltos (uno crítico), tiempos 2 y 4 días -> promedio 3.0
        when(bitacoraRepository.countByUsuarioIdAndAccionAndFechaBetween(2L, TipoAccion.CASO_TOMADO, desdeHora, hastaHora))
                .thenReturn(3L);
        when(bitacoraRepository.countByUsuarioIdAndAccionAndFechaBetween(2L, TipoAccion.RESPUESTA_ENVIADA, desdeHora, hastaHora))
                .thenReturn(2L);
        when(pqrsRepository.findByResueltaPorIdAndEstadoAndFechaResolucionBetween(2L, EstadoPqrs.RESUELTA, desdeHora, hastaHora))
                .thenReturn(List.of(
                        resuelta(Prioridad.CRITICA, LocalDateTime.of(2026, 10, 5, 8, 0), LocalDateTime.of(2026, 10, 7, 8, 0)),
                        resuelta(Prioridad.MEDIA, LocalDateTime.of(2026, 10, 10, 8, 0), LocalDateTime.of(2026, 10, 14, 8, 0))));
        when(pqrsRepository.countByResponsableIdAndEstadoNot(2L, EstadoPqrs.RESUELTA)).thenReturn(4L);
        when(pqrsRepository.countByResponsableIdAndEstadoNotAndFechaLimiteBefore(2L, EstadoPqrs.RESUELTA, hoy))
                .thenReturn(1L);

        // Beto: 1 tomado, 0 respuestas, 1 resuelto (no crítico), 1 día -> promedio 1.0
        when(bitacoraRepository.countByUsuarioIdAndAccionAndFechaBetween(3L, TipoAccion.CASO_TOMADO, desdeHora, hastaHora))
                .thenReturn(1L);
        when(bitacoraRepository.countByUsuarioIdAndAccionAndFechaBetween(3L, TipoAccion.RESPUESTA_ENVIADA, desdeHora, hastaHora))
                .thenReturn(0L);
        when(pqrsRepository.findByResueltaPorIdAndEstadoAndFechaResolucionBetween(3L, EstadoPqrs.RESUELTA, desdeHora, hastaHora))
                .thenReturn(List.of(
                        resuelta(Prioridad.BAJA, LocalDateTime.of(2026, 10, 2, 8, 0), LocalDateTime.of(2026, 10, 3, 8, 0))));
        when(pqrsRepository.countByResponsableIdAndEstadoNot(3L, EstadoPqrs.RESUELTA)).thenReturn(2L);
        when(pqrsRepository.countByResponsableIdAndEstadoNotAndFechaLimiteBefore(3L, EstadoPqrs.RESUELTA, hoy))
                .thenReturn(0L);

        EstadisticasEquipo equipo = servicio.calcular(desde, hasta);

        assertThat(equipo.desde()).isEqualTo(desde);
        assertThat(equipo.hasta()).isEqualTo(hasta);
        assertThat(equipo.filas()).hasSize(2);

        EstadisticasOperador filaAna = equipo.filas().get(0);
        assertThat(filaAna.nombre()).isEqualTo("Ana");
        assertThat(filaAna.casosTomados()).isEqualTo(3);
        assertThat(filaAna.respuestasEnviadas()).isEqualTo(2);
        assertThat(filaAna.casosResueltos()).isEqualTo(2);
        assertThat(filaAna.casosEnCurso()).isEqualTo(4);
        assertThat(filaAna.casosVencidos()).isEqualTo(1);
        assertThat(filaAna.casosCriticosAtendidos()).isEqualTo(1);
        assertThat(filaAna.diasPromedioResolucion()).isEqualTo(3.0);

        EstadisticasOperador filaBeto = equipo.filas().get(1);
        assertThat(filaBeto.nombre()).isEqualTo("Beto");
        assertThat(filaBeto.casosResueltos()).isEqualTo(1);
        assertThat(filaBeto.casosCriticosAtendidos()).isZero();
        assertThat(filaBeto.diasPromedioResolucion()).isEqualTo(1.0);

        EstadisticasOperador totales = equipo.totales();
        assertThat(totales.nombre()).isEqualTo("Totales del equipo");
        assertThat(totales.casosTomados()).isEqualTo(4);
        assertThat(totales.respuestasEnviadas()).isEqualTo(2);
        assertThat(totales.casosResueltos()).isEqualTo(3);
        assertThat(totales.casosEnCurso()).isEqualTo(6);
        assertThat(totales.casosVencidos()).isEqualTo(1);
        assertThat(totales.casosCriticosAtendidos()).isEqualTo(1);
        // promedio ponderado: (3.0*2 + 1.0*1) / 3 = 2.33..., redondeado a 2.3
        assertThat(totales.diasPromedioResolucion()).isEqualTo(2.3);
    }

    @Test
    void sinFechasUsaLosUltimos30DiasCalculadosConElClock() {
        LocalDate hoy = LocalDate.of(2026, 10, 20);
        LocalDate esperadoDesde = hoy.minusDays(30);
        LocalDateTime desdeHora = esperadoDesde.atStartOfDay();
        LocalDateTime hastaHora = hoy.atTime(LocalTime.MAX);

        when(usuarioRepository.findAll(Sort.by("nombre"))).thenReturn(List.of(ana));
        when(bitacoraRepository.countByUsuarioIdAndAccionAndFechaBetween(eq(2L), eq(TipoAccion.CASO_TOMADO), eq(desdeHora), eq(hastaHora)))
                .thenReturn(5L);
        lenient().when(bitacoraRepository.countByUsuarioIdAndAccionAndFechaBetween(eq(2L), eq(TipoAccion.RESPUESTA_ENVIADA), eq(desdeHora), eq(hastaHora)))
                .thenReturn(0L);
        when(pqrsRepository.findByResueltaPorIdAndEstadoAndFechaResolucionBetween(2L, EstadoPqrs.RESUELTA, desdeHora, hastaHora))
                .thenReturn(List.of());

        EstadisticasEquipo equipo = servicio.calcular(null, null);

        assertThat(equipo.desde()).isEqualTo(esperadoDesde);
        assertThat(equipo.hasta()).isEqualTo(hoy);
        assertThat(equipo.filas().get(0).casosTomados()).isEqualTo(5);
        assertThat(equipo.filas().get(0).diasPromedioResolucion()).isEqualTo(0.0);
    }

    @Test
    void unRangoInvertidoLanzaReglaNegocio() {
        assertThatThrownBy(() -> servicio.calcular(LocalDate.of(2026, 10, 31), LocalDate.of(2026, 10, 1)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("La fecha inicial no puede ser posterior a la fecha final");
    }

    @Test
    void elPromedioDeDiasSeRedondeaAUnDecimal() {
        LocalDate desde = LocalDate.of(2026, 10, 1);
        LocalDate hasta = LocalDate.of(2026, 10, 31);
        LocalDateTime desdeHora = desde.atStartOfDay();
        LocalDateTime hastaHora = hasta.atTime(LocalTime.MAX);

        when(usuarioRepository.findAll(Sort.by("nombre"))).thenReturn(List.of(ana));
        lenient().when(bitacoraRepository.countByUsuarioIdAndAccionAndFechaBetween(eq(2L), eq(TipoAccion.CASO_TOMADO), eq(desdeHora), eq(hastaHora)))
                .thenReturn(0L);
        lenient().when(bitacoraRepository.countByUsuarioIdAndAccionAndFechaBetween(eq(2L), eq(TipoAccion.RESPUESTA_ENVIADA), eq(desdeHora), eq(hastaHora)))
                .thenReturn(0L);
        // tiempos de 1 y 2 días -> promedio exacto 1.5
        when(pqrsRepository.findByResueltaPorIdAndEstadoAndFechaResolucionBetween(2L, EstadoPqrs.RESUELTA, desdeHora, hastaHora))
                .thenReturn(List.of(
                        resuelta(Prioridad.BAJA, LocalDateTime.of(2026, 10, 2, 8, 0), LocalDateTime.of(2026, 10, 3, 8, 0)),
                        resuelta(Prioridad.BAJA, LocalDateTime.of(2026, 10, 5, 8, 0), LocalDateTime.of(2026, 10, 7, 8, 0))));

        EstadisticasEquipo equipo = servicio.calcular(desde, hasta);

        assertThat(equipo.filas().get(0).diasPromedioResolucion()).isEqualTo(1.5);
    }

    private Usuario usuario(Long id, String nombre) {
        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setNombre(nombre);
        usuario.setCorreo(nombre.toLowerCase() + "@pieldeazucar.co");
        usuario.setRol(Rol.OPERADOR);
        usuario.setBloqueado(false);
        return usuario;
    }

    private Pqrs resuelta(Prioridad prioridad, LocalDateTime llegada, LocalDateTime resolucion) {
        Pqrs pqrs = new Pqrs();
        pqrs.setEstado(EstadoPqrs.RESUELTA);
        pqrs.setPrioridad(prioridad);
        pqrs.setFechaLlegada(llegada);
        pqrs.setFechaResolucion(resolucion);
        return pqrs;
    }
}
