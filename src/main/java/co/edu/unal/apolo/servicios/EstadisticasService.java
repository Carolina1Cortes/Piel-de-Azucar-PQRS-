package co.edu.unal.apolo.servicios;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import co.edu.unal.apolo.dominio.EstadoPqrs;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.Prioridad;
import co.edu.unal.apolo.dominio.TipoAccion;
import co.edu.unal.apolo.dominio.Usuario;
import co.edu.unal.apolo.persistencia.BitacoraRepository;
import co.edu.unal.apolo.persistencia.PqrsRepository;
import co.edu.unal.apolo.persistencia.UsuarioRepository;

/**
 * Estadísticas de desempeño por operador (CU-06-HU-03). Solo el Admin llega aquí; la restricción vive en
 * SeguridadConfig sobre /operadores/**. El reporte calcula, para cada usuario y un periodo de fechas, siete
 * métricas y añade una fila de totales del equipo. No expone datos personales de clientes.
 *
 * <p>Definiciones (todas citan CU-06-HU-03):
 * <ul>
 *   <li><b>Casos tomados</b>: acciones CASO_TOMADO en la bitácora del operador dentro del rango.</li>
 *   <li><b>Respuestas enviadas</b>: acciones RESPUESTA_ENVIADA en la bitácora del operador dentro del rango.</li>
 *   <li><b>Casos resueltos</b>: PQRS en estado RESUELTA con {@code resueltaPor} igual al operador y
 *       {@code fechaResolucion} dentro del rango.</li>
 *   <li><b>Casos en curso</b>: instantánea del estado ACTUAL (no se filtra por rango): PQRS de las que el
 *       operador es responsable y cuyo estado no es RESUELTA.</li>
 *   <li><b>Casos vencidos</b>: instantánea del estado ACTUAL (no se filtra por rango): PQRS de las que el
 *       operador es responsable, no RESUELTA y con fecha límite anterior a hoy (hoy según el Clock).</li>
 *   <li><b>Casos críticos atendidos</b>: subconjunto de los casos resueltos cuya prioridad es CRITICA
 *       (coherente con "casos resueltos").</li>
 *   <li><b>Días promedio resolución</b>: promedio de los días entre llegada y resolución de los casos resueltos
 *       en el rango, calculado en Java con {@link Duration} y redondeado a un decimal (se evita AVG de fechas en
 *       JPQL por no ser portable a H2).</li>
 * </ul>
 *
 * <p>El rango se recibe como dos {@link LocalDate}. Si ambos son nulos se aplican los últimos 30 días
 * (desde = hoy menos 30 días, hasta = hoy) calculados con el Clock. Un rango invertido (desde posterior a hasta)
 * lanza {@link ReglaNegocioException}. Para las consultas por {@link LocalDateTime} (bitácora y fecha de
 * resolución) el rango se convierte al inicio del día de "desde" y al final del día de "hasta", de modo que los
 * dos extremos quedan incluidos.
 *
 * <p>Se listan todos los usuarios (operadores y administradores), ordenados por nombre, incluidos los
 * bloqueados, para no ocultar la actividad previa de alguien que ya no está activo.
 */
@Service
public class EstadisticasService {

    private static final int DIAS_POR_DEFECTO = 30;

    private final PqrsRepository pqrsRepository;
    private final BitacoraRepository bitacoraRepository;
    private final UsuarioRepository usuarioRepository;
    private final Clock reloj;

    public EstadisticasService(PqrsRepository pqrsRepository, BitacoraRepository bitacoraRepository,
                               UsuarioRepository usuarioRepository, Clock reloj) {
        this.pqrsRepository = pqrsRepository;
        this.bitacoraRepository = bitacoraRepository;
        this.usuarioRepository = usuarioRepository;
        this.reloj = reloj;
    }

    /**
     * Calcula las estadísticas del equipo para el periodo indicado. Si {@code desde} y {@code hasta} son nulos
     * aplica los últimos 30 días según el Clock. Valida que {@code desde} no sea posterior a {@code hasta}.
     */
    @Transactional(readOnly = true)
    public EstadisticasEquipo calcular(LocalDate desde, LocalDate hasta) {
        LocalDate hoy = LocalDate.now(reloj);
        LocalDate inicio = desde != null ? desde : hoy.minusDays(DIAS_POR_DEFECTO);
        LocalDate fin = hasta != null ? hasta : hoy;
        if (inicio.isAfter(fin)) {
            throw new ReglaNegocioException("La fecha inicial no puede ser posterior a la fecha final");
        }

        LocalDateTime desdeHora = inicio.atStartOfDay();
        LocalDateTime hastaHora = fin.atTime(LocalTime.MAX);

        List<EstadisticasOperador> filas = new ArrayList<>();
        for (Usuario usuario : usuarioRepository.findAll(Sort.by("nombre"))) {
            filas.add(calcularOperador(usuario, desdeHora, hastaHora, hoy));
        }

        return new EstadisticasEquipo(filas, totalizar(filas), inicio, fin);
    }

    private EstadisticasOperador calcularOperador(Usuario usuario, LocalDateTime desdeHora, LocalDateTime hastaHora,
                                                  LocalDate hoy) {
        Long id = usuario.getId();

        long casosTomados = bitacoraRepository
                .countByUsuarioIdAndAccionAndFechaBetween(id, TipoAccion.CASO_TOMADO, desdeHora, hastaHora);
        long respuestasEnviadas = bitacoraRepository
                .countByUsuarioIdAndAccionAndFechaBetween(id, TipoAccion.RESPUESTA_ENVIADA, desdeHora, hastaHora);

        List<Pqrs> resueltas = pqrsRepository.findByResueltaPorIdAndEstadoAndFechaResolucionBetween(
                id, EstadoPqrs.RESUELTA, desdeHora, hastaHora);
        long casosResueltos = resueltas.size();
        long casosCriticosAtendidos = resueltas.stream()
                .filter(pqrs -> pqrs.getPrioridad() == Prioridad.CRITICA)
                .count();
        double diasPromedio = promedioDiasResolucion(resueltas);

        long casosEnCurso = pqrsRepository.countByResponsableIdAndEstadoNot(id, EstadoPqrs.RESUELTA);
        long casosVencidos = pqrsRepository
                .countByResponsableIdAndEstadoNotAndFechaLimiteBefore(id, EstadoPqrs.RESUELTA, hoy);

        return new EstadisticasOperador(usuario.getNombre(), casosTomados, respuestasEnviadas, casosResueltos,
                casosEnCurso, casosVencidos, casosCriticosAtendidos, diasPromedio);
    }

    /** Promedio en días (redondeado a un decimal) entre llegada y resolución; 0.0 si no hay casos resueltos. */
    private double promedioDiasResolucion(List<Pqrs> resueltas) {
        if (resueltas.isEmpty()) {
            return 0.0;
        }
        double sumaDias = 0.0;
        for (Pqrs pqrs : resueltas) {
            sumaDias += diasEntre(pqrs.getFechaLlegada(), pqrs.getFechaResolucion());
        }
        return redondear(sumaDias / resueltas.size());
    }

    private double diasEntre(LocalDateTime llegada, LocalDateTime resolucion) {
        return Duration.between(llegada, resolucion).toMinutes() / (60.0 * 24.0);
    }

    private double redondear(double valor) {
        return Math.round(valor * 10.0) / 10.0;
    }

    /**
     * Fila de totales del equipo: los conteos son la suma de los de todos los operadores y los días promedio son
     * el promedio global PONDERADO por el número de casos resueltos (no el promedio de los promedios).
     */
    private EstadisticasOperador totalizar(List<EstadisticasOperador> filas) {
        long casosTomados = 0;
        long respuestasEnviadas = 0;
        long casosResueltos = 0;
        long casosEnCurso = 0;
        long casosVencidos = 0;
        long casosCriticosAtendidos = 0;
        double sumaPonderadaDias = 0.0;
        for (EstadisticasOperador fila : filas) {
            casosTomados += fila.casosTomados();
            respuestasEnviadas += fila.respuestasEnviadas();
            casosResueltos += fila.casosResueltos();
            casosEnCurso += fila.casosEnCurso();
            casosVencidos += fila.casosVencidos();
            casosCriticosAtendidos += fila.casosCriticosAtendidos();
            sumaPonderadaDias += fila.diasPromedioResolucion() * fila.casosResueltos();
        }
        double diasPromedio = casosResueltos == 0 ? 0.0 : redondear(sumaPonderadaDias / casosResueltos);
        return new EstadisticasOperador("Totales del equipo", casosTomados, respuestasEnviadas, casosResueltos,
                casosEnCurso, casosVencidos, casosCriticosAtendidos, diasPromedio);
    }
}
