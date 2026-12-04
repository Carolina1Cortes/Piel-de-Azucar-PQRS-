package co.edu.unal.apolo.presentacion;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import co.edu.unal.apolo.dominio.Categoria;
import co.edu.unal.apolo.dominio.PlantillaRespuesta;
import co.edu.unal.apolo.servicios.PlantillaAdjuntoService;
import co.edu.unal.apolo.servicios.PlantillaService;
import co.edu.unal.apolo.servicios.ReglaNegocioException;

@WebMvcTest(PlantillaController.class)
@WithMockUser(username = "paula@pieldeazucar.co", roles = "ADMIN")
class PlantillaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private PlantillaService plantillaService;

    /** PlantillaController lo pide para mostrar los adjuntos al editar (CU-05-HU-02). */
    @MockBean
    private PlantillaAdjuntoService plantillaAdjuntoService;

    @Test
    void unaPlantillaValidaSeCreaYVuelveALaLista() throws Exception {
        when(plantillaService.crear(any(), any(), any(), any(), any(), any())).thenReturn(plantilla(1000L));

        mockMvc.perform(post("/plantillas").with(csrf())
                        .param("nombre", "Envío demorado")
                        .param("categoria", "ENVIOS_ENTREGAS")
                        .param("tipoConsultaId", "7")
                        .param("asunto", "Sobre tu envío")
                        .param("cuerpo", "Hola {nombre}")
                        .param("palabrasClave", "pedido,estado"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/plantillas"))
                .andExpect(flash().attributeExists("mensajeOk"));

        verify(plantillaService).crear("Envío demorado", Categoria.ENVIOS_ENTREGAS, 7L, "Sobre tu envío", "Hola {nombre}", "pedido,estado");
    }

    @Test
    void unFormularioIncompletoVuelveConLosErrores() throws Exception {
        mockMvc.perform(post("/plantillas").with(csrf())
                        .param("nombre", "")
                        .param("cuerpo", "Hola"))
                .andExpect(status().isOk())
                .andExpect(view().name("plantilla"))
                .andExpect(model().attributeHasFieldErrors("formulario", "nombre", "categoria", "asunto"));

        verify(plantillaService, never()).crear(any(), any(), any(), any(), any(), any());
    }

    @Test
    void siElServicioRechazaLaPlantillaSeMuestraElErrorEnElFormulario() throws Exception {
        when(plantillaService.crear(any(), any(), any(), any(), any(), any())).thenThrow(new ReglaNegocioException("El cuerpo usa variables que no existen"));

        mockMvc.perform(post("/plantillas").with(csrf())
                        .param("nombre", "Envío")
                        .param("categoria", "ENVIOS_ENTREGAS")
                        .param("asunto", "Asunto")
                        .param("cuerpo", "Hola {guia}"))
                .andExpect(status().isOk())
                .andExpect(view().name("plantilla"))
                .andExpect(model().attributeHasErrors("formulario"));
    }
    @Test
    void inactivarUnaPlantillaVuelveALaListaConUnMensaje() throws Exception {
        when(plantillaService.inactivar(3L)).thenReturn(plantilla(3L));
    
        mockMvc.perform(post("/plantillas/3/inactivar").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/plantillas"))
                .andExpect(flash().attributeExists("mensajeOk"));
    }
    
    @Test
    void siLaPlantillaYaEstabaInactivaSeMuestraElError() throws Exception {
        when(plantillaService.inactivar(3L)).thenThrow(new ReglaNegocioException("La plantilla ya está inactiva"));
    
        mockMvc.perform(post("/plantillas/3/inactivar").with(csrf()))
                .andExpect(redirectedUrl("/plantillas"))
                .andExpect(flash().attribute("mensajeError", "La plantilla ya está inactiva"));
    }
    
    @Test
    void reactivarUnaPlantillaVuelveALaListaConUnMensaje() throws Exception {
        when(plantillaService.reactivar(3L)).thenReturn(plantilla(3L));
    
        mockMvc.perform(post("/plantillas/3/reactivar").with(csrf()))
                .andExpect(redirectedUrl("/plantillas"))
                .andExpect(flash().attributeExists("mensajeOk"));
    }
    
    @Test
    void elListadoSePuedeFiltrarPorEstado() throws Exception {
        mockMvc.perform(get("/plantillas").param("estado", "inactivas"))
                .andExpect(status().isOk())
                .andExpect(view().name("plantillas"))
                .andExpect(model().attribute("estado", "inactivas"));
    
        verify(plantillaService).listar(false);
    }

    private static PlantillaRespuesta plantilla(Long id) {
        PlantillaRespuesta plantilla = new PlantillaRespuesta();
        plantilla.setId(id);
        plantilla.setNombre("Estado de pedido");
        plantilla.setCategoria(Categoria.PEDIDOS);
        plantilla.setAsunto("Estado de tu pedido");
        plantilla.setCuerpo("Hola {nombre}");
        plantilla.setActiva(true);
        return plantilla;
    }
}
