package co.edu.unal.apolo.servicios;

import java.util.List;

/**
 * Respuesta que el sistema sugiere para un caso (CU-02-HU-02, criterio 2): el texto de la plantilla ya con el nombre
 * de la persona cliente y los nombres de los archivos estándar que viajan precargados con ella.
 *
 * @param plantillaId id de la plantilla de la que sale la sugerencia
 * @param nombre      nombre de la plantilla, para mostrarlo al operador
 * @param asunto      asunto sugerido
 * @param cuerpo      mensaje sugerido
 * @param adjuntos    nombres de los archivos de la plantilla (vacío si no tiene)
 */
public record RespuestaSugerida(Long plantillaId, String nombre, String asunto, String cuerpo, List<String> adjuntos) {
}
