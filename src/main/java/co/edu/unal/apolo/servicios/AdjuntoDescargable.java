package co.edu.unal.apolo.servicios;

/**
 * Un archivo de una plantilla listo para descargar.
 *
 * @param nombre    nombre original con el que se subió
 * @param tipoMime  tipo de contenido para el navegador (por ejemplo, application/pdf)
 * @param contenido bytes del archivo
 */
public record AdjuntoDescargable(String nombre, String tipoMime, byte[] contenido) {
}
