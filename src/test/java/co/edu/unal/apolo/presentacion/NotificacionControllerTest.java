package co.edu.unal.apolo.presentacion;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import co.edu.unal.apolo.dominio.Notificacion;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.Rol;
import co.edu.unal.apolo.dominio.TipoNotificacion;
import co.edu.unal.apolo.dominio.Usuario;
import co.edu.unal.apolo.persistencia.UsuarioRepository;
import co.edu.unal.apolo.servicios.NotificacionService;

/**
 * Pruebas del controlador de la campana (M20, CU-00-HU-04). Cada persona solo ve las suyas: el controlador
 * resuelve el usuario por su correo y pasa su id al servicio.
 */
@WebMvcTest(NotificacionController.class)
@Import(NotificacionControllerTest.RelojFijo.class)
@WithMockUser(username = "operador1@pieldeazucar.co")
class NotificacionControllerTest {

    @TestConfiguration
    static class RelojFijo {
        @Bean
        Clock reloj() {
            return Clock.fixed(Instant.parse("2026-11-04T15:00:00Z"), ZoneId.of("UTC"));
        }
    }

    @Autowired private MockMvc mockMvc;

    @MockBean private NotificacionService notificacionService;
    @MockBean private UsuarioRepository usuarioRepository;

    private Usuario operador() {
        Usuario u = new Usuario();
        u.setId(2L);
        u.setNombre("Operador Uno");
        u.setCorreo("operador1@pieldeazucar.co");
        u.setRol(Rol.OPERADOR);
        return u;
    }

    private Notificacion notificacion(Long id, Long pqrsId, boolean leida) {
        Notificacion n = new Notificacion();
        n.setId(id);
        n.setTipo(TipoNotificacion.AUTOMATIZACION_PENDIENTE);
        n.setTexto("Nuevo caso automatizable PQRS-2026-00000" + id);
        if (pqrsId != null) {
            Pqrs pqrs = new Pqrs();
            pqrs.setId(pqrsId);
            n.setPqrs(pqrs);
        }
        n.setCreadaEn(LocalDateTime.of(2026, 11, 4, 14, 55));
        n.setLeida(leida);
        return n;
    }

    @Test
    void elHistorialMuestraLasNotificacionesDelUsuario() throws Exception {
        when(usuarioRepository.findByCorreo("operador1@pieldeazucar.co")).thenReturn(Optional.of(operador()));
        when(notificacionService.listar(2L)).thenReturn(List.of(notificacion(9L, 9L, false)));

        mockMvc.perform(get("/notificaciones"))
                .andExpect(status().isOk())
                .andExpect(view().name("notificaciones"))
                .andExpect(content().string(containsString("Nuevo caso automatizable PQRS-2026-000009")))
                .andExpect(content().string(containsString("hace 5 min")));

        verify(notificacionService, org.mockito.Mockito.atLeastOnce()).listar(2L);
    }

    @Test
    void elResumenDevuelveJsonConElContadorYLasUltimas() throws Exception {
        when(usuarioRepository.findByCorreo("operador1@pieldeazucar.co")).thenReturn(Optional.of(operador()));
        when(notificacionService.contarNoLeidas(2L)).thenReturn(2L);
        when(notificacionService.listar(2L)).thenReturn(List.of(notificacion(9L, 9L, false)));

        mockMvc.perform(get("/notificaciones/resumen"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.noLeidas").value(2))
                .andExpect(jsonPath("$.notificaciones[0].id").value(9))
                .andExpect(jsonPath("$.notificaciones[0].pqrsId").value(9))
                .andExpect(jsonPath("$.notificaciones[0].leida").value(false));
    }

    @Test
    void marcarLeidaUsaElIdDelUsuarioAutenticadoYLlevaAlCaso() throws Exception {
        when(usuarioRepository.findByCorreo("operador1@pieldeazucar.co")).thenReturn(Optional.of(operador()));

        mockMvc.perform(post("/notificaciones/5/leer").with(csrf()).param("pqrsId", "9"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/pqrs/9"));

        verify(notificacionService).marcarLeida(5L, 2L);
    }

    @Test
    void marcarLeidaSinCasoVuelveAlHistorial() throws Exception {
        when(usuarioRepository.findByCorreo("operador1@pieldeazucar.co")).thenReturn(Optional.of(operador()));

        mockMvc.perform(post("/notificaciones/5/leer").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/notificaciones"));

        verify(notificacionService).marcarLeida(5L, 2L);
    }

    @Test
    void marcarTodasLeidasUsaElIdDelUsuarioAutenticado() throws Exception {
        when(usuarioRepository.findByCorreo("operador1@pieldeazucar.co")).thenReturn(Optional.of(operador()));

        mockMvc.perform(post("/notificaciones/leer-todas").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/notificaciones"));

        verify(notificacionService).marcarTodasLeidas(2L);
    }

    @Test
    void elPostSinTokenCsrfEsRechazado() throws Exception {
        when(usuarioRepository.findByCorreo("operador1@pieldeazucar.co")).thenReturn(Optional.of(operador()));

        mockMvc.perform(post("/notificaciones/leer-todas"))
                .andExpect(status().isForbidden());

        verify(notificacionService, org.mockito.Mockito.never()).marcarTodasLeidas(eq(2L));
    }
}
