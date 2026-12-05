package co.edu.unal.apolo.presentacion;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Datos del formulario para que un Operador solicite escalar un caso (M22b). Las reglas viven en el servicio. */
public class SolicitudEscalamientoFormulario {

    @NotBlank(message = "Escribe el motivo de la solicitud")
    @Size(max = 1000, message = "El motivo no puede superar 1000 caracteres")
    private String motivo;

    public String getMotivo() {
        return motivo;
    }

    public void setMotivo(String motivo) {
        this.motivo = motivo;
    }
}
