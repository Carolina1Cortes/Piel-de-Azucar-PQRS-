package co.edu.unal.apolo.presentacion;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Datos del formulario para que un Operador solicite delegar un caso (M22b): motivo obligatorio y operador
 * sugerido opcional. Las reglas viven en el servicio.
 */
public class SolicitudDelegacionFormulario {

    @NotBlank(message = "Escribe el motivo de la solicitud")
    @Size(max = 1000, message = "El motivo no puede superar 1000 caracteres")
    private String motivo;

    private Long operadorSugeridoId;

    public String getMotivo() {
        return motivo;
    }

    public void setMotivo(String motivo) {
        this.motivo = motivo;
    }

    public Long getOperadorSugeridoId() {
        return operadorSugeridoId;
    }

    public void setOperadorSugeridoId(Long operadorSugeridoId) {
        this.operadorSugeridoId = operadorSugeridoId;
    }
}
