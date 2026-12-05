package co.edu.unal.apolo.dominio;

/**
 * Tipo de solicitud que un Operador hace a un Admin sobre un caso (CU-04-HU-03 y HU-04). El Admin es quien
 * ejecuta la acción real al aceptar. Se guarda como texto (VARCHAR con CHECK) en la base de datos.
 */
public enum TipoSolicitud {

    ESCALAR("Escalamiento"),
    DELEGAR("Delegación");

    private final String etiqueta;

    TipoSolicitud(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    /** Texto legible para mostrar en las vistas. */
    public String getEtiqueta() {
        return etiqueta;
    }
}
