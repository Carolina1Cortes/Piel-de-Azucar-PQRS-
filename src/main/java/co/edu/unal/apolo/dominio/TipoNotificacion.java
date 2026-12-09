package co.edu.unal.apolo.dominio;

/**
 * Tipos de notificación interna (CU-00-HU-04). Ver "Especificación de notificaciones" en el plan. Se guarda como
 * texto (VARCHAR con CHECK) en la base de datos. Cada tipo trae una etiqueta legible para mostrar en el panel.
 */
public enum TipoNotificacion {

    AUTOMATIZACION_PENDIENTE("Automatización pendiente"),
    CASO_CRITICO("Caso crítico"),
    CASO_ESCALADO("Caso escalado"),
    CASO_DELEGADO("Caso delegado"),
    PLAZO_PROXIMO("Plazo próximo"),
    CASO_VENCIDO("Caso vencido"),
    SOLICITUD_ESCALAMIENTO("Solicitud de escalamiento"),
    SOLICITUD_DELEGACION("Solicitud de delegación"),
    SOLICITUD_RESUELTA("Solicitud resuelta");

    private final String etiqueta;

    TipoNotificacion(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    /** Texto legible para mostrar en las vistas. */
    public String getEtiqueta() {
        return etiqueta;
    }
}
