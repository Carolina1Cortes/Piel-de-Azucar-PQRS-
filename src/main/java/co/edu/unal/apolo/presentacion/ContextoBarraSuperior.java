package co.edu.unal.apolo.presentacion;

import java.security.Principal;
import java.util.Optional;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import co.edu.unal.apolo.dominio.Rol;
import co.edu.unal.apolo.dominio.Usuario;
import co.edu.unal.apolo.integracion.ModoCanal;
import co.edu.unal.apolo.persistencia.UsuarioRepository;
import co.edu.unal.apolo.servicios.ConexionCanalService;

/**
 * Aporta a todas las vistas los datos de la barra superior (M17, CU-00-HU-03): el nombre, el rol y las iniciales
 * de quien inició sesión, y el indicador de canal (modo y cuenta). No tiene lógica de negocio: solo lee el
 * usuario autenticado y el modo del canal con {@link ConexionCanalService}. Si no hay sesión (por ejemplo la
 * pantalla de login) deja los atributos en valores neutros para que la barra no se pinte a medias.
 * <p>
 * Las dos colaboraciones llegan por {@link ObjectProvider} para que este consejo global también se pueda cargar
 * en los cortes de prueba de un solo controlador ({@code @WebMvcTest}) sin obligar a cada uno a declarar esos
 * beans: si no están disponibles, los métodos devuelven los mismos valores neutros que sin sesión.
 */
@ControllerAdvice
public class ContextoBarraSuperior {

    private final ObjectProvider<UsuarioRepository> usuarioRepository;
    private final ObjectProvider<ConexionCanalService> conexionCanalService;

    public ContextoBarraSuperior(ObjectProvider<UsuarioRepository> usuarioRepository,
                                 ObjectProvider<ConexionCanalService> conexionCanalService) {
        this.usuarioRepository = usuarioRepository;
        this.conexionCanalService = conexionCanalService;
    }

    /** Nombre de quien inició sesión; el correo si no se encuentra el usuario; vacío sin sesión. */
    @ModelAttribute("nombreUsuario")
    public String nombreUsuario(Principal principal) {
        if (principal == null) {
            return "";
        }
        return usuario(principal).map(Usuario::getNombre).orElse(principal.getName());
    }

    /** Etiqueta del rol de quien inició sesión (por ejemplo "Operador" o "Admin"); vacío sin sesión. */
    @ModelAttribute("rolUsuario")
    public String rolUsuario(Principal principal) {
        if (principal == null) {
            return "";
        }
        return usuario(principal).map(u -> u.getRol().getEtiqueta()).orElse("");
    }

    /** Verdadero si quien inició sesión es Admin (Líder de Servicio); decide qué enlaces muestra la barra. */
    @ModelAttribute("esAdmin")
    public boolean esAdmin(Principal principal) {
        return principal != null && usuario(principal).map(u -> u.getRol() == Rol.ADMIN).orElse(false);
    }

    /** Iniciales para el avatar (hasta dos letras del nombre); "A" si no hay nombre. */
    @ModelAttribute("inicialesUsuario")
    public String inicialesUsuario(Principal principal) {
        if (principal == null) {
            return "A";
        }
        String nombre = usuario(principal).map(Usuario::getNombre).orElse(principal.getName());
        return iniciales(nombre);
    }

    /** Texto del indicador de canal: "Gmail conectado" o "Modo simulado". Neutro si el servicio no está. */
    @ModelAttribute("canalModo")
    public String canalModo() {
        ConexionCanalService servicio = conexionCanalService.getIfAvailable();
        return servicio == null ? ModoCanal.SIMULADO.getEtiqueta() : servicio.modo().getEtiqueta();
    }

    /** Cuenta de Gmail en modo Gmail (para mostrarla junto al indicador); vacío en modo simulado o sin servicio. */
    @ModelAttribute("canalCuenta")
    public String canalCuenta() {
        ConexionCanalService servicio = conexionCanalService.getIfAvailable();
        return servicio == null ? "" : servicio.cuenta();
    }

    /** Verdadero en modo Gmail (punto verde "conectado"); falso en modo simulado o sin servicio. */
    @ModelAttribute("canalConectado")
    public boolean canalConectado() {
        ConexionCanalService servicio = conexionCanalService.getIfAvailable();
        return servicio != null && servicio.modo() == ModoCanal.GMAIL;
    }

    private Optional<Usuario> usuario(Principal principal) {
        UsuarioRepository repositorio = usuarioRepository.getIfAvailable();
        if (repositorio == null) {
            return Optional.empty();
        }
        return repositorio.findByCorreo(principal.getName());
    }

    /** Hasta dos iniciales en mayúscula del nombre; "A" si no hay texto utilizable. */
    static String iniciales(String nombre) {
        if (nombre == null || nombre.isBlank()) {
            return "A";
        }
        String[] partes = nombre.strip().split("\\s+");
        StringBuilder iniciales = new StringBuilder();
        for (String parte : partes) {
            if (!parte.isEmpty() && iniciales.length() < 2) {
                iniciales.append(Character.toUpperCase(parte.charAt(0)));
            }
        }
        return iniciales.length() == 0 ? "A" : iniciales.toString();
    }
}
