package co.edu.unal.apolo.dominio;

/**
 * Estado de una solicitud de escalamiento o delegación (CU-04-HU-03 y HU-04). Nace PENDIENTE y un Admin la deja
 * ACEPTADA o RECHAZADA. Se guarda como texto (VARCHAR con CHECK) en la base de datos.
 */
public enum EstadoSolicitud {

    PENDIENTE("Pendiente"),
    ACEPTADA("Aceptada"),
    RECHAZADA("Rechazada");

    private final String etiqueta;

    EstadoSolicitud(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    /** Texto legible para mostrar en las vistas. */
    public String getEtiqueta() {
        return etiqueta;
    }
}
