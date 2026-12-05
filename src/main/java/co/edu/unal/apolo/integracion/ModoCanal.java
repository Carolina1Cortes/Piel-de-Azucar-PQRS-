package co.edu.unal.apolo.integracion;

/**
 * Modo en el que corre el canal de mensajería (M14, CU-01-HU-04): {@link #SIMULADO} cuando no hay credenciales
 * de Gmail (todo en memoria y log) y {@link #GMAIL} cuando el usuario y la clave de aplicación están
 * configurados (SMTP para enviar e IMAP para recibir). Lo decide {@link GmailConfigurado}; el resto del código
 * solo habla con los puertos {@link CanalMensajeria} y {@link LectorCorreo} y no necesita saber el modo.
 */
public enum ModoCanal {

    SIMULADO("Modo simulado"),
    GMAIL("Gmail conectado");

    private final String etiqueta;

    ModoCanal(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    /** Texto legible para mostrar en las vistas. */
    public String getEtiqueta() {
        return etiqueta;
    }
}
