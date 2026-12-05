package co.edu.unal.apolo.persistencia;

import co.edu.unal.apolo.dominio.Rol;
import co.edu.unal.apolo.dominio.Usuario;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Acceso a datos de Usuario. Spring Data genera la implementación. */
public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByCorreo(String correo);

    List<Usuario> findByRol(Rol rol);

    /** Cantidad de usuarios activos (no bloqueados) con el rol dado; sostiene la regla del último Admin activo. */
    long countByRolAndBloqueadoFalse(Rol rol);

    /** Usuarios activos (no bloqueados) con el rol dado; destinatarios de las notificaciones (CU-00-HU-04). */
    List<Usuario> findByRolAndBloqueadoFalse(Rol rol);

    /** Usuarios activos (no bloqueados) con cualquiera de los roles dados; destinatarios de las notificaciones. */
    List<Usuario> findByRolInAndBloqueadoFalse(java.util.Collection<Rol> roles);
}
