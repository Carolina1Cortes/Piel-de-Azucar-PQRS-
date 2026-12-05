package co.edu.unal.apolo.persistencia;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import co.edu.unal.apolo.dominio.EstadoPqrs;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.TipoAccion;

/**
 * Pruebas de las consultas de agregación de las estadísticas por operador (CU-06-HU-03) contra el esquema real
 * (schema.sql + data.sql en H2 en memoria). operador1 tiene id 2 en los datos de prueba.
 */
@DataJpaTest
class EstadisticasRepositoriosTest {

    private static final long OPERADOR1 = 2L;

    @Autowired private PqrsRepository pqrsRepository;
    @Autowired private BitacoraRepository bitacoraRepository;

    @Test
    void cuentaLosCasosTomadosDelOperadorDentroDelRango() {
        // Los tres CASO_TOMADO de operador1 son 2026-09-29 (pqrs 7), 2026-10-09 (pqrs 5) y 2026-10-13 (pqrs 4).
        long enOctubre = bitacoraRepository.countByUsuarioIdAndAccionAndFechaBetween(
                OPERADOR1, TipoAccion.CASO_TOMADO,
                LocalDate.of(2026, 10, 1).atStartOfDay(), LocalDate.of(2026, 10, 31).atTime(LocalTime.MAX));
        assertThat(enOctubre).isEqualTo(2);

        long desdeSeptiembre = bitacoraRepository.countByUsuarioIdAndAccionAndFechaBetween(
                OPERADOR1, TipoAccion.CASO_TOMADO,
                LocalDate.of(2026, 9, 1).atStartOfDay(), LocalDate.of(2026, 10, 31).atTime(LocalTime.MAX));
        assertThat(desdeSeptiembre).isEqualTo(3);
    }

    @Test
    void cuentaLasRespuestasEnviadasDelOperadorDentroDelRango() {
        long enOctubre = bitacoraRepository.countByUsuarioIdAndAccionAndFechaBetween(
                OPERADOR1, TipoAccion.RESPUESTA_ENVIADA,
                LocalDate.of(2026, 10, 1).atStartOfDay(), LocalDate.of(2026, 10, 31).atTime(LocalTime.MAX));
        assertThat(enOctubre).isEqualTo(1);

        long antesDelRegistro = bitacoraRepository.countByUsuarioIdAndAccionAndFechaBetween(
                OPERADOR1, TipoAccion.RESPUESTA_ENVIADA,
                LocalDate.of(2026, 1, 1).atStartOfDay(), LocalDate.of(2026, 10, 1).atTime(LocalTime.MAX));
        assertThat(antesDelRegistro).isZero();
    }

    @Test
    void recuperaLasPqrsResueltasPorElOperadorDentroDelRango() {
        List<Pqrs> enOctubre = pqrsRepository.findByResueltaPorIdAndEstadoAndFechaResolucionBetween(
                OPERADOR1, EstadoPqrs.RESUELTA,
                LocalDate.of(2026, 10, 1).atStartOfDay(), LocalDate.of(2026, 10, 31).atTime(LocalTime.MAX));
        // gmail-msg-006 (2026-10-08) más el histórico de M16 029 (2026-10-02) y 030 (2026-10-05).
        assertThat(enOctubre).extracting(Pqrs::getIdExterno)
                .containsExactlyInAnyOrder("gmail-msg-006", "gmail-msg-029", "gmail-msg-030");

        List<Pqrs> fueraDeRango = pqrsRepository.findByResueltaPorIdAndEstadoAndFechaResolucionBetween(
                OPERADOR1, EstadoPqrs.RESUELTA,
                LocalDate.of(2026, 11, 1).atStartOfDay(), LocalDate.of(2026, 11, 30).atTime(LocalTime.MAX));
        assertThat(fueraDeRango).isEmpty();
    }

    @Test
    void cuentaLosCasosEnCursoDelOperadorComoInstantaneaActual() {
        // operador1 es responsable de 4,5,7,8 (iniciales) y 11,14,19,20 (M16) sin resolver = 8;
        // sus casos resueltos 27,29,30 no cuentan como "en curso".
        long enCurso = pqrsRepository.countByResponsableIdAndEstadoNot(OPERADOR1, EstadoPqrs.RESUELTA);
        assertThat(enCurso).isEqualTo(8);
    }

    @Test
    void cuentaLosCasosVencidosDelOperadorSegunLaFechaDeHoy() {
        // La pqrs 7 vence el 2026-10-20; las demás responsables de operador1 vencen en noviembre.
        long alDia26 = pqrsRepository.countByResponsableIdAndEstadoNotAndFechaLimiteBefore(
                OPERADOR1, EstadoPqrs.RESUELTA, LocalDate.of(2026, 10, 26));
        assertThat(alDia26).isEqualTo(1);

        long antesDeTodoVencimiento = pqrsRepository.countByResponsableIdAndEstadoNotAndFechaLimiteBefore(
                OPERADOR1, EstadoPqrs.RESUELTA, LocalDate.of(2026, 10, 1));
        assertThat(antesDeTodoVencimiento).isZero();
    }
}
