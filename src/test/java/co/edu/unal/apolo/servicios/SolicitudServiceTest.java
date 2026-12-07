package co.edu.unal.apolo.servicios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import co.edu.unal.apolo.dominio.EstadoPqrs;
import co.edu.unal.apolo.dominio.EstadoSolicitud;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.Prioridad;
import co.edu.unal.apolo.dominio.Rol;
import co.edu.unal.apolo.dominio.SolicitudCaso;
import co.edu.unal.apolo.dominio.TipoAccion;
import co.edu.unal.apolo.dominio.TipoSolicitud;
import co.edu.unal.apolo.dominio.Usuario;
import co.edu.unal.apolo.persistencia.PqrsRepository;
import co.edu.unal.apolo.persistencia.SolicitudRepository;
import co.edu.unal.apolo.persistencia.UsuarioRepository;

/**
 * Reglas de las solicitudes de escalar y delegar (M19b, CU-04-HU-03 y HU-04): el Operador solicita con un motivo
 * obligatorio sobre casos que ve, una sola pendiente por caso y tipo; el Admin acepta (ejecuta la acción real) o
 * rechaza (nota obligatoria, el caso no cambia). Todo deja bitácora y notificaciones.
 */
@ExtendWith(MockitoExtension.class)
class SolicitudServiceTest {

    private static final String CORREO_OPERADOR = "operador1@pieldeazucar.co";
    private static final String CORREO_ADMIN = "admin@pieldeazucar.co";

    @Mock private SolicitudRepository solicitudRepository;
    @Mock private PqrsRepository pqrsRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private PqrsService pqrsService;
    @Mock private NotificacionService notificacionService;

    private SolicitudService servicio;

    @BeforeEach
    void preparar() {
        Clock reloj = Clock.fixed(Instant.parse("2026-11-04T15:00:00Z"), ZoneId.of("America/Bogota"));
        servicio = new SolicitudService(solicitudRepository, pqrsRepository, usuarioRepository, pqrsService,
                notificacionService, reloj);
        org.mockito.Mockito.lenient().when(solicitudRepository.save(any(SolicitudCaso.class)))
                .thenAnswer(i -> i.getArgument(0));
    }

    // ---------- el Operador solicita

    @Test
    void solicitarEscalamientoGuardaLaSolicitudDejaBitacoraYNotificaALosAdmins() {
        Usuario operador = usuario(2L, Rol.OPERADOR, false);
        Pqrs caso = pqrs(4L, operador, EstadoPqrs.EN_ATENCION);
        prepararCaso(caso, CORREO_OPERADOR, operador);

        SolicitudCaso solicitud = servicio.solicitarEscalamiento(4L, CORREO_OPERADOR, "  No puedo resolverlo.  ");

        assertThat(solicitud.getTipo()).isEqualTo(TipoSolicitud.ESCALAR);
        assertThat(solicitud.getEstado()).isEqualTo(EstadoSolicitud.PENDIENTE);
        assertThat(solicitud.getMotivo()).isEqualTo("No puedo resolverlo.");
        assertThat(solicitud.getSolicitante()).isSameAs(operador);
        verify(solicitudRepository).save(any(SolicitudCaso.class));
        verify(pqrsService).registrar(eq(caso), eq(operador), eq(TipoAccion.SOLICITUD_ESCALAMIENTO), any(), eq(null));
        verify(notificacionService).notificarSolicitudEscalamiento(caso, operador);
    }

    @Test
    void solicitarDelegacionGuardaElOperadorSugeridoYNotifica() {
        Usuario operador = usuario(2L, Rol.OPERADOR, false);
        Usuario sugerido = usuario(5L, Rol.OPERADOR, false);
        Pqrs caso = pqrs(4L, operador, EstadoPqrs.EN_ATENCION);
        prepararCaso(caso, CORREO_OPERADOR, operador);
        when(usuarioRepository.findById(5L)).thenReturn(Optional.of(sugerido));

        SolicitudCaso solicitud = servicio.solicitarDelegacion(4L, CORREO_OPERADOR, "Se la paso a Cinco.", 5L);

        assertThat(solicitud.getTipo()).isEqualTo(TipoSolicitud.DELEGAR);
        assertThat(solicitud.getOperadorSugerido()).isSameAs(sugerido);
        verify(notificacionService).notificarSolicitudDelegacion(caso, operador);
    }

    @Test
    void elMotivoEsObligatorioAlSolicitar() {
        Usuario operador = usuario(2L, Rol.OPERADOR, false);
        Pqrs caso = pqrs(4L, operador, EstadoPqrs.EN_ATENCION);
        prepararCaso(caso, CORREO_OPERADOR, operador);

        assertThatThrownBy(() -> servicio.solicitarEscalamiento(4L, CORREO_OPERADOR, "   "))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("motivo");
        verify(solicitudRepository, never()).save(any());
    }

    @Test
    void noSePuedeSolicitarDosVecesElMismoTipoMientrasHayUnaPendiente() {
        Usuario operador = usuario(2L, Rol.OPERADOR, false);
        Pqrs caso = pqrs(4L, operador, EstadoPqrs.EN_ATENCION);
        prepararCaso(caso, CORREO_OPERADOR, operador);
        when(solicitudRepository.existsByPqrsIdAndTipoAndEstado(4L, TipoSolicitud.ESCALAR, EstadoSolicitud.PENDIENTE))
                .thenReturn(true);

        assertThatThrownBy(() -> servicio.solicitarEscalamiento(4L, CORREO_OPERADOR, "Otra vez"))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("pendiente");
        verify(solicitudRepository, never()).save(any());
    }

    @Test
    void unOperadorNoSolicitaSobreUnCasoAjeno() {
        Usuario operador = usuario(2L, Rol.OPERADOR, false);
        Usuario otro = usuario(9L, Rol.OPERADOR, false);
        Pqrs caso = pqrs(4L, otro, EstadoPqrs.EN_ATENCION);
        prepararCaso(caso, CORREO_OPERADOR, operador);

        assertThatThrownBy(() -> servicio.solicitarEscalamiento(4L, CORREO_OPERADOR, "Motivo"))
                .isInstanceOf(RecursoNoEncontradoException.class);
        verify(solicitudRepository, never()).save(any());
    }

    @Test
    void noSePuedeSolicitarSobreUnCasoResuelto() {
        Usuario operador = usuario(2L, Rol.OPERADOR, false);
        Pqrs caso = pqrs(4L, operador, EstadoPqrs.RESUELTA);
        prepararCaso(caso, CORREO_OPERADOR, operador);

        assertThatThrownBy(() -> servicio.solicitarEscalamiento(4L, CORREO_OPERADOR, "Motivo"))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("El caso ya fue resuelto");
        verify(solicitudRepository, never()).save(any());
    }

    @Test
    void unOperadorBloqueadoNoPuedeSolicitar() {
        Usuario bloqueado = usuario(2L, Rol.OPERADOR, true);
        Pqrs caso = pqrs(4L, bloqueado, EstadoPqrs.EN_ATENCION);
        prepararCaso(caso, CORREO_OPERADOR, bloqueado);

        assertThatThrownBy(() -> servicio.solicitarEscalamiento(4L, CORREO_OPERADOR, "Motivo"))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("bloqueado");
        verify(solicitudRepository, never()).save(any());
    }

    // ---------- el Admin resuelve

    @Test
    void aceptarUnEscalamientoEjecutaElEscalarRealYNotificaAlSolicitante() {
        Usuario operador = usuario(2L, Rol.OPERADOR, false);
        Usuario admin = usuario(1L, Rol.ADMIN, false);
        Pqrs caso = pqrs(4L, operador, EstadoPqrs.EN_ATENCION);
        SolicitudCaso solicitud = solicitud(50L, caso, operador, TipoSolicitud.ESCALAR, null);
        when(solicitudRepository.findById(50L)).thenReturn(Optional.of(solicitud));
        when(usuarioRepository.findByCorreo(CORREO_ADMIN)).thenReturn(Optional.of(admin));

        SolicitudCaso resuelta = servicio.resolverSolicitud(50L, CORREO_ADMIN, true, "Lo escalo yo.", null);

        assertThat(resuelta.getEstado()).isEqualTo(EstadoSolicitud.ACEPTADA);
        assertThat(resuelta.getResueltaPor()).isSameAs(admin);
        assertThat(resuelta.getNotaDecision()).isEqualTo("Lo escalo yo.");
        verify(pqrsService).escalarCaso(4L, CORREO_ADMIN, "Lo escalo yo.");
        verify(pqrsService).registrar(eq(caso), eq(admin), eq(TipoAccion.SOLICITUD_RESUELTA), any(), eq(null));
        verify(notificacionService).notificarSolicitudResuelta(caso, operador, true);
    }

    @Test
    void aceptarUnaDelegacionUsaElSugeridoSiElAdminNoEligeDestino() {
        Usuario operador = usuario(2L, Rol.OPERADOR, false);
        Usuario sugerido = usuario(5L, Rol.OPERADOR, false);
        Usuario admin = usuario(1L, Rol.ADMIN, false);
        Pqrs caso = pqrs(4L, operador, EstadoPqrs.EN_ATENCION);
        SolicitudCaso solicitud = solicitud(51L, caso, operador, TipoSolicitud.DELEGAR, sugerido);
        when(solicitudRepository.findById(51L)).thenReturn(Optional.of(solicitud));
        when(usuarioRepository.findByCorreo(CORREO_ADMIN)).thenReturn(Optional.of(admin));

        servicio.resolverSolicitud(51L, CORREO_ADMIN, true, "De acuerdo.", null);

        verify(pqrsService).delegarCaso(4L, CORREO_ADMIN, 5L);
    }

    @Test
    void aceptarUnaDelegacionUsaElDestinoElegidoPorElAdmin() {
        Usuario operador = usuario(2L, Rol.OPERADOR, false);
        Usuario sugerido = usuario(5L, Rol.OPERADOR, false);
        Usuario admin = usuario(1L, Rol.ADMIN, false);
        Pqrs caso = pqrs(4L, operador, EstadoPqrs.EN_ATENCION);
        SolicitudCaso solicitud = solicitud(52L, caso, operador, TipoSolicitud.DELEGAR, sugerido);
        when(solicitudRepository.findById(52L)).thenReturn(Optional.of(solicitud));
        when(usuarioRepository.findByCorreo(CORREO_ADMIN)).thenReturn(Optional.of(admin));

        servicio.resolverSolicitud(52L, CORREO_ADMIN, true, null, 8L);

        verify(pqrsService).delegarCaso(4L, CORREO_ADMIN, 8L);
    }

    @Test
    void aceptarUnEscalamientoNoExigeNota() {
        Usuario operador = usuario(2L, Rol.OPERADOR, false);
        Usuario admin = usuario(1L, Rol.ADMIN, false);
        Pqrs caso = pqrs(4L, operador, EstadoPqrs.EN_ATENCION);
        SolicitudCaso solicitud = solicitud(57L, caso, operador, TipoSolicitud.ESCALAR, null);
        when(solicitudRepository.findById(57L)).thenReturn(Optional.of(solicitud));
        when(usuarioRepository.findByCorreo(CORREO_ADMIN)).thenReturn(Optional.of(admin));

        SolicitudCaso resuelta = servicio.resolverSolicitud(57L, CORREO_ADMIN, true, "   ", null);

        assertThat(resuelta.getEstado()).isEqualTo(EstadoSolicitud.ACEPTADA);
        verify(pqrsService).escalarCaso(4L, CORREO_ADMIN, null);
    }

    @Test
    void rechazarUnaSolicitudExigeNotaYNoCambiaElCaso() {
        Usuario operador = usuario(2L, Rol.OPERADOR, false);
        Usuario admin = usuario(1L, Rol.ADMIN, false);
        Pqrs caso = pqrs(4L, operador, EstadoPqrs.EN_ATENCION);
        SolicitudCaso solicitud = solicitud(53L, caso, operador, TipoSolicitud.ESCALAR, null);
        when(solicitudRepository.findById(53L)).thenReturn(Optional.of(solicitud));
        when(usuarioRepository.findByCorreo(CORREO_ADMIN)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> servicio.resolverSolicitud(53L, CORREO_ADMIN, false, "   ", null))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("nota es obligatoria");
        verify(pqrsService, never()).escalarCaso(any(), any(), any());
    }

    @Test
    void rechazarConNotaDejaLaSolicitudRechazadaYNoEjecutaLaAccion() {
        Usuario operador = usuario(2L, Rol.OPERADOR, false);
        Usuario admin = usuario(1L, Rol.ADMIN, false);
        Pqrs caso = pqrs(4L, operador, EstadoPqrs.EN_ATENCION);
        SolicitudCaso solicitud = solicitud(54L, caso, operador, TipoSolicitud.ESCALAR, null);
        when(solicitudRepository.findById(54L)).thenReturn(Optional.of(solicitud));
        when(usuarioRepository.findByCorreo(CORREO_ADMIN)).thenReturn(Optional.of(admin));

        SolicitudCaso resuelta = servicio.resolverSolicitud(54L, CORREO_ADMIN, false, "No procede por ahora.", null);

        assertThat(resuelta.getEstado()).isEqualTo(EstadoSolicitud.RECHAZADA);
        verify(pqrsService, never()).escalarCaso(any(), any(), any());
        verify(pqrsService, never()).delegarCaso(any(), any(), any());
        verify(notificacionService).notificarSolicitudResuelta(caso, operador, false);
    }

    @Test
    void unOperadorNoPuedeResolverSolicitudes() {
        Usuario operador = usuario(2L, Rol.OPERADOR, false);
        Pqrs caso = pqrs(4L, operador, EstadoPqrs.EN_ATENCION);
        SolicitudCaso solicitud = solicitud(55L, caso, operador, TipoSolicitud.ESCALAR, null);
        when(solicitudRepository.findById(55L)).thenReturn(Optional.of(solicitud));
        when(usuarioRepository.findByCorreo(CORREO_OPERADOR)).thenReturn(Optional.of(operador));

        assertThatThrownBy(() -> servicio.resolverSolicitud(55L, CORREO_OPERADOR, true, "Nota", null))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("Solo un Admin");
        verify(pqrsService, never()).escalarCaso(any(), any(), any());
    }

    @Test
    void noSePuedeResolverUnaSolicitudQueOtraPersonaYaResolvio() {
        Usuario operador = usuario(2L, Rol.OPERADOR, false);
        Usuario admin = usuario(1L, Rol.ADMIN, false);
        Pqrs caso = pqrs(4L, operador, EstadoPqrs.EN_ATENCION);
        SolicitudCaso solicitud = solicitud(56L, caso, operador, TipoSolicitud.ESCALAR, null);
        solicitud.setEstado(EstadoSolicitud.ACEPTADA);
        when(solicitudRepository.findById(56L)).thenReturn(Optional.of(solicitud));
        when(usuarioRepository.findByCorreo(CORREO_ADMIN)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> servicio.resolverSolicitud(56L, CORREO_ADMIN, true, "Nota", null))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("ya fue resuelta");
        verify(pqrsService, never()).escalarCaso(any(), any(), any());
    }

    // ---------- ayudas

    private void prepararCaso(Pqrs caso, String correo, Usuario solicitante) {
        when(pqrsRepository.findByIdConDetalle(caso.getId())).thenReturn(Optional.of(caso));
        when(usuarioRepository.findByCorreo(correo)).thenReturn(Optional.of(solicitante));
    }

    private Pqrs pqrs(Long id, Usuario responsable, EstadoPqrs estado) {
        Pqrs pqrs = new Pqrs();
        pqrs.setId(id);
        pqrs.setRadicado("PQRS-2026-00000" + id);
        pqrs.setAsunto("Asunto " + id);
        pqrs.setPrioridad(Prioridad.ALTA);
        pqrs.setEstado(estado);
        pqrs.setResponsable(responsable);
        return pqrs;
    }

    private Usuario usuario(Long id, Rol rol, boolean bloqueado) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setNombre("Usuario " + id);
        u.setRol(rol);
        u.setBloqueado(bloqueado);
        return u;
    }

    private SolicitudCaso solicitud(Long id, Pqrs caso, Usuario solicitante, TipoSolicitud tipo, Usuario sugerido) {
        SolicitudCaso solicitud = new SolicitudCaso();
        solicitud.setId(id);
        solicitud.setPqrs(caso);
        solicitud.setSolicitante(solicitante);
        solicitud.setTipo(tipo);
        solicitud.setOperadorSugerido(sugerido);
        solicitud.setMotivo("Motivo de prueba");
        solicitud.setEstado(EstadoSolicitud.PENDIENTE);
        return solicitud;
    }
}
