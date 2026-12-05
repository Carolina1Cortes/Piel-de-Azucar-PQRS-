package co.edu.unal.apolo.servicios;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

import co.edu.unal.apolo.dominio.Cliente;
import co.edu.unal.apolo.dominio.Notificacion;
import co.edu.unal.apolo.dominio.PlantillaRespuesta;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.Rol;
import co.edu.unal.apolo.dominio.TipoNotificacion;
import co.edu.unal.apolo.dominio.Usuario;
import co.edu.unal.apolo.persistencia.NotificacionRepository;
import co.edu.unal.apolo.persistencia.UsuarioRepository;

/** Pruebas de las reglas de notificación (M19, CU-00-HU-04): destinatarios, no notificar a bloqueados y marcado. */
@ExtendWith(MockitoExtension.class)
class NotificacionServiceTest {

    @Mock private NotificacionRepository notificacionRepository;
    @Mock private UsuarioRepository usuarioRepository;

    private NotificacionService servicio;

    @BeforeEach
    void preparar() {
        Clock reloj = Clock.fixed(Instant.parse("2026-11-04T15:00:00Z"), ZoneId.of("UTC"));
        servicio = new NotificacionService(notificacionRepository, usuarioRepository, reloj);
        org.mockito.Mockito.lenient().when(notificacionRepository.save(any(Notificacion.class)))
                .thenAnswer(i -> i.getArgument(0));
    }

    private Usuario usuario(Long id, Rol rol, boolean bloqueado) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setNombre("Usuario " + id);
        u.setCorreo("u" + id + "@pieldeazucar.co");
        u.setRol(rol);
        u.setBloqueado(bloqueado);
        return u;
    }

    private Pqrs pqrs(Long id, String radicado, Usuario responsable) {
        Pqrs pqrs = new Pqrs();
        pqrs.setId(id);
        pqrs.setRadicado(radicado);
        pqrs.setResponsable(responsable);
        Cliente cliente = new Cliente();
        cliente.setNombre("Camila Rojas");
        pqrs.setCliente(cliente);
        pqrs.setFechaLimite(LocalDate.of(2026, 11, 20));
        return pqrs;
    }

    private List<Notificacion> guardadas() {
        ArgumentCaptor<Notificacion> captor = ArgumentCaptor.forClass(Notificacion.class);
        verify(notificacionRepository, org.mockito.Mockito.atLeastOnce()).save(captor.capture());
        return captor.getAllValues();
    }

    @Test
    void laPropuestaPendienteNotificaSoloAlResponsableSiLoHay() {
        Usuario responsable = usuario(2L, Rol.OPERADOR, false);
        servicio.notificarAutomatizacionPendiente(pqrs(10L, "PQRS-2026-000010", responsable));

        List<Notificacion> notificaciones = guardadas();
        assertThat(notificaciones).hasSize(1);
        assertThat(notificaciones.get(0).getUsuario()).isSameAs(responsable);
        assertThat(notificaciones.get(0).getTipo()).isEqualTo(TipoNotificacion.AUTOMATIZACION_PENDIENTE);
        assertThat(notificaciones.get(0).getTexto()).contains("PQRS-2026-000010");
        assertThat(notificaciones.get(0).isLeida()).isFalse();
        verifyNoInteractions(usuarioRepository);
    }

    @Test
    void sinResponsableLaPropuestaPendienteNotificaAOperadoresYAdminsActivos() {
        when(usuarioRepository.findByRolInAndBloqueadoFalse(List.of(Rol.OPERADOR, Rol.ADMIN)))
                .thenReturn(List.of(usuario(1L, Rol.ADMIN, false), usuario(2L, Rol.OPERADOR, false)));

        servicio.notificarAutomatizacionPendiente(pqrs(11L, "PQRS-2026-000011", null));

        assertThat(guardadas()).extracting(n -> n.getUsuario().getId()).containsExactlyInAnyOrder(1L, 2L);
    }

    @Test
    void elCasoCriticoNotificaComoLaPropuestaPendiente() {
        Usuario responsable = usuario(2L, Rol.OPERADOR, false);
        servicio.notificarCasoCritico(pqrs(12L, "PQRS-2026-000012", responsable));

        List<Notificacion> notificaciones = guardadas();
        assertThat(notificaciones).hasSize(1);
        assertThat(notificaciones.get(0).getTipo()).isEqualTo(TipoNotificacion.CASO_CRITICO);
    }

    @Test
    void elEscaladoNotificaATodosLosAdminsActivos() {
        when(usuarioRepository.findByRolAndBloqueadoFalse(Rol.ADMIN))
                .thenReturn(List.of(usuario(1L, Rol.ADMIN, false)));

        servicio.notificarCasoEscalado(pqrs(13L, "PQRS-2026-000013", usuario(2L, Rol.OPERADOR, false)));

        List<Notificacion> notificaciones = guardadas();
        assertThat(notificaciones).hasSize(1);
        assertThat(notificaciones.get(0).getUsuario().getId()).isEqualTo(1L);
        assertThat(notificaciones.get(0).getTipo()).isEqualTo(TipoNotificacion.CASO_ESCALADO);
    }

    @Test
    void elDelegadoNotificaAlOperadorQueLoRecibe() {
        Usuario destino = usuario(2L, Rol.OPERADOR, false);
        servicio.notificarCasoDelegado(pqrs(14L, "PQRS-2026-000014", destino), destino);

        List<Notificacion> notificaciones = guardadas();
        assertThat(notificaciones).hasSize(1);
        assertThat(notificaciones.get(0).getUsuario()).isSameAs(destino);
        assertThat(notificaciones.get(0).getTipo()).isEqualTo(TipoNotificacion.CASO_DELEGADO);
    }

    @Test
    void nuncaNotificaAUnUsuarioBloqueado() {
        Usuario bloqueado = usuario(3L, Rol.OPERADOR, true);
        servicio.notificarCasoDelegado(pqrs(15L, "PQRS-2026-000015", bloqueado), bloqueado);

        verify(notificacionRepository, never()).save(any());
    }

    @Test
    void sinResponsableNoCuentaALosOperadoresBloqueados() {
        // El repositorio ya filtra bloqueados; además el servicio no duplica por id.
        when(usuarioRepository.findByRolInAndBloqueadoFalse(List.of(Rol.OPERADOR, Rol.ADMIN)))
                .thenReturn(List.of(usuario(2L, Rol.OPERADOR, false)));

        servicio.notificarAutomatizacionPendiente(pqrs(16L, "PQRS-2026-000016", null));

        assertThat(guardadas()).hasSize(1);
    }

    @Test
    void siElResponsableEstaBloqueadoLaPropuestaVaAlEquipo() {
        Usuario responsableBloqueado = usuario(3L, Rol.OPERADOR, true);
        when(usuarioRepository.findByRolInAndBloqueadoFalse(List.of(Rol.OPERADOR, Rol.ADMIN)))
                .thenReturn(List.of(usuario(1L, Rol.ADMIN, false)));

        servicio.notificarAutomatizacionPendiente(pqrs(17L, "PQRS-2026-000017", responsableBloqueado));

        assertThat(guardadas()).extracting(n -> n.getUsuario().getId()).containsExactly(1L);
    }

    @Test
    void elPlazoProximoAvisaAlResponsableUnaSolaVezPorCasoYTipo() {
        Usuario responsable = usuario(2L, Rol.OPERADOR, false);
        Pqrs caso = pqrs(18L, "PQRS-2026-000018", responsable);
        when(notificacionRepository.existsByPqrsIdAndTipo(18L, TipoNotificacion.PLAZO_PROXIMO)).thenReturn(false);

        servicio.notificarPlazoProximo(caso, 2);

        List<Notificacion> notificaciones = guardadas();
        assertThat(notificaciones).hasSize(1);
        assertThat(notificaciones.get(0).getUsuario()).isSameAs(responsable);
        assertThat(notificaciones.get(0).getTipo()).isEqualTo(TipoNotificacion.PLAZO_PROXIMO);
        assertThat(notificaciones.get(0).getTexto()).contains("2 día(s) hábil(es)");
    }

    @Test
    void noRepiteLaAlertaDePlazoSiYaExisteUnaDeEseTipoParaElCaso() {
        Pqrs caso = pqrs(19L, "PQRS-2026-000019", usuario(2L, Rol.OPERADOR, false));
        when(notificacionRepository.existsByPqrsIdAndTipo(19L, TipoNotificacion.PLAZO_PROXIMO)).thenReturn(true);

        servicio.notificarPlazoProximo(caso, 1);

        verify(notificacionRepository, never()).save(any());
    }

    @Test
    void elCasoVencidoSinResponsableAvisaALosAdminsActivosUnaSolaVez() {
        Pqrs caso = pqrs(20L, "PQRS-2026-000020", null);
        when(notificacionRepository.existsByPqrsIdAndTipo(20L, TipoNotificacion.CASO_VENCIDO)).thenReturn(false);
        when(usuarioRepository.findByRolAndBloqueadoFalse(Rol.ADMIN)).thenReturn(List.of(usuario(1L, Rol.ADMIN, false)));

        servicio.notificarCasoVencido(caso);

        List<Notificacion> notificaciones = guardadas();
        assertThat(notificaciones).hasSize(1);
        assertThat(notificaciones.get(0).getUsuario().getId()).isEqualTo(1L);
        assertThat(notificaciones.get(0).getTipo()).isEqualTo(TipoNotificacion.CASO_VENCIDO);
    }

    @Test
    void listaYCuentaLasNoLeidasDelUsuario() {
        servicio.listar(2L);
        servicio.contarNoLeidas(2L);
        verify(notificacionRepository).findByUsuarioIdOrderByCreadaEnDesc(2L);
        verify(notificacionRepository).countByUsuarioIdAndLeidaFalse(2L);
    }

    @Test
    void marcarLeidaSoloAfectaLaDeSuDestinatario() {
        Usuario dueno = usuario(2L, Rol.OPERADOR, false);
        Notificacion propia = new Notificacion();
        propia.setUsuario(dueno);
        when(notificacionRepository.findById(5L)).thenReturn(java.util.Optional.of(propia));

        servicio.marcarLeida(5L, 2L);

        assertThat(propia.isLeida()).isTrue();
        assertThat(propia.getLeidaEn()).isEqualTo(LocalDateTime.of(2026, 11, 4, 15, 0));
    }

    @Test
    void marcarLeidaNoAfectaLaDeOtroUsuario() {
        Notificacion ajena = new Notificacion();
        ajena.setUsuario(usuario(2L, Rol.OPERADOR, false));
        when(notificacionRepository.findById(6L)).thenReturn(java.util.Optional.of(ajena));

        servicio.marcarLeida(6L, 99L);

        assertThat(ajena.isLeida()).isFalse();
        verify(notificacionRepository, never()).save(any());
    }

    @Test
    void resolverLasDelCasoMarcaLeidasLasPendientesDeEseCaso() {
        Notificacion una = new Notificacion();
        Notificacion otra = new Notificacion();
        when(notificacionRepository.findByPqrsIdAndLeidaFalse(10L)).thenReturn(List.of(una, otra));

        servicio.resolverLasDelCaso(10L);

        assertThat(una.isLeida()).isTrue();
        assertThat(otra.isLeida()).isTrue();
    }

    @Test
    void personalizarReemplazaLasVariablesDeLaPlantilla() {
        PlantillaRespuesta plantilla = new PlantillaRespuesta();
        plantilla.setCuerpo("Hola {nombre}, tu caso {radicado} se atenderá antes del {fecha_limite}.");
        Pqrs pqrs = pqrs(10L, "PQRS-2026-000010", null);

        String texto = servicio.personalizar(plantilla.getCuerpo(), pqrs);

        assertThat(texto).isEqualTo("Hola Camila Rojas, tu caso PQRS-2026-000010 se atenderá antes del 20/11/2026.");
    }

    // ---------- solicitudes de escalar y delegar (M19b, CU-04-HU-03 y HU-04)

    @Test
    void laSolicitudDeEscalamientoNotificaATodosLosAdminsActivos() {
        when(usuarioRepository.findByRolAndBloqueadoFalse(Rol.ADMIN))
                .thenReturn(List.of(usuario(1L, Rol.ADMIN, false)));
        Usuario solicitante = usuario(2L, Rol.OPERADOR, false);

        servicio.notificarSolicitudEscalamiento(pqrs(15L, "PQRS-2026-000015", solicitante), solicitante);

        List<Notificacion> notificaciones = guardadas();
        assertThat(notificaciones).hasSize(1);
        assertThat(notificaciones.get(0).getUsuario().getId()).isEqualTo(1L);
        assertThat(notificaciones.get(0).getTipo()).isEqualTo(TipoNotificacion.SOLICITUD_ESCALAMIENTO);
        assertThat(notificaciones.get(0).getTexto()).contains("PQRS-2026-000015");
    }

    @Test
    void laSolicitudDeDelegacionNotificaATodosLosAdminsActivos() {
        when(usuarioRepository.findByRolAndBloqueadoFalse(Rol.ADMIN))
                .thenReturn(List.of(usuario(1L, Rol.ADMIN, false)));
        Usuario solicitante = usuario(2L, Rol.OPERADOR, false);

        servicio.notificarSolicitudDelegacion(pqrs(16L, "PQRS-2026-000016", solicitante), solicitante);

        List<Notificacion> notificaciones = guardadas();
        assertThat(notificaciones).hasSize(1);
        assertThat(notificaciones.get(0).getTipo()).isEqualTo(TipoNotificacion.SOLICITUD_DELEGACION);
    }

    @Test
    void laSolicitudResueltaNotificaAlSolicitante() {
        Usuario solicitante = usuario(2L, Rol.OPERADOR, false);

        servicio.notificarSolicitudResuelta(pqrs(17L, "PQRS-2026-000017", solicitante), solicitante, true);

        List<Notificacion> notificaciones = guardadas();
        assertThat(notificaciones).hasSize(1);
        assertThat(notificaciones.get(0).getUsuario()).isSameAs(solicitante);
        assertThat(notificaciones.get(0).getTipo()).isEqualTo(TipoNotificacion.SOLICITUD_RESUELTA);
        assertThat(notificaciones.get(0).getTexto()).contains("aceptada");
    }

    @Test
    void laSolicitudRechazadaAvisaQueFueRechazada() {
        Usuario solicitante = usuario(2L, Rol.OPERADOR, false);

        servicio.notificarSolicitudResuelta(pqrs(18L, "PQRS-2026-000018", solicitante), solicitante, false);

        assertThat(guardadas().get(0).getTexto()).contains("rechazada");
    }

    @Test
    void noNotificaLaResolucionAUnSolicitanteBloqueado() {
        Usuario bloqueado = usuario(2L, Rol.OPERADOR, true);

        servicio.notificarSolicitudResuelta(pqrs(19L, "PQRS-2026-000019", bloqueado), bloqueado, true);

        verify(notificacionRepository, never()).save(any());
    }
}
