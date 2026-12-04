package co.edu.unal.apolo.servicios;

/**
 * Métricas de desempeño de un operador en un periodo (CU-06-HU-03). Solo expone el nombre del operador y sus
 * números; nunca datos personales de clientes. La misma forma sirve para la fila de totales del equipo, donde
 * {@code nombre} es una etiqueta de totales.
 *
 * <ul>
 *   <li>{@code casosTomados}: acciones CASO_TOMADO en la bitácora dentro del rango.</li>
 *   <li>{@code respuestasEnviadas}: acciones RESPUESTA_ENVIADA en la bitácora dentro del rango.</li>
 *   <li>{@code casosResueltos}: PQRS en estado RESUELTA resueltas por el operador con fecha de resolución
 *       dentro del rango.</li>
 *   <li>{@code casosEnCurso}: instantánea actual de PQRS de las que el operador es responsable y cuyo estado no
 *       es RESUELTA (no se filtra por rango).</li>
 *   <li>{@code casosVencidos}: instantánea actual de PQRS de las que el operador es responsable, no RESUELTA y
 *       con fecha límite anterior a hoy (no se filtra por rango).</li>
 *   <li>{@code casosCriticosAtendidos}: subconjunto de los casos resueltos cuya prioridad es CRITICA.</li>
 *   <li>{@code diasPromedioResolucion}: promedio de días entre llegada y resolución de los casos resueltos en el
 *       rango, redondeado a un decimal; 0.0 si el operador no resolvió ningún caso.</li>
 * </ul>
 */
public record EstadisticasOperador(
        String nombre,
        long casosTomados,
        long respuestasEnviadas,
        long casosResueltos,
        long casosEnCurso,
        long casosVencidos,
        long casosCriticosAtendidos,
        double diasPromedioResolucion) {
}
