package co.edu.unal.apolo.dominio;

/** Valores permitidos para Prioridad. Se guarda como texto (VARCHAR con CHECK) en la base de datos. */
public enum Prioridad {

    BAJA("Baja"),
    MEDIA("Media"),
    ALTA("Alta"),
    CRITICA("Crítica");

    private final String etiqueta;

    Prioridad(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    /** Un nivel más alta (Baja → Media → Alta → Crítica). Crítica es el tope y se devuelve a sí misma. */
    public Prioridad siguiente() {
        Prioridad[] valores = values();
        return valores[Math.min(ordinal() + 1, valores.length - 1)];
    }

    /** Texto legible para mostrar en las vistas. */
    public String getEtiqueta() {
        return etiqueta;
    }
}
