package co.edu.unal.apolo.seguridad;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

/** S1-03: sin sesión no se entra a ninguna pantalla y un operador bloqueado no puede ingresar. Usa los usuarios semilla. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:apolo-seguridad;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class SeguridadIntegracionTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void sinSesionNoSeAccedeANingunaPantalla() throws Exception {
        for (String ruta : new String[] {"/", "/pqrs/2", "/simulador", "/h2-console"}) {
            mockMvc.perform(get(ruta))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrlPattern("**/login"));
        }
    }

    @Test
    void laPantallaDeLoginEsPublica() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk());
    }

    // El logo del inicio de sesión y el CSS/JS deben servirse sin sesión; si no, el login se ve roto (logo que no carga).
    @Test
    void losRecursosEstaticosDelLoginSeSirvenSinSesion() throws Exception {
        mockMvc.perform(get("/img/logo-blanco.png"))
                .andExpect(status().isOk());
        for (String ruta : new String[] {"/css/apolo.css", "/js/apolo.js"}) {
            mockMvc.perform(get(ruta))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void unOperadorConCredencialesValidasIngresa() throws Exception {
        mockMvc.perform(formLogin("/login").user("operador1@pieldeazucar.co").password("apolo2026"))
                .andExpect(authenticated().withUsername("operador1@pieldeazucar.co"))
                .andExpect(redirectedUrl("/"));
    }

    @Test
    void elAdminIngresaConSuRol() throws Exception {
        mockMvc.perform(formLogin("/login").user("paula@pieldeazucar.co").password("apolo2026"))
                .andExpect(authenticated().withRoles("ADMIN"));
    }

    @Test
    void unOperadorBloqueadoNoPuedeIngresarAunqueLaClaveSeaCorrecta() throws Exception {
        mockMvc.perform(formLogin("/login").user("operador2@pieldeazucar.co").password("apolo2026"))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void unaClaveIncorrectaNoIngresa() throws Exception {
        mockMvc.perform(formLogin("/login").user("operador1@pieldeazucar.co").password("incorrecta"))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void unCorreoQueNoExisteNoIngresa() throws Exception {
        mockMvc.perform(formLogin("/login").user("nadie@pieldeazucar.co").password("apolo2026"))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    @WithMockUser(username = "operador1@pieldeazucar.co", roles = "OPERADOR")
    void unOperadorNoPuedeVerNiModificarLasPlantillas() throws Exception {
        for (String ruta : new String[] {"/plantillas", "/plantillas/nueva", "/plantillas/1"}) {
            mockMvc.perform(get(ruta))
                    .andExpect(status().isForbidden());
        }
        // Con token CSRF válido: el 403 se debe al rol, no a la falta de token.
        // Incluye quitar un adjunto de plantilla (M22c): un Operador tampoco puede.
        for (String ruta : new String[] {"/plantillas", "/plantillas/1", "/plantillas/1/eliminar",
                "/plantillas/1/adjuntos/1000/eliminar"}) {
            mockMvc.perform(post(ruta).with(csrf())
                            .param("nombre", "Plantilla")
                            .param("categoria", "PEDIDOS")
                            .param("asunto", "Asunto")
                            .param("cuerpo", "Hola {nombre}"))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    @WithMockUser(username = "paula@pieldeazucar.co", roles = "ADMIN")
    void elLiderDeServicioAdministraLasPlantillas() throws Exception {
        mockMvc.perform(get("/plantillas"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "operador1@pieldeazucar.co", roles = "OPERADOR")
    void unOperadorNoPuedeVerNiModificarLosOperadores() throws Exception {
        for (String ruta : new String[] {"/operadores", "/operadores/nuevo", "/operadores/1"}) {
            mockMvc.perform(get(ruta))
                    .andExpect(status().isForbidden());
        }
        // Con token CSRF válido: el 403 se debe al rol, no a la falta de token.
        for (String ruta : new String[] {"/operadores", "/operadores/1", "/operadores/1/bloquear",
                "/operadores/1/desbloquear"}) {
            mockMvc.perform(post(ruta).with(csrf())
                            .param("nombre", "Ana")
                            .param("correo", "ana@pieldeazucar.co")
                            .param("rol", "OPERADOR")
                            .param("contrasena", "clave1234"))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    @WithMockUser(username = "paula@pieldeazucar.co", roles = "ADMIN")
    void elAdminAdministraLosOperadores() throws Exception {
        mockMvc.perform(get("/operadores"))
                .andExpect(status().isOk());
    }

    // M22b (CU-04): el tablero de solicitudes y la decisión (aceptar/rechazar) son solo del Admin.
    @Test
    @WithMockUser(username = "operador1@pieldeazucar.co", roles = "OPERADOR")
    void unOperadorNoPuedeEntrarAlTableroDeSolicitudesNiDecidir() throws Exception {
        mockMvc.perform(get("/solicitudes"))
                .andExpect(status().isForbidden());
        // Con token CSRF válido: el 403 se debe al rol, no a la falta de token.
        mockMvc.perform(post("/solicitudes/1/resolver").with(csrf())
                        .param("aceptar", "true")
                        .param("nota", "x"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "paula@pieldeazucar.co", roles = "ADMIN")
    void elAdminEntraAlTableroDeSolicitudes() throws Exception {
        mockMvc.perform(get("/solicitudes"))
                .andExpect(status().isOk());
    }
}
