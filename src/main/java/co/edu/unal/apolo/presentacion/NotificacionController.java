package co.edu.unal.apolo.presentacion;

import java.security.Principal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import co.edu.unal.apolo.dominio.Notificacion;
import co.edu.unal.apolo.dominio.Usuario;
import co.edu.unal.apolo.persistencia.UsuarioRepository;
import co.edu.unal.apolo.servicios.NotificacionService;
import co.edu.unal.apolo.servicios.RecursoNoEncontradoException;

/**
 * Campana e historial de notificaciones (CU-00-HU-04, M20). Cada persona solo ve las suyas: el controlador
 * resuelve el usuario autenticado por su correo y le pide a {@link NotificacionService} solo sus notificaciones.
 * La campana de la barra superior la pinta el {@code @ControllerAdvice} en cada página; aquí viven el historial
 * paginado, el resumen en JSON para la mejora progresiva y las acciones de marcar como leída.
 */
@Controller
public class NotificacionController {

    /** Notificaciones por página en el historial. */
    static final int TAMANO_PAGINA = 20;

    private final NotificacionService notificacionService;
    private final UsuarioRepository usuarioRepository;
    private final Clock reloj;

    public NotificacionController(NotificacionService notificacionService,
                                  UsuarioRepository usuarioRepository,
                                  Clock reloj) {
        this.notificacionService = notificacionService;
        this.usuarioRepository = usuarioRepository;
        this.reloj = reloj;
    }

    /** Historial paginado de las notificaciones del usuario (la campana sin JS enlaza aquí). */
    @GetMapping("/notificaciones")
    public String historial(@RequestParam(name = "pagina", defaultValue = "0") int pagina,
                            Principal principal, Model model) {
        Usuario usuario = usuarioActual(principal);
        List<Notificacion> todas = notificacionService.listar(usuario.getId());
        LocalDateTime ahora = LocalDateTime.now(reloj);

        int paginaSegura = Math.max(pagina, 0);
        int desde = Math.min(paginaSegura * TAMANO_PAGINA, todas.size());
        int hasta = Math.min(desde + TAMANO_PAGINA, todas.size());
        List<NotificacionVista> vista = todas.subList(desde, hasta).stream()
                .map(n -> NotificacionVista.de(n, ahora))
                .toList();
        int totalPaginas = Math.max(1, (int) Math.ceil(todas.size() / (double) TAMANO_PAGINA));

        model.addAttribute("notificaciones", vista);
        model.addAttribute("pagina", paginaSegura);
        model.addAttribute("totalPaginas", totalPaginas);
        model.addAttribute("hayMas", hasta < todas.size());
        model.addAttribute("usuario", principal.getName());
        return "notificaciones";
    }

    /** Resumen en JSON para la campana con JS: contador de no leídas y las últimas 10. */
    @GetMapping("/notificaciones/resumen")
    @ResponseBody
    public Resumen resumen(Principal principal) {
        Usuario usuario = usuarioActual(principal);
        LocalDateTime ahora = LocalDateTime.now(reloj);
        List<NotificacionVista> ultimas = notificacionService.listar(usuario.getId()).stream()
                .limit(10)
                .map(n -> NotificacionVista.de(n, ahora))
                .toList();
        return new Resumen(notificacionService.contarNoLeidas(usuario.getId()), ultimas);
    }

    /** Marca una notificación como leída y lleva a su caso (o a la bandeja si la notificación no tiene caso). */
    @PostMapping("/notificaciones/{id}/leer")
    public String leer(@PathVariable Long id,
                       @RequestParam(name = "pqrsId", required = false) Long pqrsId,
                       Principal principal) {
        Usuario usuario = usuarioActual(principal);
        notificacionService.marcarLeida(id, usuario.getId());
        return "redirect:" + (pqrsId != null ? "/pqrs/" + pqrsId : "/notificaciones");
    }

    /** Marca como leídas todas las notificaciones del usuario. */
    @PostMapping("/notificaciones/leer-todas")
    public String leerTodas(Principal principal) {
        Usuario usuario = usuarioActual(principal);
        notificacionService.marcarTodasLeidas(usuario.getId());
        return "redirect:/notificaciones";
    }

    private Usuario usuarioActual(Principal principal) {
        return usuarioRepository.findByCorreo(principal.getName())
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario", principal.getName()));
    }

    /** Cuerpo JSON del resumen de la campana. */
    public record Resumen(long noLeidas, List<NotificacionVista> notificaciones) {
    }
}
