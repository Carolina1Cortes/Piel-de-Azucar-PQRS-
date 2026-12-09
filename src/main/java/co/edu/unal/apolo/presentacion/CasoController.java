package co.edu.unal.apolo.presentacion;

import java.io.IOException;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import java.nio.charset.StandardCharsets;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.validation.Valid;

import co.edu.unal.apolo.dominio.CategoriaResolucion;
import co.edu.unal.apolo.dominio.PasoProtocolo;
import co.edu.unal.apolo.dominio.TipoSolicitud;
import co.edu.unal.apolo.servicios.AdjuntoDescargable;
import co.edu.unal.apolo.servicios.ArchivoAdjunto;
import co.edu.unal.apolo.servicios.PqrsService;
import co.edu.unal.apolo.servicios.ReglaNegocioException;
import co.edu.unal.apolo.servicios.RespuestaSugerida;
import co.edu.unal.apolo.servicios.RespuestaSugeridaService;
import co.edu.unal.apolo.servicios.RespuestaSugeridaService.SugerenciaPlantilla;
import co.edu.unal.apolo.servicios.SolicitudService;

/** Pantalla de un caso: ver la conversación, tomar el caso, completar el protocolo crítico, responder, resolver y agregar notas internas. Las reglas viven en PqrsService. */
@Controller
@RequestMapping("/pqrs")
public class CasoController {

    private final PqrsService pqrsService;
    private final RespuestaSugeridaService respuestaSugeridaService;
    private final SolicitudService solicitudService;

    public CasoController(PqrsService pqrsService, RespuestaSugeridaService respuestaSugeridaService,
                          SolicitudService solicitudService) {
        this.pqrsService = pqrsService;
        this.respuestaSugeridaService = respuestaSugeridaService;
        this.solicitudService = solicitudService;
    }

    @GetMapping("/{id}")
    public String ver(@PathVariable Long id,
                      @RequestParam(name = "usarSugerida", defaultValue = "false") boolean usarSugerida,
                      @RequestParam(name = "usarPropuesta", defaultValue = "false") boolean usarPropuesta,
                      @RequestParam(name = "plantillaId", required = false) Long plantillaId,
                      Principal principal, Model model) {
        if (usarSugerida) {
            sugerenciaParaPrecargar(id, plantillaId).ifPresent(sugerida -> {
                RespuestaFormulario formulario = new RespuestaFormulario();
                formulario.setAsunto(sugerida.asunto());
                formulario.setCuerpo(sugerida.cuerpo());
                formulario.setPlantillaId(sugerida.plantillaId());
                formulario.setIncluirArchivosPlantilla(true);
                model.addAttribute("formulario", formulario);
            });
        } else if (usarPropuesta) {
            // "Editar antes de enviar" (M22): carga la respuesta automática propuesta en el compositor.
            pqrsService.propuestaAutomatizacion(id).ifPresent(propuesta -> {
                RespuestaFormulario formulario = new RespuestaFormulario();
                formulario.setAsunto(propuesta.asunto());
                formulario.setCuerpo(propuesta.cuerpo());
                formulario.setPlantillaId(propuesta.plantillaId());
                formulario.setIncluirArchivosPlantilla(true);
                model.addAttribute("formulario", formulario);
            });
        }
        cargarCaso(id, principal, model);
        return "caso";
    }

    /**
     * La sugerencia que se precarga al pulsar "Usar": si viene {@code plantillaId}, la plantilla sugerida por
     * palabras clave con ese id; si no, la sugerencia por tipo de consulta del caso.
     */
    private Optional<RespuestaSugerida> sugerenciaParaPrecargar(Long id, Long plantillaId) {
        if (plantillaId != null) {
            return respuestaSugeridaService.sugerirPlantillas(id).stream()
                    .map(SugerenciaPlantilla::sugerida)
                    .filter(sugerida -> plantillaId.equals(sugerida.plantillaId()))
                    .findFirst();
        }
        return respuestaSugeridaService.sugerir(id);
    }

    /** Las categorías del menú de "Resolver caso"; se agregan al modelo de todas las respuestas de este controlador. */
    @ModelAttribute("categoriasResolucion")
    public CategoriaResolucion[] categoriasResolucion() {
        return CategoriaResolucion.values();
    }

    @PostMapping("/{id}/tomar")
    public String tomar(@PathVariable Long id, Principal principal, RedirectAttributes redireccion) {
        try {
            pqrsService.tomarCaso(id, principal.getName());
            redireccion.addFlashAttribute("mensajeOk", "Caso tomado. Ya puedes responder.");
        } catch (ReglaNegocioException e) {
            redireccion.addFlashAttribute("mensajeError", e.getMessage());
        }
        return "redirect:/pqrs/" + id;
    }

    @PostMapping("/{id}/protocolo/{paso}")
    public String completarPaso(@PathVariable Long id, @PathVariable PasoProtocolo paso, Principal principal,
                                RedirectAttributes redireccion) {
        try {
            pqrsService.completarPaso(id, principal.getName(), paso);
            redireccion.addFlashAttribute("mensajeOk", "Paso del protocolo completado.");
        } catch (ReglaNegocioException e) {
            redireccion.addFlashAttribute("mensajeError", e.getMessage());
        }
        return "redirect:/pqrs/" + id;
    }

    @PostMapping("/{id}/responder")
    public String responder(@PathVariable Long id,
                            @Valid @ModelAttribute("formulario") RespuestaFormulario formulario,
                            BindingResult errores,
                            @RequestParam(name = "adjuntos", required = false) List<MultipartFile> adjuntos,
                            Principal principal,
                            Model model,
                            RedirectAttributes redireccion) {
        if (errores.hasErrors()) {
            cargarCaso(id, principal, model);
            return "caso";
        }
        try {
            List<ArchivoAdjunto> archivos = archivosDe(adjuntos);
            archivos.addAll(respuestaSugeridaService.archivosDePlantilla(formulario.getPlantillaId()));
            pqrsService.enviarRespuesta(id, principal.getName(), formulario.getAsunto(), formulario.getCuerpo(),
                    archivos);
            redireccion.addFlashAttribute("mensajeOk", archivos.isEmpty()
                    ? "Respuesta enviada por el canal simulado."
                    : "Respuesta enviada por el canal simulado con " + archivos.size() + " adjunto(s).");
        } catch (IOException e) {
            redireccion.addFlashAttribute("mensajeError", "No se pudieron leer los adjuntos. Intenta de nuevo.");
        } catch (ReglaNegocioException e) {
            redireccion.addFlashAttribute("mensajeError", e.getMessage());
        }
        return "redirect:/pqrs/" + id;
    }

    @PostMapping("/{id}/resolver")
    public String resolver(@PathVariable Long id,
                           @Valid @ModelAttribute("resolucionFormulario") ResolucionFormulario formulario,
                           BindingResult errores,
                           Principal principal,
                           Model model,
                           RedirectAttributes redireccion) {
        if (errores.hasErrors()) {
            cargarCaso(id, principal, model);
            return "caso";
        }
        try {
            pqrsService.resolverCaso(id, principal.getName(), formulario.getCategoria(), formulario.getNota());
            redireccion.addFlashAttribute("mensajeOk", "Caso resuelto. Ya no admite respuestas.");
        } catch (ReglaNegocioException e) {
            redireccion.addFlashAttribute("mensajeError", e.getMessage());
        }
        return "redirect:/pqrs/" + id;
    }

    @PostMapping("/{id}/notas")
    public String agregarNota(@PathVariable Long id,
                              @Valid @ModelAttribute("notaFormulario") NotaInternaFormulario notaFormulario,
                              BindingResult errores,
                              Principal principal,
                              Model model,
                              RedirectAttributes redireccion) {
        if (errores.hasErrors()) {
            cargarCaso(id, principal, model);
            return "caso";
        }
        try {
            pqrsService.agregarNotaInterna(id, principal.getName(), notaFormulario.getNota());
            redireccion.addFlashAttribute("mensajeOk", "Nota interna guardada. Solo la ve el equipo.");
        } catch (ReglaNegocioException e) {
            redireccion.addFlashAttribute("mensajeError", e.getMessage());
        }
        return "redirect:/pqrs/" + id;
    }

    /** Abre (en el navegador) un archivo que la persona cliente adjuntó a un mensaje del caso. */
    @GetMapping("/{id}/adjuntos/{adjuntoId}")
    public Object abrirAdjunto(@PathVariable Long id, @PathVariable Long adjuntoId, Principal principal,
                               RedirectAttributes redireccion) {
        try {
            AdjuntoDescargable archivo = pqrsService.descargarAdjunto(id, adjuntoId, principal.getName());
            ContentDisposition disposicion = ContentDisposition.inline()
                    .filename(archivo.nombre(), StandardCharsets.UTF_8)
                    .build();
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(archivo.tipoMime()))
                    .header(HttpHeaders.CONTENT_DISPOSITION, disposicion.toString())
                    .body(archivo.contenido());
        } catch (ReglaNegocioException e) {
            // El archivo ya no está en disco: se vuelve al caso con el motivo.
            redireccion.addFlashAttribute("mensajeError", e.getMessage());
            return "redirect:/pqrs/" + id;
        }
    }

    @PostMapping("/{id}/delegar")
    public String delegar(@PathVariable Long id,
                          @RequestParam("operadorDestinoId") Long operadorDestinoId,
                          Principal principal,
                          RedirectAttributes redireccion) {
        try {
            pqrsService.delegarCaso(id, principal.getName(), operadorDestinoId);
            redireccion.addFlashAttribute("mensajeOk", "Caso delegado.");
        } catch (ReglaNegocioException e) {
            redireccion.addFlashAttribute("mensajeError", e.getMessage());
        }
        return "redirect:/pqrs/" + id;
    }

    /** Un Operador solicita escalar el caso (M22b, CU-04-HU-03): el Admin lo decide después. */
    @PostMapping("/{id}/solicitar/escalar")
    public String solicitarEscalamiento(@PathVariable Long id,
                                        @Valid @ModelAttribute("solicitarEscalarFormulario") SolicitudEscalamientoFormulario formulario,
                                        BindingResult errores,
                                        Principal principal,
                                        Model model,
                                        RedirectAttributes redireccion) {
        if (errores.hasErrors()) {
            cargarCaso(id, principal, model);
            return "caso";
        }
        try {
            solicitudService.solicitarEscalamiento(id, principal.getName(), formulario.getMotivo());
            redireccion.addFlashAttribute("mensajeOk", "Solicitud de escalamiento enviada. Un Admin la revisará.");
        } catch (ReglaNegocioException e) {
            redireccion.addFlashAttribute("mensajeError", e.getMessage());
        }
        return "redirect:/pqrs/" + id;
    }

    /** Un Operador solicita delegar el caso (M22b, CU-04-HU-04): el Admin elige el destino y lo decide. */
    @PostMapping("/{id}/solicitar/delegar")
    public String solicitarDelegacion(@PathVariable Long id,
                                      @Valid @ModelAttribute("solicitarDelegarFormulario") SolicitudDelegacionFormulario formulario,
                                      BindingResult errores,
                                      Principal principal,
                                      Model model,
                                      RedirectAttributes redireccion) {
        if (errores.hasErrors()) {
            cargarCaso(id, principal, model);
            return "caso";
        }
        try {
            solicitudService.solicitarDelegacion(id, principal.getName(), formulario.getMotivo(),
                    formulario.getOperadorSugeridoId());
            redireccion.addFlashAttribute("mensajeOk", "Solicitud de delegación enviada. Un Admin la revisará.");
        } catch (ReglaNegocioException e) {
            redireccion.addFlashAttribute("mensajeError", e.getMessage());
        }
        return "redirect:/pqrs/" + id;
    }

    /** Confirma la respuesta automática propuesta (M22, CU-02-HU-04): la envía y deja el caso en atención. */
    @PostMapping("/{id}/automatizacion/confirmar")
    public String confirmarAutomatizacion(@PathVariable Long id, Principal principal,
                                          RedirectAttributes redireccion) {
        try {
            pqrsService.confirmarAutomatizacion(id, principal.getName());
            redireccion.addFlashAttribute("mensajeOk", "Respuesta automática enviada. El caso queda en atención.");
        } catch (ReglaNegocioException e) {
            redireccion.addFlashAttribute("mensajeError", e.getMessage());
        }
        return "redirect:/pqrs/" + id;
    }

    /** Descarta la respuesta automática propuesta (M22, CU-02-HU-04): no envía nada y pasa a atención manual. */
    @PostMapping("/{id}/automatizacion/descartar")
    public String descartarAutomatizacion(@PathVariable Long id, Principal principal,
                                          RedirectAttributes redireccion) {
        try {
            pqrsService.descartarAutomatizacion(id, principal.getName());
            redireccion.addFlashAttribute("mensajeOk", "Respuesta automática descartada. El caso pasa a atención manual.");
        } catch (ReglaNegocioException e) {
            redireccion.addFlashAttribute("mensajeError", e.getMessage());
        }
        return "redirect:/pqrs/" + id;
    }

    /**
     * Convierte los archivos del formulario al tipo que entiende el servicio. Se ignora el campo vacío que envía el
     * navegador cuando no se elige ningún archivo; un archivo elegido pero vacío sí pasa, y el servicio lo rechaza.
     */
    private List<ArchivoAdjunto> archivosDe(List<MultipartFile> adjuntos) throws IOException {
        List<ArchivoAdjunto> archivos = new ArrayList<>();
        if (adjuntos == null) {
            return archivos;
        }
        for (MultipartFile adjunto : adjuntos) {
            String nombre = adjunto.getOriginalFilename();
            if (nombre == null || nombre.isBlank()) {
                continue;
            }
            archivos.add(new ArchivoAdjunto(nombre, adjunto.getBytes()));
        }
        return archivos;
    }

    /** Carga el caso y deja en el modelo los formularios (vacíos si no vienen ya con errores de validación). */
    private void cargarCaso(Long id, Principal principal, Model model) {
        model.addAttribute("caso", pqrsService.detalle(id, principal.getName()));
        model.addAttribute("usuario", principal.getName());
        model.addAttribute("automatizacionPropuesta", pqrsService.propuestaAutomatizacion(id).orElse(null));
        model.addAttribute("sugerida", respuestaSugeridaService.sugerir(id).orElse(null));
        model.addAttribute("sugerenciasPlantilla", respuestaSugeridaService.sugerirPlantillas(id));
        // M22b: solicitudes pendientes de este caso (el aviso para el Operador y la tarjeta para el Admin).
        model.addAttribute("solicitudEscalarPendiente",
                solicitudService.pendienteDeCaso(id, TipoSolicitud.ESCALAR).orElse(null));
        model.addAttribute("solicitudDelegarPendiente",
                solicitudService.pendienteDeCaso(id, TipoSolicitud.DELEGAR).orElse(null));
        if (!model.containsAttribute("formulario")) {
            model.addAttribute("formulario", new RespuestaFormulario());
        }
        if (!model.containsAttribute("resolucionFormulario")) {
            model.addAttribute("resolucionFormulario", new ResolucionFormulario());
        }
        if (!model.containsAttribute("notaFormulario")) {
            model.addAttribute("notaFormulario", new NotaInternaFormulario());
        }
        if (!model.containsAttribute("solicitarEscalarFormulario")) {
            model.addAttribute("solicitarEscalarFormulario", new SolicitudEscalamientoFormulario());
        }
        if (!model.containsAttribute("solicitarDelegarFormulario")) {
            model.addAttribute("solicitarDelegarFormulario", new SolicitudDelegacionFormulario());
        }
    }
}
