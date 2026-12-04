package co.edu.unal.apolo.presentacion;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import co.edu.unal.apolo.dominio.Categoria;
import co.edu.unal.apolo.dominio.PlantillaRespuesta;

/** Datos del formulario para crear o editar una plantilla de respuesta. */
public class PlantillaFormulario {

    @NotBlank(message = "El título es obligatorio")
    @Size(max = 150, message = "El título no puede superar 150 caracteres")
    private String nombre;

    @NotNull(message = "Elige una categoría")
    private Categoria categoria;

    /** Opcional: sin tipo de consulta la plantilla no se sugiere en ningún caso. */
    private Long tipoConsultaId;

    @NotBlank(message = "El asunto es obligatorio")
    @Size(max = 200, message = "El asunto no puede superar 200 caracteres")
    private String asunto;

    @NotBlank(message = "El cuerpo es obligatorio")
    @Size(max = 4000, message = "El cuerpo no puede superar 4000 caracteres")
    private String cuerpo;

    /** Opcional: palabras separadas por coma que ayudan a sugerir la plantilla por coincidencia de texto. */
    @Size(max = 500, message = "Las palabras clave no pueden superar 500 caracteres")
    private String palabrasClave;

    /** Formulario con los valores actuales de una plantilla, para editarla. */
    public static PlantillaFormulario desde(PlantillaRespuesta plantilla) {
        PlantillaFormulario formulario = new PlantillaFormulario();
        formulario.setNombre(plantilla.getNombre());
        formulario.setCategoria(plantilla.getCategoria());
        if (plantilla.getTipoConsulta() != null) {
            formulario.setTipoConsultaId(plantilla.getTipoConsulta().getId());
        }
        formulario.setAsunto(plantilla.getAsunto());
        formulario.setCuerpo(plantilla.getCuerpo());
        formulario.setPalabrasClave(plantilla.getPalabrasClave());
        return formulario;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public Categoria getCategoria() {
        return categoria;
    }

    public void setCategoria(Categoria categoria) {
        this.categoria = categoria;
    }

    public Long getTipoConsultaId() {
        return tipoConsultaId;
    }

    public void setTipoConsultaId(Long tipoConsultaId) {
        this.tipoConsultaId = tipoConsultaId;
    }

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

    public String getPalabrasClave() {
        return palabrasClave;
    }

    public void setPalabrasClave(String palabrasClave) {
        this.palabrasClave = palabrasClave;
    }
}
