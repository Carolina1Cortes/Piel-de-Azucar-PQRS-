package co.edu.unal.apolo.presentacion;

import java.security.Principal;
import java.util.List;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;


import jakarta.validation.Valid;

import co.edu.unal.apolo.dominio.Categoria;
import co.edu.unal.apolo.dominio.PlantillaRespuesta;
import co.edu.unal.apolo.dominio.TipoConsulta;
import co.edu.unal.apolo.dominio.VariablePlantilla;
import co.edu.unal.apolo.servicios.PlantillaAdjuntoService;
import co.edu.unal.apolo.servicios.PlantillaService;
import co.edu.unal.apolo.servicios.ReglaNegocioException;

/** Módulo del Líder de Servicio para crear, editar y eliminar plantillas de respuesta. Solo el rol Admin entra (SeguridadConfig). */
@Controller
@RequestMapping("/plantillas")
public class PlantillaController {

    private final PlantillaService plantillaService;
    private final PlantillaAdjuntoService plantillaAdjuntoService;

    public PlantillaController(PlantillaService plantillaService, PlantillaAdjuntoService plantillaAdjuntoService) {
        this.plantillaService = plantillaService;
        this.plantillaAdjuntoService = plantillaAdjuntoService;
    }

    /** Opciones de los menús del formulario; se agregan al modelo de todas las respuestas de este controlador. */
    @ModelAttribute("categorias")
    public Categoria[] categorias() {
        return Categoria.values();
    }

    @ModelAttribute("tiposConsulta")
    public List<TipoConsulta> tiposConsulta() {
        return plantillaService.listarTiposConsulta();
    }

    @ModelAttribute("variables")
    public VariablePlantilla[] variables() {
        return VariablePlantilla.values();
    }

    @GetMapping
    public String listar(@RequestParam(defaultValue = "todas") String estado, Principal principal, Model model) {
        Boolean activa = switch (estado) {
            case "activas" -> true;
            case "inactivas" -> false;
            default -> null;
        };
        model.addAttribute("plantillas", plantillaService.listar(activa));
        model.addAttribute("estado", activa == null ? "todas" : estado);
        model.addAttribute("usuario", principal.getName());
        return "plantillas";
    }

    @GetMapping("/nueva")
    public String nueva(Principal principal, Model model) {
        model.addAttribute("formulario", new PlantillaFormulario());
        cargarVista(null, principal, model);
        return "plantilla";
    }

    @PostMapping
    public String crear(@Valid @ModelAttribute("formulario") PlantillaFormulario formulario,
                        BindingResult errores,
                        Principal principal,
                        Model model,
                        RedirectAttributes redireccion) {
        if (!errores.hasErrors()) {
            try {
                PlantillaRespuesta plantilla = plantillaService.crear(formulario.getNombre(), formulario.getCategoria(),
                        formulario.getTipoConsultaId(), formulario.getAsunto(), formulario.getCuerpo(),
                        formulario.getPalabrasClave());
                redireccion.addFlashAttribute("mensajeOk", "Plantilla \"" + plantilla.getNombre() + "\" creada.");
                return "redirect:/plantillas";
            } catch (ReglaNegocioException e) {
                errores.reject("plantilla.regla", e.getMessage());
            }
        }
        cargarVista(null, principal, model);
        return "plantilla";
    }

    @GetMapping("/{id}")
    public String editar(@PathVariable Long id, Principal principal, Model model) {
        model.addAttribute("formulario", PlantillaFormulario.desde(plantillaService.obtener(id)));
        cargarVista(id, principal, model);
        return "plantilla";
    }

    @PostMapping("/{id}")
    public String actualizar(@PathVariable Long id,
                             @Valid @ModelAttribute("formulario") PlantillaFormulario formulario,
                             BindingResult errores,
                             Principal principal,
                             Model model,
                             RedirectAttributes redireccion) {
        if (!errores.hasErrors()) {
            try {
                PlantillaRespuesta plantilla = plantillaService.actualizar(id, formulario.getNombre(),
                        formulario.getCategoria(), formulario.getTipoConsultaId(), formulario.getAsunto(),
                        formulario.getCuerpo(), formulario.getPalabrasClave());
                redireccion.addFlashAttribute("mensajeOk", "Plantilla \"" + plantilla.getNombre() + "\" actualizada.");
                return "redirect:/plantillas";
            } catch (ReglaNegocioException e) {
                errores.reject("plantilla.regla", e.getMessage());
            }
        }
        cargarVista(id, principal, model);
        return "plantilla";
    }

    @PostMapping("/{id}/inactivar")
    public String inactivar(@PathVariable Long id, RedirectAttributes redireccion) {
        try {
            PlantillaRespuesta plantilla = plantillaService.inactivar(id);
            redireccion.addFlashAttribute("mensajeOk",
                    "Plantilla \"" + plantilla.getNombre() + "\" inactivada. Ya no se sugiere a los agentes.");
        } catch (ReglaNegocioException e) {
            redireccion.addFlashAttribute("mensajeError", e.getMessage());
        }
        return "redirect:/plantillas";
    }

    @PostMapping("/{id}/reactivar")
    public String reactivar(@PathVariable Long id, RedirectAttributes redireccion) {
        try {
            PlantillaRespuesta plantilla = plantillaService.reactivar(id);
            redireccion.addFlashAttribute("mensajeOk", "Plantilla \"" + plantilla.getNombre() + "\" reactivada.");
        } catch (ReglaNegocioException e) {
            redireccion.addFlashAttribute("mensajeError", e.getMessage());
        }
        return "redirect:/plantillas";
    }
    @PostMapping("/{id}/eliminar")
    public String eliminar(@PathVariable Long id, RedirectAttributes redireccion) {
        plantillaService.eliminar(id);
        redireccion.addFlashAttribute("mensajeOk", "Plantilla eliminada.");
        return "redirect:/plantillas";
    }

    private void cargarVista(Long id, Principal principal, Model model) {
        model.addAttribute("plantillaId", id);
        model.addAttribute("adjuntos", id == null ? List.of() : plantillaAdjuntoService.listar(id));
        model.addAttribute("usuario", principal.getName());
    }
}
