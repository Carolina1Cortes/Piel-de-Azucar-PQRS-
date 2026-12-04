package co.edu.unal.apolo.presentacion;

import java.security.Principal;
import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import co.edu.unal.apolo.servicios.EstadisticasEquipo;
import co.edu.unal.apolo.servicios.EstadisticasService;
import co.edu.unal.apolo.servicios.ReglaNegocioException;

/**
 * Pantalla de estadísticas por operador (CU-06-HU-03), solo para el Admin. Cuelga de /operadores para heredar la
 * restricción hasRole('ADMIN') que SeguridadConfig ya aplica a /operadores/**, sin tocar la configuración de
 * seguridad. Controlador delgado: recibe el rango de fechas, llama a un servicio y elige la vista.
 */
@Controller
@RequestMapping("/operadores")
public class EstadisticasController {

    private final EstadisticasService estadisticasService;

    public EstadisticasController(EstadisticasService estadisticasService) {
        this.estadisticasService = estadisticasService;
    }

    @GetMapping("/estadisticas")
    public String estadisticas(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            Principal principal,
            Model model) {
        EstadisticasEquipo estadisticas;
        try {
            estadisticas = estadisticasService.calcular(desde, hasta);
        } catch (ReglaNegocioException e) {
            // Rango inválido: se muestra el mensaje y se recalcula con el rango por defecto (últimos 30 días)
            // para que la pantalla siga teniendo una tabla que mostrar.
            model.addAttribute("mensajeError", e.getMessage());
            estadisticas = estadisticasService.calcular(null, null);
        }
        model.addAttribute("estadisticas", estadisticas);
        model.addAttribute("desde", estadisticas.desde());
        model.addAttribute("hasta", estadisticas.hasta());
        model.addAttribute("usuario", principal.getName());
        return "estadisticas";
    }
}
