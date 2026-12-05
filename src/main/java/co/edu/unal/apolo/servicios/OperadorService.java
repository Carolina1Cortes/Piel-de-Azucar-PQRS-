package co.edu.unal.apolo.servicios;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import co.edu.unal.apolo.dominio.RegistroBitacora;
import co.edu.unal.apolo.dominio.Rol;
import co.edu.unal.apolo.dominio.TipoAccion;
import co.edu.unal.apolo.dominio.Usuario;
import co.edu.unal.apolo.persistencia.BitacoraRepository;
import co.edu.unal.apolo.persistencia.UsuarioRepository;

/**
 * Administración de operadores y administradores (CU-06-HU-01 y CU-06-HU-02). Solo el Admin llega aquí; la
 * restricción está en SeguridadConfig. Los usuarios no se borran: se bloquean y se desbloquean. Al bloquear se
 * deja el registro en la bitácora. No se puede bloquear el propio usuario ni al último Admin activo.
 */
@Service
public class OperadorService {

    private final UsuarioRepository usuarioRepository;
    private final BitacoraRepository bitacoraRepository;
    private final PasswordEncoder codificadorDeClaves;
    private final Clock reloj;

    public OperadorService(UsuarioRepository usuarioRepository, BitacoraRepository bitacoraRepository,
                           PasswordEncoder codificadorDeClaves, Clock reloj) {
        this.usuarioRepository = usuarioRepository;
        this.bitacoraRepository = bitacoraRepository;
        this.codificadorDeClaves = codificadorDeClaves;
        this.reloj = reloj;
    }

    /** Todos los usuarios, ordenados por nombre, para el listado del módulo. */
    @Transactional(readOnly = true)
    public List<Usuario> listar() {
        return usuarioRepository.findAll(Sort.by("nombre"));
    }

    @Transactional(readOnly = true)
    public Usuario obtener(Long id) {
        return buscar(id);
    }

    /**
     * Crea un usuario con el rol elegido y la contraseña inicial que define el Admin, guardada solo como hash
     * BCrypt. El correo debe ser único; se normaliza en minúsculas antes de validarlo y guardarlo.
     */
    @Transactional
    public Usuario crear(String nombre, String correo, Rol rol, String contrasena) {
        exigirTexto(nombre, "El nombre del usuario es obligatorio");
        exigirTexto(correo, "El correo del usuario es obligatorio");
        exigirTexto(contrasena, "La contraseña inicial es obligatoria");
        if (rol == null) {
            throw new ReglaNegocioException("Debe elegir un rol para el usuario");
        }
        String correoNormalizado = correo.strip().toLowerCase();
        if (usuarioRepository.findByCorreo(correoNormalizado).isPresent()) {
            throw new ReglaNegocioException("Ya existe un usuario con ese correo");
        }
        Usuario usuario = new Usuario();
        usuario.setNombre(nombre.strip());
        usuario.setCorreo(correoNormalizado);
        usuario.setRol(rol);
        usuario.setBloqueado(false);
        usuario.setContrasenaHash(codificadorDeClaves.encode(contrasena));
        return usuarioRepository.save(usuario);
    }

    /**
     * Edita solo el nombre y el rol; el correo y la contraseña no se cambian desde aquí. Un Admin no puede
     * cambiarse su propio rol (CU-06-HU-04) y ninguna vía puede dejar al sistema sin al menos un Admin activo:
     * bajar a Operador al último Admin activo se rechaza.
     */
    @Transactional
    public Usuario actualizar(Long id, String nombre, Rol rol, String correoEjecutor) {
        exigirTexto(nombre, "El nombre del usuario es obligatorio");
        if (rol == null) {
            throw new ReglaNegocioException("Debe elegir un rol para el usuario");
        }
        Usuario usuario = buscar(id);
        Usuario ejecutor = buscarPorCorreo(correoEjecutor);
        boolean esSiMismo = usuario.getId().equals(ejecutor.getId());
        if (esSiMismo && usuario.getRol() != rol) {
            throw new ReglaNegocioException("No puedes cambiar tu propio rol");
        }
        if (usuario.getRol() == Rol.ADMIN && rol != Rol.ADMIN && !usuario.isBloqueado()
                && usuarioRepository.countByRolAndBloqueadoFalse(Rol.ADMIN) <= 1) {
            throw new ReglaNegocioException("No puedes dejar al sistema sin un Admin activo");
        }
        usuario.setNombre(nombre.strip());
        usuario.setRol(rol);
        return usuarioRepository.save(usuario);
    }

    /**
     * Bloquea a un usuario: no puede estar ya bloqueado, no puede ser el propio usuario que ejecuta la acción ni
     * el último Admin activo. Deja el registro OPERADOR_BLOQUEADO en la bitácora, nunca la contraseña.
     */
    @Transactional
    public Usuario bloquear(Long id, String correoEjecutor) {
        Usuario objetivo = buscar(id);
        if (objetivo.isBloqueado()) {
            throw new ReglaNegocioException("El usuario ya está bloqueado");
        }
        Usuario ejecutor = buscarPorCorreo(correoEjecutor);
        if (objetivo.getId().equals(ejecutor.getId())) {
            throw new ReglaNegocioException("No puedes bloquear tu propio usuario");
        }
        if (objetivo.getRol() == Rol.ADMIN
                && usuarioRepository.countByRolAndBloqueadoFalse(Rol.ADMIN) <= 1) {
            throw new ReglaNegocioException("No puedes bloquear al último Admin activo");
        }
        objetivo.setBloqueado(true);
        usuarioRepository.save(objetivo);
        registrarBloqueo(objetivo, ejecutor);
        return objetivo;
    }

    /**
     * Desbloquea a un usuario. El desbloqueo no se registra en la bitácora porque el CHECK ck_bitacora_accion no
     * tiene una acción de desbloqueo y M8 solo exige registrar OPERADOR_BLOQUEADO; no se inventa una acción nueva.
     */
    @Transactional
    public Usuario desbloquear(Long id) {
        Usuario usuario = buscar(id);
        if (!usuario.isBloqueado()) {
            throw new ReglaNegocioException("El usuario no está bloqueado");
        }
        usuario.setBloqueado(false);
        return usuarioRepository.save(usuario);
    }

    private void registrarBloqueo(Usuario objetivo, Usuario ejecutor) {
        RegistroBitacora registro = new RegistroBitacora();
        registro.setFecha(LocalDateTime.now(reloj));
        registro.setAccion(TipoAccion.OPERADOR_BLOQUEADO);
        registro.setMotivo("Usuario bloqueado: " + objetivo.getNombre() + " (" + objetivo.getCorreo() + ")");
        registro.setPqrs(null);
        registro.setUsuario(ejecutor);
        bitacoraRepository.save(registro);
    }

    private Usuario buscar(Long id) {
        return usuarioRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario", id));
    }

    private Usuario buscarPorCorreo(String correo) {
        return usuarioRepository.findByCorreo(correo)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario", correo));
    }

    private void exigirTexto(String valor, String mensaje) {
        if (valor == null || valor.isBlank()) {
            throw new ReglaNegocioException(mensaje);
        }
    }
}
