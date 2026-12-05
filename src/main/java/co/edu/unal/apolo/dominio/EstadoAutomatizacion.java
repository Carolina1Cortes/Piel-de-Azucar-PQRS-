package co.edu.unal.apolo.dominio;

/**
 * Estado de la propuesta de automatización de un caso (CU-02-HU-04, automatización supervisada). Nada se envía
 * solo: cuando llega un caso de tipo {@link TipoAutomatizacion#AUTOMATICA}, no crítico y con una plantilla activa
 * de ese tipo, el caso queda {@link #PENDIENTE} y se notifica. Confirmar lo deja {@link #CONFIRMADA} (se envió la
 * respuesta propuesta) y descartar lo deja {@link #DESCARTADA} (pasa a atención manual). Se guarda como texto
 * (VARCHAR con CHECK) en la base de datos; un caso sin propuesta tiene este campo en null.
 */
public enum EstadoAutomatizacion {

    PENDIENTE("Automatización pendiente"),
    CONFIRMADA("Automatización confirmada"),
    DESCARTADA("Automatización descartada");

    private final String etiqueta;

    EstadoAutomatizacion(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    /** Texto legible para mostrar en las vistas. */
    public String getEtiqueta() {
        return etiqueta;
    }
}
