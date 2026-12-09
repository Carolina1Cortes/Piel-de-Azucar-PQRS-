package co.edu.unal.apolo.presentacion;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import co.edu.unal.apolo.dominio.Adjunto;
import co.edu.unal.apolo.servicios.AdjuntoDescargable;
import co.edu.unal.apolo.servicios.PlantillaAdjuntoService;
import co.edu.unal.apolo.servicios.RecursoNoEncontradoException;
import co.edu.unal.apolo.servicios.ReglaNegocioException;

@WebMvcTest(PlantillaAdjuntoController.class)
@WithMockUser(username = "paula@pieldeazucar.co", roles = "ADMIN")
class PlantillaAdjuntoControllerTest {

    private static final byte[] PDF = {'%', 'P', 'D', 'F', '-', '1'};

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private PlantillaAdjuntoService plantillaAdjuntoService;

    // ---------- subir

    @Test
    void subirUnArchivoLoEntregaAlServicioYVuelveALaPlantilla() throws Exception {
        Adjunto guardado = new Adjunto();
        guardado.setNombreArchivo("guia.pdf");
        when(plantillaAdjuntoService.adjuntar(eq(2L), any())).thenReturn(guardado);

        mockMvc.perform(multipart("/plantillas/2/adjuntos")
                        .file(new MockMultipartFile("archivo", "guia.pdf", "application/pdf", PDF))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/plantillas/2"))
                .andExpect(flash().attribute("mensajeOk", "Archivo \"guia.pdf\" adjuntado."));

        verify(plantillaAdjuntoService).adjuntar(eq(2L), argThat(archivo ->
                archivo.nombre().equals("guia.pdf") && Arrays.equals(archivo.contenido(), PDF)));
    }

    @Test
    void siElServicioRechazaElArchivoSeMuestraElMotivo() throws Exception {
        when(plantillaAdjuntoService.adjuntar(eq(2L), any()))
                .thenThrow(new ReglaNegocioException("Solo se pueden adjuntar archivos JPG, PNG o PDF: a.docx no es válido"));

        mockMvc.perform(multipart("/plantillas/2/adjuntos")
                        .file(new MockMultipartFile("archivo", "a.docx", "application/octet-stream", new byte[] {1}))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/plantillas/2"))
                .andExpect(flash().attribute("mensajeError",
                        "Solo se pueden adjuntar archivos JPG, PNG o PDF: a.docx no es válido"));
    }

    @Test
    void sinArchivoElegidoElServicioRecibeNadaYAvisa() throws Exception {
        when(plantillaAdjuntoService.adjuntar(eq(2L), isNull()))
                .thenThrow(new ReglaNegocioException("Elige un archivo para subir"));

        mockMvc.perform(multipart("/plantillas/2/adjuntos").with(csrf()))
                .andExpect(redirectedUrl("/plantillas/2"))
                .andExpect(flash().attribute("mensajeError", "Elige un archivo para subir"));
    }

    @Test
    void subirSinTokenCsrfSeRechaza() throws Exception {
        mockMvc.perform(multipart("/plantillas/2/adjuntos")
                        .file(new MockMultipartFile("archivo", "guia.pdf", "application/pdf", PDF)))
                .andExpect(status().isForbidden());
    }

    // ---------- quitar (M22c, CU-05-HU-03)

    @Test
    void quitarUnArchivoLlamaAlServicioYVuelveALaPlantilla() throws Exception {
        mockMvc.perform(post("/plantillas/2/adjuntos/1000/eliminar").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/plantillas/2"))
                .andExpect(flash().attribute("mensajeOk", "Archivo quitado de la plantilla."));

        verify(plantillaAdjuntoService).eliminarAdjunto(1000L);
    }

    @Test
    void quitarUnAdjuntoQueNoEsDePlantillaDevuelve404() throws Exception {
        org.mockito.Mockito.doThrow(new RecursoNoEncontradoException("Adjunto de plantilla", 1L))
                .when(plantillaAdjuntoService).eliminarAdjunto(1L);

        mockMvc.perform(post("/plantillas/2/adjuntos/1/eliminar").with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(view().name("no-encontrado"));
    }

    @Test
    void siNoSePuedeBorrarElArchivoSeMuestraElMotivo() throws Exception {
        org.mockito.Mockito.doThrow(new ReglaNegocioException("No se pudo borrar el archivo guia.pdf. Intenta de nuevo."))
                .when(plantillaAdjuntoService).eliminarAdjunto(1000L);

        mockMvc.perform(post("/plantillas/2/adjuntos/1000/eliminar").with(csrf()))
                .andExpect(redirectedUrl("/plantillas/2"))
                .andExpect(flash().attribute("mensajeError", "No se pudo borrar el archivo guia.pdf. Intenta de nuevo."));
    }

    @Test
    void quitarSinTokenCsrfSeRechaza() throws Exception {
        mockMvc.perform(post("/plantillas/2/adjuntos/1000/eliminar"))
                .andExpect(status().isForbidden());

        org.mockito.Mockito.verify(plantillaAdjuntoService, org.mockito.Mockito.never()).eliminarAdjunto(any());
    }

    // ---------- descargar

    @Test
    void descargaElArchivoConSuNombreOriginal() throws Exception {
        when(plantillaAdjuntoService.descargar(1000L))
                .thenReturn(new AdjuntoDescargable("guía de uso.pdf", "application/pdf", PDF));

        mockMvc.perform(get("/plantillas/2/adjuntos/1000"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(header().string("Content-Disposition", containsString("UTF-8''gu%C3%ADa%20de%20uso.pdf")))
                .andExpect(content().bytes(PDF));
    }

    @Test
    void siElArchivoNoEstaDisponibleVuelveALaPlantillaConElMotivo() throws Exception {
        when(plantillaAdjuntoService.descargar(1000L))
                .thenThrow(new ReglaNegocioException("El archivo guia.pdf no está disponible. Elimínalo y vuelve a subirlo."));

        mockMvc.perform(get("/plantillas/2/adjuntos/1000"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/plantillas/2"))
                .andExpect(flash().attribute("mensajeError",
                        "El archivo guia.pdf no está disponible. Elimínalo y vuelve a subirlo."));
    }

    @Test
    void unAdjuntoQueNoEsDePlantillaMuestraNoEncontrado() throws Exception {
        when(plantillaAdjuntoService.descargar(1L))
                .thenThrow(new RecursoNoEncontradoException("Adjunto de plantilla", 1L));

        mockMvc.perform(get("/plantillas/2/adjuntos/1"))
                .andExpect(status().isNotFound())
                .andExpect(view().name("no-encontrado"));
    }
}
