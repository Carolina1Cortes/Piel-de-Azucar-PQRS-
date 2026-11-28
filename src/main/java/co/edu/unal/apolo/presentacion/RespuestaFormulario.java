package co.edu.unal.apolo.presentacion;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Datos del formulario para responder a la persona cliente. Solo se valida el formato; las reglas viven en el servicio. */
public class RespuestaFormulario {

    @Size(max = 250, message = "El asunto no puede superar 250 caracteres")
    private String asunto;

    @NotBlank(message = "Escribe el mensaje antes de enviarlo")
    @Size(max = 4000, message = "El mensaje no puede superar 4000 caracteres")
    private String cuerpo;

    public String getAsunto() {
        return asunto;
    }

    public void setAsunto(String asunto) {
        this.asunto = asunto;
    }

    public String getCuerpo() {
        return cuerpo;
    }

    public void setCuerpo(String cuerpo) {
        this.cuerpo = cuerpo;
    }

        /** Plantilla de la respuesta sugerida que el operador decidió usar (nulo si escribe el mensaje desde cero). */
    private Long plantillaId;

    /** El operador conserva los archivos de la plantilla como adjuntos de este mensaje. */
    private boolean incluirArchivosPlantilla;

    public Long getPlantillaId() {
        return plantillaId;
    }

    public void setPlantillaId(Long plantillaId) {
        this.plantillaId = plantillaId;
    }

    public boolean isIncluirArchivosPlantilla() {
        return incluirArchivosPlantilla;
    }

    public void setIncluirArchivosPlantilla(boolean incluirArchivosPlantilla) {
        this.incluirArchivosPlantilla = incluirArchivosPlantilla;
    }
}
