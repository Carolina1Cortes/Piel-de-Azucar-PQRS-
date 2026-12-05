package co.edu.unal.apolo.presentacion;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import co.edu.unal.apolo.seguridad.SeguridadConfig;
import co.edu.unal.apolo.seguridad.UsuarioDetallesService;

/**
 * Pruebas de la pantalla de login rediseñada (M17, CU-00-HU-03): fondo rosa y logo blanco sobre la tarjeta.
 * Importa {@link SeguridadConfig} para que {@code /login} use el {@link LoginController} y la plantilla propia en
 * vez de la página por defecto de Spring Security. El @ControllerAdvice de la barra superior tolera que sus beans
 * no estén en este corte, así que no hay que declararlos.
 */
@WebMvcTest(LoginController.class)
@Import(SeguridadConfig.class)
@WithMockUser(username = "operador1@pieldeazucar.co")
class LoginControllerTest {

    // SeguridadConfig arma la autenticación con este servicio; en este corte basta con un doble.
    @MockBean private UsuarioDetallesService usuarioDetallesService;

    @Autowired private MockMvc mockMvc;

    @Test
    void laPantallaDeLoginUsaElFondoRosaYElLogoBlanco() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("pagina-login")))
                .andExpect(content().string(containsString("/img/logo-blanco.png")))
                .andExpect(content().string(containsString("Ingresar")));
    }
}
