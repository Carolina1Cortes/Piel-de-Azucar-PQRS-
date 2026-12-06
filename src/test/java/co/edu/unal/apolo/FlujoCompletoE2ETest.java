package co.edu.unal.apolo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.support.TransactionTemplate;

import co.edu.unal.apolo.dominio.EstadoPqrs;
import co.edu.unal.apolo.dominio.EstadoSolicitud;
import co.edu.unal.apolo.dominio.Notificacion;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.Rol;
import co.edu.unal.apolo.dominio.SolicitudCaso;
import co.edu.unal.apolo.dominio.Usuario;
import co.edu.unal.apolo.persistencia.MensajeRepository;
import co.edu.unal.apolo.persistencia.NotificacionRepository;
import co.edu.unal.apolo.persistencia.PqrsRepository;
import co.edu.unal.apolo.persistencia.SolicitudRepository;
import co.edu.unal.apolo.persistencia.UsuarioRepository;

/**
 * Prueba de extremo a extremo (M26, CU-00-HU-06). Levanta la aplicación completa con el contexto real (login,
 * capas, seguridad, H2 en memoria propia y canal simulado), sin navegador ni internet, y recorre el flujo
 * principal de una PQRS, las reglas de autoprotección del Admin y la seguridad por rol. Tres pruebas
 * independientes (no dependen del orden). Como {@code open-in-view=false}, las relaciones perezosas se leen
 * dentro de un {@link TransactionTemplate}.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:apolo-e2e;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class FlujoCompletoE2ETest {

    private static final String CLAVE = "apolo2026";
    private static final String ADMIN = "paula@pieldeazucar.co";
    private static final String OPERADOR_1 = "operador1@pieldeazucar.co";

    private final RequestPostProcessor admin = user(ADMIN).roles("ADMIN");
    private final RequestPostProcessor operador1 = user(OPERADOR_1).roles("OPERADOR");

    @Autowired private MockMvc mockMvc;
    @Autowired private PqrsRepository pqrsRepository;
    @Autowired private MensajeRepository mensajeRepository;
    @Autowired private NotificacionRepository notificacionRepository;
    @Autowired private SolicitudRepository solicitudRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private TransactionTemplate tx;

    // ---------------------------------------------------------------------
    // (1) Ciclo completo de una PQRS automatizable
    // ---------------------------------------------------------------------

    @Test
    void cicloCompletoDeUnaPqrsAutomatizable() throws Exception {
        // ---- Un correo simulado crea un caso de tipo 11 (PRODUCTOS_USO, AUTOMATICA) con propuesta pendiente.
        String ruta = simularCorreo(operador1, "Laura Gómez", "laura.gomez@example.com",
                "¿Cómo aplico el tónico Rice Glow?", "Quisiera saber cuántas veces al día lo uso.");
        Long id = idDeRuta(ruta);

        Pqrs creada = pqrsRepository.findById(id).orElseThrow();
        assertThat(creada.getEstado()).isEqualTo(EstadoPqrs.PENDIENTE);
        assertThat(creada.getAutomatizacionEstado())
                .isEqualTo(co.edu.unal.apolo.dominio.EstadoAutomatizacion.PENDIENTE);
        // Lección (a): un caso nuevo ya trae el ENTRANTE y el acuse de recibo SALIENTE con el radicado.
        assertThat(mensajeRepository.findByPqrsIdOrderByFechaAsc(id))
                .extracting(m -> m.getDireccion().name()).containsExactly("ENTRANTE", "SALIENTE");

        // ---- La bandeja (Admin) muestra el caso; se comprueba por el enlace de su fila, no por el texto (lección b).
        // Se filtra para que el caso recién creado quede en la primera página (el orden por defecto, "vence",
        // deja los casos nuevos al final por su fecha límite lejana).
        mockMvc.perform(get("/").param("categoria", "PRODUCTOS_USO").param("estado", "PENDIENTE").with(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/pqrs/" + id + "\"")));

        // ---- Filtros: excluyente (estado RESUELTA no trae el caso) e incluyente (PENDIENTE + AUTOMATICA sí).
        mockMvc.perform(get("/").param("categoria", "PRODUCTOS_USO").param("estado", "RESUELTA").with(admin))
                .andExpect(content().string(not(containsString("href=\"/pqrs/" + id + "\""))));
        mockMvc.perform(get("/").param("categoria", "PRODUCTOS_USO").param("estado", "PENDIENTE")
                        .param("automatizacion", "AUTOMATICA").with(admin))
                .andExpect(content().string(containsString("href=\"/pqrs/" + id + "\"")));

        // ---- Hay notificación de automatización pendiente para el operador y para el Admin (sin responsable aún).
        assertThat(notificacionesDe(OPERADOR_1)).anyMatch(n -> n.getPqrs() != null
                && n.getPqrs().getId().equals(id)
                && n.getTipo() == co.edu.unal.apolo.dominio.TipoNotificacion.AUTOMATIZACION_PENDIENTE);
        Notificacion delOperador = notificacionesDe(OPERADOR_1).stream()
                .filter(n -> n.getPqrs() != null && n.getPqrs().getId().equals(id))
                .findFirst().orElseThrow();
        assertThat(delOperador.isLeida()).isFalse();

        // ---- Abrir la notificación la marca leída y lleva al caso.
        mockMvc.perform(post("/notificaciones/" + delOperador.getId() + "/leer").with(operador1).with(csrf())
                        .param("pqrsId", String.valueOf(id)))
                .andExpect(redirectedUrl("/pqrs/" + id));
        assertThat(notificacionRepository.findById(delOperador.getId()).orElseThrow().isLeida()).isTrue();

        // ---- Confirmar la automatización: envía la respuesta, deja el caso EN_ATENCION a nombre de operador1.
        mockMvc.perform(post("/pqrs/" + id + "/automatizacion/confirmar").with(operador1).with(csrf()))
                .andExpect(redirectedUrl("/pqrs/" + id))
                .andExpect(flash().attributeExists("mensajeOk"));

        Pqrs confirmada = pqrsRepository.findById(id).orElseThrow();
        assertThat(confirmada.getEstado()).isEqualTo(EstadoPqrs.EN_ATENCION);
        assertThat(confirmada.getAutomatizacionEstado())
                .isEqualTo(co.edu.unal.apolo.dominio.EstadoAutomatizacion.CONFIRMADA);
        assertThat(responsableDe(id)).isEqualTo(OPERADOR_1);
        // Lección (a): tras confirmar son tres mensajes y la respuesta confirmada es el último (SALIENTE).
        assertThat(mensajeRepository.findByPqrsIdOrderByFechaAsc(id))
                .extracting(m -> m.getDireccion().name()).containsExactly("ENTRANTE", "SALIENTE", "SALIENTE");
        // Las notificaciones pendientes del caso quedan leídas para todos.
        assertThat(notificacionRepository.findByPqrsIdAndLeidaFalse(id)).isEmpty();

        // ---- El Operador no puede escalar directo: debe solicitar.
        mockMvc.perform(post("/pqrs/" + id + "/escalar").with(operador1).with(csrf()).param("nota", "Supera lo mío"))
                .andExpect(redirectedUrl("/pqrs/" + id))
                .andExpect(flash().attributeExists("mensajeError"));
        assertThat(pqrsRepository.findById(id).orElseThrow().getEstado()).isEqualTo(EstadoPqrs.EN_ATENCION);

        mockMvc.perform(post("/pqrs/" + id + "/solicitar/escalar").with(operador1).with(csrf())
                        .param("motivo", "Necesita a un Admin"))
                .andExpect(redirectedUrl("/pqrs/" + id))
                .andExpect(flash().attributeExists("mensajeOk"));

        // ---- El Admin acepta la solicitud de escalamiento: el caso pasa a ESCALADA.
        SolicitudCaso solicitud = solicitudRepository
                .findByEstadoOrderByCreadaEnDesc(EstadoSolicitud.PENDIENTE).stream()
                .filter(s -> s.getPqrs().getId().equals(id))
                .findFirst().orElseThrow();
        mockMvc.perform(post("/solicitudes/" + solicitud.getId() + "/resolver").with(admin).with(csrf())
                        .param("aceptar", "true").param("nota", "Lo tomo desde administración."))
                .andExpect(redirectedUrl("/solicitudes"));
        assertThat(pqrsRepository.findById(id).orElseThrow().getEstado()).isEqualTo(EstadoPqrs.ESCALADA);

        // ---- El Admin crea un operador nuevo y delega el caso en él (DELEGADA).
        mockMvc.perform(post("/operadores").with(admin).with(csrf())
                        .param("nombre", "Operador E2E")
                        .param("correo", "operador.e2e@pieldeazucar.co")
                        .param("rol", "OPERADOR")
                        .param("contrasena", "clave1234"))
                .andExpect(redirectedUrl("/operadores"))
                .andExpect(flash().attributeExists("mensajeOk"));
        Usuario nuevo = usuarioRepository.findByCorreo("operador.e2e@pieldeazucar.co").orElseThrow();

        mockMvc.perform(post("/pqrs/" + id + "/delegar").with(admin).with(csrf())
                        .param("operadorDestinoId", String.valueOf(nuevo.getId())))
                .andExpect(redirectedUrl("/pqrs/" + id))
                .andExpect(flash().attributeExists("mensajeOk"));
        assertThat(pqrsRepository.findById(id).orElseThrow().getEstado()).isEqualTo(EstadoPqrs.DELEGADA);
        assertThat(responsableDe(id)).isEqualTo("operador.e2e@pieldeazucar.co");

        // ---- Bandeja por rol: el nuevo operador ve el caso; operador1 (ya no responsable) no lo ve y recibe 404.
        // Se filtra por estado DELEGADA para aislar el caso en la primera página.
        RequestPostProcessor operadorNuevo = user("operador.e2e@pieldeazucar.co").roles("OPERADOR");
        mockMvc.perform(get("/").param("estado", "DELEGADA").with(operadorNuevo))
                .andExpect(content().string(containsString("href=\"/pqrs/" + id + "\"")));
        mockMvc.perform(get("/").param("estado", "DELEGADA").with(operador1))
                .andExpect(content().string(not(containsString("href=\"/pqrs/" + id + "\""))));
        mockMvc.perform(get("/pqrs/" + id).with(operador1))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/").param("estado", "DELEGADA").with(admin))
                .andExpect(content().string(containsString("href=\"/pqrs/" + id + "\"")));

        // ---- El nuevo operador resuelve con categoría y nota: RESUELTA con fecha.
        mockMvc.perform(post("/pqrs/" + id + "/resolver").with(operadorNuevo).with(csrf())
                        .param("categoria", "INFORMACION_BRINDADA")
                        .param("nota", "Se explicó el modo de uso."))
                .andExpect(redirectedUrl("/pqrs/" + id))
                .andExpect(flash().attributeExists("mensajeOk"));
        Pqrs resuelta = pqrsRepository.findById(id).orElseThrow();
        assertThat(resuelta.getEstado()).isEqualTo(EstadoPqrs.RESUELTA);
        assertThat(resuelta.getFechaResolucion()).isNotNull();

        // ---- Un caso resuelto ya no admite respuestas.
        mockMvc.perform(post("/pqrs/" + id + "/responder").with(operadorNuevo).with(csrf()).param("cuerpo", "Hola"))
                .andExpect(flash().attribute("mensajeError", "El caso ya fue resuelto"));
    }

    // ---------------------------------------------------------------------
    // (2) El Admin no puede cambiarse el rol ni bloquearse
    // ---------------------------------------------------------------------

    @Test
    void elAdminNoPuedeQuitarseElAccesoYSiempreQuedaUnAdminActivo() throws Exception {
        Usuario paula = usuarioRepository.findByCorreo(ADMIN).orElseThrow();
        long adminsActivosAntes = usuarioRepository.countByRolAndBloqueadoFalse(Rol.ADMIN);

        // No puede cambiarse el rol a Operador.
        mockMvc.perform(post("/operadores/" + paula.getId()).with(admin).with(csrf())
                        .param("nombre", "Paula Andrea Mesa González")
                        .param("rol", "OPERADOR"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No puedes cambiar tu propio rol")));
        assertThat(usuarioRepository.findById(paula.getId()).orElseThrow().getRol()).isEqualTo(Rol.ADMIN);

        // No puede bloquearse a sí mismo.
        mockMvc.perform(post("/operadores/" + paula.getId() + "/bloquear").with(admin).with(csrf()))
                .andExpect(redirectedUrl("/operadores"))
                .andExpect(flash().attribute("mensajeError", "No puedes bloquear tu propio usuario"));
        assertThat(usuarioRepository.findById(paula.getId()).orElseThrow().isBloqueado()).isFalse();

        // El sistema conserva al menos un Admin activo.
        assertThat(usuarioRepository.countByRolAndBloqueadoFalse(Rol.ADMIN)).isEqualTo(adminsActivosAntes);
        assertThat(usuarioRepository.countByRolAndBloqueadoFalse(Rol.ADMIN)).isGreaterThanOrEqualTo(1);
    }

    // ---------------------------------------------------------------------
    // (3) Seguridad
    // ---------------------------------------------------------------------

    @Test
    void laSeguridadPorRolYLosRecursosPublicosFuncionan() throws Exception {
        // Sin sesión, todo lleva al login.
        for (String r : new String[] {"/", "/pqrs/1", "/operadores", "/plantillas", "/solicitudes"}) {
            mockMvc.perform(get(r))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrlPattern("**/login"));
        }

        // Un Operador recibe 403 en los módulos de Admin.
        for (String r : new String[] {"/operadores", "/plantillas", "/solicitudes"}) {
            mockMvc.perform(get(r).with(operador1))
                    .andExpect(status().isForbidden());
        }

        // Una cuenta bloqueada no inicia sesión (operador2 viene bloqueado en data.sql).
        mockMvc.perform(formLogin("/login").user("operador2@pieldeazucar.co").password(CLAVE))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/login?error"));

        // Los recursos estáticos del login se sirven sin sesión (si no, el logo no carga).
        for (String r : new String[] {"/login", "/css/apolo.css", "/js/apolo.js", "/img/logo-blanco.png"}) {
            mockMvc.perform(get(r)).andExpect(status().isOk());
        }
    }

    // ---------------------------------------------------------------------
    // Ayudas
    // ---------------------------------------------------------------------

    /** Deposita un correo por el simulador y devuelve la ruta del caso creado (redirección /pqrs/{id}). */
    private String simularCorreo(RequestPostProcessor quien, String nombre, String correo, String asunto,
                                 String cuerpo) throws Exception {
        MvcResult creada = mockMvc.perform(post("/simulador").with(quien).with(csrf())
                        .param("nombre", nombre)
                        .param("correo", correo)
                        .param("asunto", asunto)
                        .param("cuerpo", cuerpo))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/pqrs/*"))
                .andReturn();
        return creada.getResponse().getRedirectedUrl();
    }

    private Long idDeRuta(String ruta) {
        return Long.valueOf(ruta.substring(ruta.lastIndexOf('/') + 1));
    }

    /** Notificaciones de un usuario; se leen dentro de la transacción por open-in-view=false. */
    private List<Notificacion> notificacionesDe(String correo) {
        return tx.execute(estado -> {
            Usuario u = usuarioRepository.findByCorreo(correo).orElseThrow();
            List<Notificacion> lista = notificacionRepository.findByUsuarioIdOrderByCreadaEnDesc(u.getId());
            lista.forEach(n -> {
                if (n.getPqrs() != null) {
                    n.getPqrs().getId(); // inicializa la relación perezosa dentro de la transacción
                }
            });
            return lista;
        });
    }

    /** Correo del responsable de un caso, leído dentro de la transacción (relación perezosa). */
    private String responsableDe(Long pqrsId) {
        return tx.execute(estado -> {
            Pqrs p = pqrsRepository.findById(pqrsId).orElseThrow();
            return p.getResponsable() == null ? null : p.getResponsable().getCorreo();
        });
    }
}
