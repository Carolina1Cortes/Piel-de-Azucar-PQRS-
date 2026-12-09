package co.edu.unal.apolo.presentacion;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import co.edu.unal.apolo.dominio.Rol;
import co.edu.unal.apolo.dominio.Usuario;

/** Datos del formulario para editar un usuario: solo nombre y rol; el correo y la contraseña no se cambian aquí. */
public class OperadorEdicionFormulario {

    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 150, message = "El nombre no puede superar 150 caracteres")
    private String nombre;

    @NotNull(message = "Elige un rol")
    private Rol rol;

    /** Formulario con los valores actuales del usuario, para editarlo. */
    public static OperadorEdicionFormulario desde(Usuario usuario) {
        OperadorEdicionFormulario formulario = new OperadorEdicionFormulario();
        formulario.setNombre(usuario.getNombre());
        formulario.setRol(usuario.getRol());
        return formulario;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public Rol getRol() {
        return rol;
    }

    public void setRol(Rol rol) {
        this.rol = rol;
    }
}
