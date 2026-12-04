package co.edu.unal.apolo.servicios;

import java.time.LocalDate;
import java.util.List;

/**
 * Resultado de las estadísticas por operador para un periodo (CU-06-HU-03): la fila de cada operador, la fila de
 * totales del equipo y el rango de fechas efectivamente aplicado (útil cuando se usó el rango por defecto de los
 * últimos 30 días). No expone datos personales de clientes.
 *
 * <p>En {@code totales} los conteos son la suma de los de todos los operadores y
 * {@link EstadisticasOperador#diasPromedioResolucion()} es el promedio global del equipo PONDERADO por el número
 * de casos resueltos (no el promedio de los promedios), para que refleje el verdadero tiempo medio de resolución.
 */
public record EstadisticasEquipo(
        List<EstadisticasOperador> filas,
        EstadisticasOperador totales,
        LocalDate desde,
        LocalDate hasta) {
}
