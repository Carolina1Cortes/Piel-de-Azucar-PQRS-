package co.edu.unal.apolo.servicios;

/**
 * La respuesta automática propuesta de un caso (CU-02-HU-04, M22), lista para mostrar en la tarjeta
 * "Automatización pendiente" y para precargar el compositor al "Editar antes de enviar". El asunto y el cuerpo
 * ya traen las variables ({@code {nombre}}, {@code {radicado}}, {@code {fecha_limite}}) reemplazadas.
 *
 * @param plantillaId id de la plantilla propuesta (para que el envío use sus adjuntos si se edita y se envía)
 * @param nombre      nombre de la plantilla propuesta
 * @param asunto      asunto propuesto, con las variables reemplazadas
 * @param cuerpo      cuerpo propuesto, con las variables reemplazadas
 */
public record PropuestaAutomatizacion(Long plantillaId, String nombre, String asunto, String cuerpo) {
}
