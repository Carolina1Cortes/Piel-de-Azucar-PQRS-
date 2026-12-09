package co.edu.unal.apolo.presentacion;

import java.security.Principal;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import co.edu.unal.apolo.servicios.ReglaNegocioException;
import co.edu.unal.apolo.servicios.SolicitudService;

/**
 * Tablero de solicitudes de escalar y delegar (M22b, CU-04-HU-03 y HU-04). Solo el Admin entra (la restricción
 * de URL está en SeguridadConfig). Lista las pendientes y el historial y deja aceptarlas o rechazarlas; las
 * reglas viven en {@link SolicitudService}.
 */
@Controller
@RequestMapping("/solicitudes")
public class SolicitudController {

    private final SolicitudService solicitudService;

    public SolicitudController(SolicitudService solicitudService) {
        this.solicitudService = solicitudService;
    }

    @GetMapping
    public String listar(Principal principal, Model model) {
        model.addAttribute("pendientes", solicitudService.pendientes());
        model.addAttribute("historial", solicitudService.historial());
        model.addAttribute("usuario", principal.getName());
        return "solicitudes";
    }

    @PostMapping("/{id}/resolver")
    public String resolver(@PathVariable Long id,
                           @RequestParam("aceptar") boolean aceptar,
                           @RequestParam(name = "nota", required = false) String nota,
                           @RequestParam(name = "operadorDestinoId", required = false) Long operadorDestinoId,
                           @RequestParam(name = "volverAPqrs", required = false) Long volverAPqrs,
                           Principal principal,
                           RedirectAttributes redireccion) {
        try {
            solicitudService.resolverSolicitud(id, principal.getName(), aceptar, nota, operadorDestinoId);
            redireccion.addFlashAttribute("mensajeOk", aceptar ? "Solicitud aceptada." : "Solicitud rechazada.");
        } catch (ReglaNegocioException e) {
            redireccion.addFlashAttribute("mensajeError", e.getMessage());
        }
        // Si la decisión se tomó desde el detalle del caso, vuelve ahí; si no, al tablero de solicitudes.
        return volverAPqrs != null ? "redirect:/pqrs/" + volverAPqrs : "redirect:/solicitudes";
    }
}
