package co.edu.unal.apolo.presentacion;

import java.security.Principal;
import java.time.LocalDate;

import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestParam;

import co.edu.unal.apolo.dominio.Categoria;
import co.edu.unal.apolo.dominio.EstadoPqrs;
import co.edu.unal.apolo.dominio.Prioridad;
import co.edu.unal.apolo.dominio.TipoAutomatizacion;
import co.edu.unal.apolo.servicios.FiltroPqrs;
import co.edu.unal.apolo.servicios.PqrsService;
import co.edu.unal.apolo.servicios.ResumenPqrs;

/**
 * Bandeja de PQRS con búsqueda y filtros compactos (CU-01-HU-03, M18). Recibe los parámetros de la
 * "Especificación de filtros", arma un {@link FiltroPqrs} y pide la página a {@link PqrsService#buscar}, que
 * aplica siempre la visibilidad por rol. El controlador no tiene reglas de negocio: solo mapea parámetros,
 * elige la vista y deja en el modelo lo que la plantilla necesita para re-pintar los filtros y los chips.
 */
@Controller
public class InicioController {

    private final PqrsService pqrsService;

    public InicioController(PqrsService pqrsService) {
        this.pqrsService = pqrsService;
    }

    /** Opciones de los desplegables de filtro; se agregan al modelo de todas las respuestas de este controlador. */
    @ModelAttribute("categorias")
    public Categoria[] categorias() {
        return Categoria.values();
    }

    @ModelAttribute("prioridades")
    public Prioridad[] prioridades() {
        return Prioridad.values();
    }

    @ModelAttribute("estados")
    public EstadoPqrs[] estados() {
        return EstadoPqrs.values();
    }

    @ModelAttribute("automatizaciones")
    public TipoAutomatizacion[] automatizaciones() {
        return TipoAutomatizacion.values();
    }

    @GetMapping("/")
    public String inicio(
            @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "categoria", required = false) Categoria categoria,
            @RequestParam(name = "prioridad", required = false) Prioridad prioridad,
            @RequestParam(name = "estado", required = false) EstadoPqrs estado,
            @RequestParam(name = "automatizacion", required = false) TipoAutomatizacion automatizacion,
            @RequestParam(name = "desde", required = false)
                @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(name = "hasta", required = false)
                @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(name = "responsable", required = false) String responsable,
            @RequestParam(name = "orden", required = false) String orden,
            @RequestParam(name = "pagina", defaultValue = "0") int pagina,
            Principal principal, Model model) {

        FiltroPqrs filtro = new FiltroPqrs(normalizar(q), categoria, prioridad, estado, automatizacion, desde, hasta,
                responsableDe(responsable), ordenDe(orden));
        Page<ResumenPqrs> pagina0 = pqrsService.buscar(filtro, principal.getName(), pagina);

        model.addAttribute("pagina", pagina0);
        model.addAttribute("filtro", filtro);
        model.addAttribute("hayFiltros", tieneFiltros(filtro));
        model.addAttribute("usuario", principal.getName());
        return "inicio";
    }

    /** Texto de búsqueda sin espacios en los extremos; null si queda vacío (para no pintar un chip vacío). */
    private String normalizar(String q) {
        if (q == null) {
            return null;
        }
        String limpio = q.strip();
        return limpio.isEmpty() ? null : limpio;
    }

    /** Convierte el parámetro de texto en el enum de responsable; "todos" si no viene o no se reconoce. */
    private FiltroPqrs.Responsable responsableDe(String responsable) {
        if (responsable == null || responsable.isBlank()) {
            return FiltroPqrs.Responsable.TODOS;
        }
        return switch (responsable.toLowerCase()) {
            case "mios" -> FiltroPqrs.Responsable.MIOS;
            case "sin_asignar" -> FiltroPqrs.Responsable.SIN_ASIGNAR;
            default -> FiltroPqrs.Responsable.TODOS;
        };
    }

    /** Convierte el parámetro de texto en el enum de orden; "vence" (por defecto) si no viene o no se reconoce. */
    private FiltroPqrs.Orden ordenDe(String orden) {
        if (orden == null || orden.isBlank()) {
            return FiltroPqrs.Orden.VENCE;
        }
        return switch (orden.toLowerCase()) {
            case "prioridad" -> FiltroPqrs.Orden.PRIORIDAD;
            case "llegada" -> FiltroPqrs.Orden.LLEGADA;
            default -> FiltroPqrs.Orden.VENCE;
        };
    }

    /** Verdadero si hay algún filtro aplicado (para mostrar la fila de chips y el enlace "Limpiar todo"). */
    private boolean tieneFiltros(FiltroPqrs filtro) {
        return filtro.q() != null
                || filtro.categoria() != null
                || filtro.prioridad() != null
                || filtro.estado() != null
                || filtro.automatizacion() != null
                || filtro.desde() != null
                || filtro.hasta() != null
                || filtro.responsable() != FiltroPqrs.Responsable.TODOS;
    }
}
