package co.edu.unal.apolo.presentacion;

import java.security.Principal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import co.edu.unal.apolo.dominio.Rol;
import co.edu.unal.apolo.dominio.Usuario;
import co.edu.unal.apolo.integracion.ModoCanal;
import co.edu.unal.apolo.persistencia.UsuarioRepository;
import co.edu.unal.apolo.servicios.ConexionCanalService;
import co.edu.unal.apolo.servicios.NotificacionService;
import co.edu.unal.apolo.servicios.SolicitudService;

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

    /** Cuántas notificaciones recientes muestra el panel de la campana. */
    private static final int MAXIMO_PANEL = 10;

    private final ObjectProvider<UsuarioRepository> usuarioRepository;
    private final ObjectProvider<ConexionCanalService> conexionCanalService;
    private final ObjectProvider<NotificacionService> notificacionService;
    private final ObjectProvider<SolicitudService> solicitudService;
    private final ObjectProvider<Clock> reloj;

    public ContextoBarraSuperior(ObjectProvider<UsuarioRepository> usuarioRepository,
                                 ObjectProvider<ConexionCanalService> conexionCanalService,
                                 ObjectProvider<NotificacionService> notificacionService,
                                 ObjectProvider<SolicitudService> solicitudService,
                                 ObjectProvider<Clock> reloj) {
        this.usuarioRepository = usuarioRepository;
        this.conexionCanalService = conexionCanalService;
        this.notificacionService = notificacionService;
        this.solicitudService = solicitudService;
        this.reloj = reloj;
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

    /**
     * Cantidad de solicitudes pendientes (contador del enlace "Solicitudes" del Admin, M22b). 0 si no hay
     * sesión, no es Admin o el servicio no está disponible (p. ej. en un corte de prueba de un solo controlador).
     */
    @ModelAttribute("solicitudesPendientes")
    public long solicitudesPendientes(Principal principal) {
        SolicitudService servicio = solicitudService.getIfAvailable();
        if (principal == null || servicio == null || !esAdmin(principal)) {
            return 0;
        }
        return servicio.contarPendientes();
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

    /** Cantidad de notificaciones sin leer de quien inició sesión; 0 sin sesión o sin servicio (contador de la campana). */
    @ModelAttribute("notificacionesNoLeidas")
    public long notificacionesNoLeidas(Principal principal) {
        NotificacionService servicio = notificacionService.getIfAvailable();
        if (principal == null || servicio == null) {
            return 0;
        }
        return usuario(principal).map(u -> servicio.contarNoLeidas(u.getId())).orElse(0L);
    }

    /** Las últimas {@value #MAXIMO_PANEL} notificaciones de quien inició sesión, listas para el panel de la campana. */
    @ModelAttribute("notificacionesRecientes")
    public List<NotificacionVista> notificacionesRecientes(Principal principal) {
        NotificacionService servicio = notificacionService.getIfAvailable();
        if (principal == null || servicio == null) {
            return List.of();
        }
        return usuario(principal).map(u -> {
            LocalDateTime ahora = ahora();
            return servicio.listar(u.getId()).stream()
                    .limit(MAXIMO_PANEL)
                    .map(n -> NotificacionVista.de(n, ahora))
                    .toList();
        }).orElse(List.of());
    }

    private LocalDateTime ahora() {
        Clock clock = reloj.getIfAvailable();
        return clock == null ? LocalDateTime.now() : LocalDateTime.now(clock);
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
