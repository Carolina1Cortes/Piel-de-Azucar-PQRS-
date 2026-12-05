package co.edu.unal.apolo.servicios;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import co.edu.unal.apolo.dominio.EstadoPqrs;
import co.edu.unal.apolo.dominio.EstadoSolicitud;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.Rol;
import co.edu.unal.apolo.dominio.SolicitudCaso;
import co.edu.unal.apolo.dominio.TipoAccion;
import co.edu.unal.apolo.dominio.TipoSolicitud;
import co.edu.unal.apolo.dominio.Usuario;
import co.edu.unal.apolo.persistencia.PqrsRepository;
import co.edu.unal.apolo.persistencia.SolicitudRepository;
import co.edu.unal.apolo.persistencia.UsuarioRepository;

/**
 * Solicitudes de escalar y delegar (CU-04-HU-03 y HU-04). El Operador <b>solicita</b> la acción con un motivo;
 * solo un Admin la resuelve. Al aceptar, ejecuta la acción real a través de {@link PqrsService} (escalar o
 * delegar, que son solo de Admin); al rechazar, exige una nota y el caso no cambia. Todo deja bitácora y
 * notificaciones (a los Admin al pedir, al solicitante al decidir). La solicitud lleva control optimista.
 */
@Service
public class SolicitudService {

    private static final int LARGO_MAXIMO_MOTIVO = 1000;

    private final SolicitudRepository solicitudRepository;
    private final PqrsRepository pqrsRepository;
    private final UsuarioRepository usuarioRepository;
    private final PqrsService pqrsService;
    private final NotificacionService notificacionService;
    private final Clock reloj;

    public SolicitudService(SolicitudRepository solicitudRepository, PqrsRepository pqrsRepository,
                            UsuarioRepository usuarioRepository, PqrsService pqrsService,
                            NotificacionService notificacionService, Clock reloj) {
        this.solicitudRepository = solicitudRepository;
        this.pqrsRepository = pqrsRepository;
        this.usuarioRepository = usuarioRepository;
        this.pqrsService = pqrsService;
        this.notificacionService = notificacionService;
        this.reloj = reloj;
    }

    // ---------- consultas (tablero del Admin y detalle del caso)

    /** Solicitudes pendientes, de la más reciente a la más antigua (tablero del Admin), listas para la vista. */
    @Transactional(readOnly = true)
    public List<SolicitudVista> pendientes() {
        return solicitudRepository.findByEstadoOrderByCreadaEnDesc(EstadoSolicitud.PENDIENTE).stream()
                .map(SolicitudVista::de)
                .toList();
    }

    /** Historial completo de solicitudes, de la más reciente a la más antigua (tablero del Admin). */
    @Transactional(readOnly = true)
    public List<SolicitudVista> historial() {
        return solicitudRepository.findAllByOrderByCreadaEnDesc().stream()
                .map(SolicitudVista::de)
                .toList();
    }

    /** Solicitudes de un caso, de la más reciente a la más antigua (para mostrarlas en el detalle). */
    @Transactional(readOnly = true)
    public List<SolicitudVista> deCaso(Long pqrsId) {
        return solicitudRepository.findByPqrsIdOrderByCreadaEnDesc(pqrsId).stream()
                .map(SolicitudVista::de)
                .toList();
    }

    /** La solicitud PENDIENTE de un tipo para un caso, si la hay (para el aviso/tarjeta del detalle). */
    @Transactional(readOnly = true)
    public Optional<SolicitudVista> pendienteDeCaso(Long pqrsId, TipoSolicitud tipo) {
        return solicitudRepository.findByPqrsIdOrderByCreadaEnDesc(pqrsId).stream()
                .filter(s -> s.getTipo() == tipo && s.getEstado() == EstadoSolicitud.PENDIENTE)
                .findFirst()
                .map(SolicitudVista::de);
    }

    /** Cantidad de solicitudes pendientes (contador de la barra superior del Admin). */
    @Transactional(readOnly = true)
    public long contarPendientes() {
        return solicitudRepository.countByEstado(EstadoSolicitud.PENDIENTE);
    }

    // ---------- el Operador solicita

    /** Un Operador solicita escalar un caso que ve (motivo obligatorio; una sola pendiente por caso y tipo). */
    @Transactional
    public SolicitudCaso solicitarEscalamiento(Long pqrsId, String correoSolicitante, String motivo) {
        return crearSolicitud(pqrsId, correoSolicitante, motivo, TipoSolicitud.ESCALAR, null);
    }

    /**
     * Un Operador solicita delegar un caso que ve (motivo obligatorio; operador sugerido opcional; una sola
     * pendiente por caso y tipo).
     */
    @Transactional
    public SolicitudCaso solicitarDelegacion(Long pqrsId, String correoSolicitante, String motivo,
                                             Long operadorSugeridoId) {
        return crearSolicitud(pqrsId, correoSolicitante, motivo, TipoSolicitud.DELEGAR, operadorSugeridoId);
    }

    private SolicitudCaso crearSolicitud(Long pqrsId, String correoSolicitante, String motivo, TipoSolicitud tipo,
                                         Long operadorSugeridoId) {
        Pqrs pqrs = buscarPqrs(pqrsId);
        Usuario solicitante = buscarUsuario(correoSolicitante);
        if (solicitante.isBloqueado()) {
            throw new ReglaNegocioException("El operador está bloqueado y no puede hacer solicitudes");
        }
        verificarVisibilidad(pqrs, solicitante);
        if (pqrs.getEstado() == EstadoPqrs.RESUELTA) {
            throw new ReglaNegocioException("El caso ya fue resuelto");
        }
        String motivoLimpio = exigirMotivo(motivo);
        if (solicitudRepository.existsByPqrsIdAndTipoAndEstado(pqrsId, tipo, EstadoSolicitud.PENDIENTE)) {
            throw new ReglaNegocioException("Ya hay una solicitud pendiente de este tipo para el caso");
        }

        Usuario sugerido = null;
        if (operadorSugeridoId != null) {
            sugerido = usuarioRepository.findById(operadorSugeridoId)
                    .orElseThrow(() -> new ReglaNegocioException("El operador sugerido no existe"));
        }

        SolicitudCaso solicitud = new SolicitudCaso();
        solicitud.setPqrs(pqrs);
        solicitud.setTipo(tipo);
        solicitud.setSolicitante(solicitante);
        solicitud.setMotivo(motivoLimpio);
        solicitud.setOperadorSugerido(sugerido);
        solicitud.setEstado(EstadoSolicitud.PENDIENTE);
        solicitud.setCreadaEn(LocalDateTime.now(reloj));
        solicitudRepository.save(solicitud);

        TipoAccion accion = tipo == TipoSolicitud.ESCALAR
                ? TipoAccion.SOLICITUD_ESCALAMIENTO : TipoAccion.SOLICITUD_DELEGACION;
        pqrsService.registrar(pqrs, solicitante, accion,
                "Solicitud de " + tipo.getEtiqueta().toLowerCase() + ": " + motivoLimpio, null);
        if (tipo == TipoSolicitud.ESCALAR) {
            notificacionService.notificarSolicitudEscalamiento(pqrs, solicitante);
        } else {
            notificacionService.notificarSolicitudDelegacion(pqrs, solicitante);
        }
        return solicitud;
    }

    // ---------- el Admin resuelve

    /**
     * Un Admin acepta o rechaza una solicitud pendiente (CU-04-HU-03 y HU-04). Al aceptar ejecuta la acción real
     * con la nota: escalar, o delegar al destino elegido (por defecto el sugerido). Al rechazar, la nota es
     * obligatoria y el caso no cambia. Deja bitácora y notifica al solicitante. Rechaza si la solicitud ya fue
     * resuelta por otra persona.
     *
     * @param destinoDelegacionId destino elegido por el Admin al aceptar una delegación; si es null usa el sugerido
     */
    @Transactional
    public SolicitudCaso resolverSolicitud(Long solicitudId, String correoAdmin, boolean aceptar, String nota,
                                           Long destinoDelegacionId) {
        SolicitudCaso solicitud = solicitudRepository.findById(solicitudId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Solicitud", solicitudId));
        Usuario admin = buscarUsuario(correoAdmin);
        if (admin.getRol() != Rol.ADMIN) {
            throw new ReglaNegocioException("Solo un Admin puede resolver solicitudes");
        }
        if (solicitud.getEstado() != EstadoSolicitud.PENDIENTE) {
            throw new ReglaNegocioException("La solicitud ya fue resuelta por otra persona");
        }

        String notaLimpia = nota == null || nota.isBlank() ? null : nota.strip();
        if (notaLimpia != null && notaLimpia.length() > LARGO_MAXIMO_MOTIVO) {
            throw new ReglaNegocioException("La nota no puede superar " + LARGO_MAXIMO_MOTIVO + " caracteres");
        }

        if (aceptar) {
            ejecutarAccion(solicitud, correoAdmin, notaLimpia, destinoDelegacionId);
            solicitud.setEstado(EstadoSolicitud.ACEPTADA);
        } else {
            if (notaLimpia == null) {
                throw new ReglaNegocioException("La nota es obligatoria para rechazar una solicitud");
            }
            solicitud.setEstado(EstadoSolicitud.RECHAZADA);
        }
        solicitud.setResueltaPor(admin);
        solicitud.setNotaDecision(notaLimpia);
        solicitud.setResueltaEn(LocalDateTime.now(reloj));
        solicitudRepository.save(solicitud);

        Pqrs pqrs = solicitud.getPqrs();
        String detalle = (aceptar ? "Solicitud aceptada" : "Solicitud rechazada")
                + (notaLimpia == null ? "" : ": " + notaLimpia);
        pqrsService.registrar(pqrs, admin, TipoAccion.SOLICITUD_RESUELTA, detalle, null);
        notificacionService.notificarSolicitudResuelta(pqrs, solicitud.getSolicitante(), aceptar);
        return solicitud;
    }

    private void ejecutarAccion(SolicitudCaso solicitud, String correoAdmin, String nota, Long destinoDelegacionId) {
        if (solicitud.getTipo() == TipoSolicitud.ESCALAR) {
            if (nota == null) {
                throw new ReglaNegocioException("La nota es obligatoria para escalar un caso");
            }
            pqrsService.escalarCaso(solicitud.getPqrs().getId(), correoAdmin, nota);
            return;
        }
        Long destinoId = destinoDelegacionId != null
                ? destinoDelegacionId
                : (solicitud.getOperadorSugerido() != null ? solicitud.getOperadorSugerido().getId() : null);
        if (destinoId == null) {
            throw new ReglaNegocioException("Elige el operador destino de la delegación");
        }
        pqrsService.delegarCaso(solicitud.getPqrs().getId(), correoAdmin, destinoId);
    }

    // ---------- apoyo

    private Pqrs buscarPqrs(Long id) {
        return pqrsRepository.findByIdConDetalle(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("PQRS", id));
    }

    private Usuario buscarUsuario(String correo) {
        return usuarioRepository.findByCorreo(correo)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario", correo));
    }

    /** Un Operador solo puede solicitar sobre casos que ve (los suyos o sin responsable); si no, 404. */
    private void verificarVisibilidad(Pqrs pqrs, Usuario usuario) {
        if (usuario.getRol() == Rol.ADMIN) {
            return;
        }
        Usuario responsable = pqrs.getResponsable();
        if (responsable != null && !responsable.getId().equals(usuario.getId())) {
            throw new RecursoNoEncontradoException("PQRS", pqrs.getId());
        }
    }

    private String exigirMotivo(String motivo) {
        if (motivo == null || motivo.isBlank()) {
            throw new ReglaNegocioException("El motivo de la solicitud es obligatorio");
        }
        String limpio = motivo.strip();
        if (limpio.length() > LARGO_MAXIMO_MOTIVO) {
            throw new ReglaNegocioException("El motivo no puede superar " + LARGO_MAXIMO_MOTIVO + " caracteres");
        }
        return limpio;
    }
}
