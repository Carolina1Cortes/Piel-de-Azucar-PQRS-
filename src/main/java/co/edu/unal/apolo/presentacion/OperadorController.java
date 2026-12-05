package co.edu.unal.apolo.presentacion;

import java.security.Principal;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.validation.Valid;

import co.edu.unal.apolo.dominio.Rol;
import co.edu.unal.apolo.dominio.Usuario;
import co.edu.unal.apolo.servicios.OperadorService;
import co.edu.unal.apolo.servicios.ReglaNegocioException;

/** Módulo del Admin para administrar operadores y administradores (CU-06). Solo el rol Admin entra (SeguridadConfig). */
@Controller
@RequestMapping("/operadores")
public class OperadorController {

    private final OperadorService operadorService;

    public OperadorController(OperadorService operadorService) {
        this.operadorService = operadorService;
    }

    /** Opciones del menú de roles; se agregan al modelo de todas las respuestas de este controlador. */
    @ModelAttribute("roles")
    public Rol[] roles() {
        return Rol.values();
    }

    @GetMapping
    public String listar(Principal principal, Model model) {
        model.addAttribute("operadores", operadorService.listar());
        model.addAttribute("usuario", principal.getName());
        return "operadores";
    }

    @GetMapping("/nuevo")
    public String nuevo(Principal principal, Model model) {
        model.addAttribute("formulario", new OperadorFormulario());
        model.addAttribute("operadorId", null);
        model.addAttribute("usuario", principal.getName());
        return "operador";
    }

    @PostMapping
    public String crear(@Valid @ModelAttribute("formulario") OperadorFormulario formulario,
                        BindingResult errores,
                        Principal principal,
                        Model model,
                        RedirectAttributes redireccion) {
        if (!errores.hasErrors()) {
            try {
                Usuario usuario = operadorService.crear(formulario.getNombre(), formulario.getCorreo(),
                        formulario.getRol(), formulario.getContrasena());
                redireccion.addFlashAttribute("mensajeOk", "Usuario \"" + usuario.getNombre() + "\" creado.");
                return "redirect:/operadores";
            } catch (ReglaNegocioException e) {
                errores.reject("operador.regla", e.getMessage());
            }
        }
        model.addAttribute("operadorId", null);
        model.addAttribute("usuario", principal.getName());
        return "operador";
    }

    @GetMapping("/{id}")
    public String editar(@PathVariable Long id, Principal principal, Model model) {
        Usuario usuario = operadorService.obtener(id);
        model.addAttribute("formulario", OperadorEdicionFormulario.desde(usuario));
        model.addAttribute("operadorId", id);
        model.addAttribute("correo", usuario.getCorreo());
        model.addAttribute("bloqueado", usuario.isBloqueado());
        model.addAttribute("usuario", principal.getName());
        return "operador";
    }

    @PostMapping("/{id}")
    public String actualizar(@PathVariable Long id,
                             @Valid @ModelAttribute("formulario") OperadorEdicionFormulario formulario,
                             BindingResult errores,
                             Principal principal,
                             Model model,
                             RedirectAttributes redireccion) {
        if (!errores.hasErrors()) {
            try {
                Usuario usuario = operadorService.actualizar(id, formulario.getNombre(),
                        formulario.getRol(), principal.getName());
                redireccion.addFlashAttribute("mensajeOk", "Usuario \"" + usuario.getNombre() + "\" actualizado.");
                return "redirect:/operadores";
            } catch (ReglaNegocioException e) {
                errores.reject("operador.regla", e.getMessage());
            }
        }
        model.addAttribute("operadorId", id);
        model.addAttribute("correo", operadorService.obtener(id).getCorreo());
        model.addAttribute("bloqueado", operadorService.obtener(id).isBloqueado());
        model.addAttribute("usuario", principal.getName());
        return "operador";
    }

    @PostMapping("/{id}/bloquear")
    public String bloquear(@PathVariable Long id, Principal principal, RedirectAttributes redireccion) {
        try {
            Usuario usuario = operadorService.bloquear(id, principal.getName());
            redireccion.addFlashAttribute("mensajeOk", "Usuario \"" + usuario.getNombre() + "\" bloqueado.");
        } catch (ReglaNegocioException e) {
            redireccion.addFlashAttribute("mensajeError", e.getMessage());
        }
        return "redirect:/operadores";
    }

    @PostMapping("/{id}/desbloquear")
    public String desbloquear(@PathVariable Long id, RedirectAttributes redireccion) {
        try {
            Usuario usuario = operadorService.desbloquear(id);
            redireccion.addFlashAttribute("mensajeOk", "Usuario \"" + usuario.getNombre() + "\" desbloqueado.");
        } catch (ReglaNegocioException e) {
            redireccion.addFlashAttribute("mensajeError", e.getMessage());
        }
        return "redirect:/operadores";
    }
}
