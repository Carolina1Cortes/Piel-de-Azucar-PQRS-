package co.edu.unal.apolo.presentacion;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import co.edu.unal.apolo.dominio.Rol;
import co.edu.unal.apolo.dominio.Usuario;
import co.edu.unal.apolo.servicios.OperadorService;
import co.edu.unal.apolo.servicios.ReglaNegocioException;

@WebMvcTest(OperadorController.class)
@WithMockUser(username = "paula@pieldeazucar.co", roles = "ADMIN")
class OperadorControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private OperadorService operadorService;

    @Test
    void elListadoMuestraLaVistaDeOperadores() throws Exception {
        mockMvc.perform(get("/operadores"))
                .andExpect(status().isOk())
                .andExpect(view().name("operadores"))
                .andExpect(model().attributeExists("operadores"));

        verify(operadorService).listar();
    }

    @Test
    void unUsuarioValidoSeCreaYVuelveALaLista() throws Exception {
        when(operadorService.crear(any(), any(), any(), any())).thenReturn(usuario(10L));

        mockMvc.perform(post("/operadores").with(csrf())
                        .param("nombre", "Ana López")
                        .param("correo", "ana@pieldeazucar.co")
                        .param("rol", "OPERADOR")
                        .param("contrasena", "clave1234"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/operadores"))
                .andExpect(flash().attributeExists("mensajeOk"));

        verify(operadorService).crear("Ana López", "ana@pieldeazucar.co", Rol.OPERADOR, "clave1234");
    }

    @Test
    void unFormularioIncompletoVuelveConLosErrores() throws Exception {
        mockMvc.perform(post("/operadores").with(csrf())
                        .param("nombre", "")
                        .param("correo", "no-es-correo")
                        .param("contrasena", "corta"))
                .andExpect(status().isOk())
                .andExpect(view().name("operador"))
                .andExpect(model().attributeHasFieldErrors("formulario", "nombre", "correo", "rol", "contrasena"));

        verify(operadorService, never()).crear(any(), any(), any(), any());
    }

    @Test
    void siElServicioRechazaElUsuarioSeMuestraElErrorEnElFormulario() throws Exception {
        when(operadorService.crear(any(), any(), any(), any()))
                .thenThrow(new ReglaNegocioException("Ya existe un usuario con ese correo"));

        mockMvc.perform(post("/operadores").with(csrf())
                        .param("nombre", "Ana")
                        .param("correo", "ana@pieldeazucar.co")
                        .param("rol", "OPERADOR")
                        .param("contrasena", "clave1234"))
                .andExpect(status().isOk())
                .andExpect(view().name("operador"))
                .andExpect(model().attributeHasErrors("formulario"));
    }

    @Test
    void bloquearUnUsuarioVuelveALaListaConUnMensaje() throws Exception {
        when(operadorService.bloquear(eq(2L), any())).thenReturn(usuario(2L));

        mockMvc.perform(post("/operadores/2/bloquear").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/operadores"))
                .andExpect(flash().attributeExists("mensajeOk"));

        verify(operadorService).bloquear(2L, "paula@pieldeazucar.co");
    }

    @Test
    void siNoSePuedeBloquearSeMuestraElError() throws Exception {
        when(operadorService.bloquear(eq(2L), any()))
                .thenThrow(new ReglaNegocioException("No puedes bloquear al último Admin activo"));

        mockMvc.perform(post("/operadores/2/bloquear").with(csrf()))
                .andExpect(redirectedUrl("/operadores"))
                .andExpect(flash().attribute("mensajeError", "No puedes bloquear al último Admin activo"));
    }

    @Test
    void desbloquearUnUsuarioVuelveALaListaConUnMensaje() throws Exception {
        when(operadorService.desbloquear(2L)).thenReturn(usuario(2L));

        mockMvc.perform(post("/operadores/2/desbloquear").with(csrf()))
                .andExpect(redirectedUrl("/operadores"))
                .andExpect(flash().attributeExists("mensajeOk"));
    }

    private static Usuario usuario(Long id) {
        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setNombre("Ana López");
        usuario.setCorreo("ana@pieldeazucar.co");
        usuario.setRol(Rol.OPERADOR);
        usuario.setBloqueado(false);
        return usuario;
    }
}
