package co.edu.unal.apolo.presentacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.integracion.ModoCanal;
import co.edu.unal.apolo.servicios.ConexionCanalService;
import co.edu.unal.apolo.servicios.EntradaSimuladaService;
import co.edu.unal.apolo.servicios.ReglaNegocioException;

@WebMvcTest(SimuladorController.class)
@WithMockUser(username = "operador1@pieldeazucar.co")
class SimuladorControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private EntradaSimuladaService entradaSimuladaService;

    @MockBean
    private ConexionCanalService conexionCanalService;

    @BeforeEach
    void modoSimuladoPorDefecto() {
        when(conexionCanalService.modo()).thenReturn(ModoCanal.SIMULADO);
    }

    @Test
    void muestraElFormularioConLosTiposDeConsulta() throws Exception {
        mockMvc.perform(get("/simulador"))
                .andExpect(status().isOk())
                .andExpect(view().name("simulador"))
                .andExpect(model().attributeExists("formulario", "tipos", "usuario"));
    }

    @Test
    void unCorreoValidoCreaElCasoYLlevaAlDetalle() throws Exception {
        Pqrs creada = new Pqrs();
        creada.setId(1000L);
        when(entradaSimuladaService.registrarCorreoEntrante("Ana Torres", "ana@example.com", "Mi pedido", "Hola",
                List.of())).thenReturn(creada);

        mockMvc.perform(post("/simulador").with(csrf())
                        .param("nombre", "Ana Torres")
                        .param("correo", "ana@example.com")
                        .param("asunto", "Mi pedido")
                        .param("cuerpo", "Hola"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/pqrs/1000"));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void unCorreoConAdjuntosLosEnviaAlServicio() throws Exception {
        Pqrs creada = new Pqrs();
        creada.setId(1001L);
        org.mockito.ArgumentCaptor<List<co.edu.unal.apolo.servicios.ArchivoAdjunto>> captor =
                (org.mockito.ArgumentCaptor) org.mockito.ArgumentCaptor.forClass(List.class);
        when(entradaSimuladaService.registrarCorreoEntrante(any(), any(), any(), any(), captor.capture()))
                .thenReturn(creada);

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/simulador")
                        .file(new org.springframework.mock.web.MockMultipartFile("adjuntos", "foto.jpg",
                                "image/jpeg", new byte[] {1, 2, 3}))
                        .with(csrf())
                        .param("nombre", "Ana Torres")
                        .param("correo", "ana@example.com")
                        .param("asunto", "Mi pedido")
                        .param("cuerpo", "Hola"))
                .andExpect(redirectedUrl("/pqrs/1001"));

        assertThat(captor.getValue()).singleElement()
                .satisfies(a -> assertThat(a.nombre()).isEqualTo("foto.jpg"));
    }

    @Test
    void unFormularioIncompletoVuelveConLosErrores() throws Exception {
        mockMvc.perform(post("/simulador").with(csrf())
                        .param("nombre", "Ana Torres")
                        .param("correo", "no-es-un-correo")
                        .param("asunto", "")
                        .param("cuerpo", "Hola"))
                .andExpect(status().isOk())
                .andExpect(view().name("simulador"))
                .andExpect(model().attributeHasFieldErrors("formulario", "correo", "asunto"));

        verify(entradaSimuladaService, never()).registrarCorreoEntrante(any(), any(), any(), any(), any());
    }

    @Test
    void siElServicioRechazaElCorreoSeMuestraElErrorEnElFormulario() throws Exception {
        when(entradaSimuladaService.registrarCorreoEntrante(any(), any(), any(), any(), any()))
                .thenThrow(new ReglaNegocioException("No se pudo registrar el correo simulado"));

        mockMvc.perform(post("/simulador").with(csrf())
                        .param("nombre", "Ana Torres")
                        .param("correo", "ana@example.com")
                        .param("asunto", "Mi pedido")
                        .param("cuerpo", "Hola"))
                .andExpect(status().isOk())
                .andExpect(view().name("simulador"))
                .andExpect(model().attributeHasErrors("formulario"));
    }

    @Test
    void enModoGmailElFormularioRedirigeALaBandeja() throws Exception {
        when(conexionCanalService.modo()).thenReturn(ModoCanal.GMAIL);

        mockMvc.perform(get("/simulador"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));
    }

    @Test
    void enModoGmailElEnvioRedirigeALaBandejaYNoRegistraNada() throws Exception {
        when(conexionCanalService.modo()).thenReturn(ModoCanal.GMAIL);

        mockMvc.perform(post("/simulador").with(csrf())
                        .param("nombre", "Ana Torres")
                        .param("correo", "ana@example.com")
                        .param("asunto", "Mi pedido")
                        .param("cuerpo", "Hola"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));

        verify(entradaSimuladaService, never()).registrarCorreoEntrante(any(), any(), any(), any());
    }
}
