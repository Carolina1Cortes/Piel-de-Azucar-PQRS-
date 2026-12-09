package co.edu.unal.apolo.presentacion;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import co.edu.unal.apolo.integracion.ModoCanal;
import co.edu.unal.apolo.servicios.ConexionCanalService;
import co.edu.unal.apolo.servicios.FiltroPqrs;
import co.edu.unal.apolo.servicios.PqrsService;
import co.edu.unal.apolo.servicios.ResumenPqrs;

/**
 * Enlace "Simular correo" de la barra superior (M18b, CU-01-HU-06). Se renderiza a través de la bandeja
 * ({@link InicioController} incluye el fragmento {@code cabecera}); el modo del canal lo aporta
 * {@link ContextoBarraSuperior} a partir de {@link ConexionCanalService}. Debe aparecer en modo simulado y
 * desaparecer cuando Gmail está conectado.
 */
@WebMvcTest(InicioController.class)
@WithMockUser(username = "operador1@pieldeazucar.co")
class EnlaceSimuladorBarraTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private PqrsService pqrsService;

    @MockBean
    private ConexionCanalService conexionCanalService;

    private Page<ResumenPqrs> paginaVacia() {
        return new PageImpl<>(List.of(), PageRequest.of(0, 20), 0);
    }

    @Test
    void enModoSimuladoLaBarraMuestraElEnlaceAlSimulador() throws Exception {
        when(pqrsService.buscar(any(FiltroPqrs.class), anyString(), anyInt())).thenReturn(paginaVacia());
        when(conexionCanalService.modo()).thenReturn(ModoCanal.SIMULADO);
        when(conexionCanalService.cuenta()).thenReturn("");

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Simular correo")))
                .andExpect(content().string(containsString("/simulador")));
    }

    @Test
    void conGmailConectadoLaBarraNoMuestraElEnlaceAlSimulador() throws Exception {
        when(pqrsService.buscar(any(FiltroPqrs.class), anyString(), anyInt())).thenReturn(paginaVacia());
        when(conexionCanalService.modo()).thenReturn(ModoCanal.GMAIL);
        when(conexionCanalService.cuenta()).thenReturn("cuenta@gmail.com");

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Simular correo"))))
                .andExpect(content().string(not(containsString("href=\"/simulador\""))));
    }
}
