package co.edu.unal.apolo.integracion;

/**
 * Un archivo adjunto que llegó junto con un correo entrante (CU-01-HU-05), ya extraído del protocolo IMAP.
 * Es inmutable y no depende de Jakarta Mail, de modo que la capa de servicios puede guardar los adjuntos sin
 * importar tipos de {@code jakarta.mail}. Viaja dentro de {@link CorreoEntrante} para recorrer el mismo camino
 * en los dos modos (Gmail y simulado); el lector solo entrega los que ya pasaron el filtro de tipo y tamaño.
 *
 * @param nombre    nombre original del archivo tal como venía en el correo
 * @param contenido bytes del archivo
 */
public record AdjuntoEntrante(String nombre, byte[] contenido) {

    /** Tamaño en bytes del archivo; 0 si no trae contenido. */
    public long tamano() {
        return contenido == null ? 0 : contenido.length;
    }
}
