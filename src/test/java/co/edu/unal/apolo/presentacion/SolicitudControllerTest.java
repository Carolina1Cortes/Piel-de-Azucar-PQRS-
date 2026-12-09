package co.edu.unal.apolo.presentacion;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import co.edu.unal.apolo.dominio.EstadoSolicitud;
import co.edu.unal.apolo.dominio.TipoSolicitud;
import co.edu.unal.apolo.servicios.ReglaNegocioException;
import co.edu.unal.apolo.servicios.SolicitudService;
import co.edu.unal.apolo.servicios.SolicitudVista;

@WebMvcTest(SolicitudController.class)
@WithMockUser(username = "paula@pieldeazucar.co", roles = "ADMIN")
class SolicitudControllerTest {

    private static final String CORREO = "paula@pieldeazucar.co";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private SolicitudService solicitudService;

    private SolicitudVista vista(Long id, TipoSolicitud tipo, EstadoSolicitud estado) {
        return new SolicitudVista(id, tipo, estado, 10L, "PQRS-2026-000010", "Asunto", "Operador Uno",
                "No puedo resolverlo", null, null, null, LocalDateTime.of(2026, 11, 4, 9, 0), null);
    }

    @Test
    void elTableroMuestraLasPendientesYElHistorial() throws Exception {
        when(solicitudService.pendientes()).thenReturn(List.of(
                vista(50L, TipoSolicitud.ESCALAR, EstadoSolicitud.PENDIENTE)));
        when(solicitudService.historial()).thenReturn(List.of(
                vista(50L, TipoSolicitud.ESCALAR, EstadoSolicitud.PENDIENTE),
                vista(49L, TipoSolicitud.DELEGAR, EstadoSolicitud.ACEPTADA)));

        mockMvc.perform(get("/solicitudes"))
                .andExpect(status().isOk())
                .andExpect(view().name("solicitudes"))
                .andExpect(content().string(containsString("Solicitudes de escalar y delegar")))
                .andExpect(content().string(containsString("PQRS-2026-000010")))
                .andExpect(content().string(containsString("No puedo resolverlo")));
    }

    @Test
    void aceptarUnaSolicitudLlamaAlServicioYVuelveAlTablero() throws Exception {
        mockMvc.perform(post("/solicitudes/50/resolver").with(csrf())
                        .param("aceptar", "true")
                        .param("nota", "Lo escalo yo."))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/solicitudes"))
                .andExpect(flash().attribute("mensajeOk", "Solicitud aceptada."));

        verify(solicitudService).resolverSolicitud(50L, CORREO, true, "Lo escalo yo.", null);
    }

    @Test
    void rechazarUnaSolicitudLlamaAlServicioConLaNota() throws Exception {
        mockMvc.perform(post("/solicitudes/50/resolver").with(csrf())
                        .param("aceptar", "false")
                        .param("nota", "No procede."))
                .andExpect(redirectedUrl("/solicitudes"))
                .andExpect(flash().attribute("mensajeOk", "Solicitud rechazada."));

        verify(solicitudService).resolverSolicitud(50L, CORREO, false, "No procede.", null);
    }

    @Test
    void siSeDecideDesdeElCasoVuelveAlCaso() throws Exception {
        mockMvc.perform(post("/solicitudes/50/resolver").with(csrf())
                        .param("aceptar", "true")
                        .param("nota", "Listo.")
                        .param("operadorDestinoId", "5")
                        .param("volverAPqrs", "10"))
                .andExpect(redirectedUrl("/pqrs/10"));

        verify(solicitudService).resolverSolicitud(50L, CORREO, true, "Listo.", 5L);
    }

    @Test
    void siElServicioRechazaLaDecisionSeMuestraElMotivo() throws Exception {
        doThrow(new ReglaNegocioException("La solicitud ya fue resuelta por otra persona"))
                .when(solicitudService).resolverSolicitud(eq(50L), eq(CORREO), eq(true), any(), any());

        mockMvc.perform(post("/solicitudes/50/resolver").with(csrf()).param("aceptar", "true").param("nota", "x"))
                .andExpect(redirectedUrl("/solicitudes"))
                .andExpect(flash().attribute("mensajeError", "La solicitud ya fue resuelta por otra persona"));
    }

    @Test
    void resolverSinTokenCsrfEsRechazado() throws Exception {
        mockMvc.perform(post("/solicitudes/50/resolver").param("aceptar", "true"))
                .andExpect(status().isForbidden());

        verify(solicitudService, never()).resolverSolicitud(any(), any(), anyBoolean(), any(), any());
    }
}
