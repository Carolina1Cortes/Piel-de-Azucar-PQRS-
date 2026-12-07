package co.edu.unal.apolo.servicios;

/**
 * Un archivo adjunto de un mensaje, listo para mostrarlo y enlazarlo en la conversación.
 *
 * @param id     id del adjunto (para abrirlo)
 * @param nombre nombre original con el que llegó
 */
public record AdjuntoResumen(Long id, String nombre) {
}
