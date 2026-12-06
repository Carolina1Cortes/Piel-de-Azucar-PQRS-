package co.edu.unal.apolo.presentacion;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import co.edu.unal.apolo.dominio.Adjunto;
import co.edu.unal.apolo.servicios.AdjuntoDescargable;
import co.edu.unal.apolo.servicios.ArchivoAdjunto;
import co.edu.unal.apolo.servicios.PlantillaAdjuntoService;
import co.edu.unal.apolo.servicios.RecursoNoEncontradoException;
import co.edu.unal.apolo.servicios.ReglaNegocioException;

/**
 * Archivos de una plantilla de respuesta: subir y descargar (CU-05-HU-02). Solo el rol Admin entra, igual
 * que al resto de /plantillas (SeguridadConfig). Las reglas viven en PlantillaAdjuntoService.
 */
@Controller
@RequestMapping("/plantillas/{plantillaId}/adjuntos")
public class PlantillaAdjuntoController {

    private final PlantillaAdjuntoService plantillaAdjuntoService;

    public PlantillaAdjuntoController(PlantillaAdjuntoService plantillaAdjuntoService) {
        this.plantillaAdjuntoService = plantillaAdjuntoService;
    }

    @PostMapping
    public String subir(@PathVariable Long plantillaId,
                        @RequestParam(name = "archivo", required = false) MultipartFile archivo,
                        RedirectAttributes redireccion) {
        try {
            ArchivoAdjunto recibido = archivo == null
                    ? null
                    : new ArchivoAdjunto(archivo.getOriginalFilename(), archivo.getBytes());
            Adjunto adjunto = plantillaAdjuntoService.adjuntar(plantillaId, recibido);
            redireccion.addFlashAttribute("mensajeOk", "Archivo \"" + adjunto.getNombreArchivo() + "\" adjuntado.");
        } catch (ReglaNegocioException e) {
            redireccion.addFlashAttribute("mensajeError", e.getMessage());
        } catch (IOException e) {
            redireccion.addFlashAttribute("mensajeError", "No se pudo leer el archivo. Intenta de nuevo.");
        }
        return "redirect:/plantillas/" + plantillaId;
    }

    /**
     * Quita un archivo de la plantilla (M22c, CU-05-HU-03). Solo Admin (SeguridadConfig). Si el adjunto no es de
     * una plantilla, el servicio lanza {@link RecursoNoEncontradoException} y se traduce en 404 (ManejadorErrores),
     * de modo que nunca se borra un adjunto que no corresponde. Redirige a la plantilla con un mensaje.
     */
    @PostMapping("/{adjuntoId}/eliminar")
    public String eliminar(@PathVariable Long plantillaId,
                           @PathVariable Long adjuntoId,
                           RedirectAttributes redireccion) {
        try {
            plantillaAdjuntoService.eliminarAdjunto(adjuntoId);
            redireccion.addFlashAttribute("mensajeOk", "Archivo quitado de la plantilla.");
        } catch (ReglaNegocioException e) {
            redireccion.addFlashAttribute("mensajeError", e.getMessage());
        }
        return "redirect:/plantillas/" + plantillaId;
    }

    @GetMapping("/{adjuntoId}")
    public ResponseEntity<byte[]> descargar(@PathVariable Long plantillaId,
                                            @PathVariable Long adjuntoId,
                                            RedirectAttributes redireccion) {
        try {
            AdjuntoDescargable archivo = plantillaAdjuntoService.descargar(adjuntoId);
            ContentDisposition disposicion = ContentDisposition.attachment()
                    .filename(archivo.nombre(), StandardCharsets.UTF_8)
                    .build();
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(archivo.tipoMime()))
                    .header(HttpHeaders.CONTENT_DISPOSITION, disposicion.toString())
                    .body(archivo.contenido());
        } catch (ReglaNegocioException e) {
            redireccion.addFlashAttribute("mensajeError", e.getMessage());
            return ResponseEntity.status(HttpStatus.FOUND)
                    .location(URI.create("/plantillas/" + plantillaId))
                    .build();
        }
    }
}
