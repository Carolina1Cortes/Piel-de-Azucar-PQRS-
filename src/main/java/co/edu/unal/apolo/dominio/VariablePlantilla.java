package co.edu.unal.apolo.dominio;

/**
 * Variables dinámicas que puede usar una plantilla de respuesta. Se escriben entre llaves en el asunto o el cuerpo
 * (por ejemplo {@code {nombre}}) y se reemplazan con los datos del caso al responder.
 */
public enum VariablePlantilla {

    NOMBRE("nombre", "Nombre de la persona cliente"),
    RADICADO("radicado", "Radicado del caso"),
    FECHA_LIMITE("fecha_limite", "Fecha límite de atención");

    private final String clave;
    private final String etiqueta;

    VariablePlantilla(String clave, String etiqueta) {
        this.clave = clave;
        this.etiqueta = etiqueta;
    }

    /** Nombre de la variable sin llaves, tal como se escribe dentro de la plantilla. */
    public String getClave() {
        return clave;
    }

    /** Texto con llaves para mostrar en las vistas, por ejemplo {@code {nombre}}. */
    public String getMarcador() {
        return "{" + clave + "}";
    }

    /** Texto legible para mostrar en las vistas. */
    public String getEtiqueta() {
        return etiqueta;
    }
}
