package co.edu.unal.apolo.servicios;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import co.edu.unal.apolo.dominio.Notificacion;
import co.edu.unal.apolo.dominio.PlantillaRespuesta;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.Rol;
import co.edu.unal.apolo.dominio.TipoNotificacion;
import co.edu.unal.apolo.dominio.Usuario;
import co.edu.unal.apolo.dominio.VariablePlantilla;
import co.edu.unal.apolo.persistencia.NotificacionRepository;
import co.edu.unal.apolo.persistencia.UsuarioRepository;

/**
 * Notificaciones internas y reglas de la automatización supervisada (CU-00-HU-04, CU-02-HU-04). Crea las
 * notificaciones de cada evento con sus destinatarios (ver "Especificación de notificaciones"), las lista,
 * cuenta las no leídas, marca una como leída al abrirla y resuelve (marca leídas) las de un caso para todos.
 * Nunca notifica a usuarios bloqueados. No decide estados del caso: eso vive en {@link PqrsService}; aquí solo
 * se arman los avisos y, como apoyo, se personaliza el texto de la plantilla propuesta (variables entre llaves).
 */
@Service
public class NotificacionService {

    /** Largo máximo del texto de una notificación (igual que la columna {@code notificacion.texto}). */
    static final int LARGO_MAXIMO_TEXTO = 200;
    private static final Pattern VARIABLES = Pattern.compile("\\{(nombre|radicado|fecha_limite)\\}");
    private static final java.time.format.DateTimeFormatter FORMATO_FECHA =
            java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final NotificacionRepository notificacionRepository;
    private final UsuarioRepository usuarioRepository;
    private final Clock reloj;

    public NotificacionService(NotificacionRepository notificacionRepository,
                               UsuarioRepository usuarioRepository,
                               Clock reloj) {
        this.notificacionRepository = notificacionRepository;
        this.usuarioRepository = usuarioRepository;
        this.reloj = reloj;
    }

    // ---------- consultas

    /** Notificaciones del usuario, de la más reciente a la más antigua. */
    @Transactional(readOnly = true)
    public List<Notificacion> listar(Long usuarioId) {
        return notificacionRepository.findByUsuarioIdOrderByCreadaEnDesc(usuarioId);
    }

    /** Cantidad de notificaciones sin leer del usuario (contador de la campana). */
    @Transactional(readOnly = true)
    public long contarNoLeidas(Long usuarioId) {
        return notificacionRepository.countByUsuarioIdAndLeidaFalse(usuarioId);
    }

    // ---------- marcar leídas

    /** Marca una notificación como leída. Solo su destinatario puede marcarla; si es de otro, no hace nada. */
    @Transactional
    public void marcarLeida(Long notificacionId, Long usuarioId) {
        notificacionRepository.findById(notificacionId)
                .filter(n -> n.getUsuario() != null && n.getUsuario().getId().equals(usuarioId))
                .ifPresent(this::marcar);
    }

    /** Marca como leídas todas las notificaciones del usuario. */
    @Transactional
    public void marcarTodasLeidas(Long usuarioId) {
        notificacionRepository.findByUsuarioIdOrderByCreadaEnDesc(usuarioId).stream()
                .filter(n -> !n.isLeida())
                .forEach(this::marcar);
    }

    /** Marca como leídas, para todos los destinatarios, las notificaciones sin leer de un caso (CU-02-HU-04). */
    @Transactional
    public void resolverLasDelCaso(Long pqrsId) {
        notificacionRepository.findByPqrsIdAndLeidaFalse(pqrsId).forEach(this::marcar);
    }

    private void marcar(Notificacion notificacion) {
        notificacion.setLeida(true);
        notificacion.setLeidaEn(LocalDateTime.now(reloj));
        notificacionRepository.save(notificacion);
    }

    // ---------- eventos que generan notificaciones

    /**
     * Llega un caso con propuesta de automatización pendiente: avisa al responsable; si no hay, a todos los
     * operadores y admins activos. Nunca a usuarios bloqueados.
     */
    @Transactional
    public void notificarAutomatizacionPendiente(Pqrs pqrs) {
        String texto = "Nuevo caso automatizable " + referencia(pqrs) + " · confirma la respuesta";
        crearPara(destinatariosResponsableOEquipo(pqrs), TipoNotificacion.AUTOMATIZACION_PENDIENTE, pqrs, texto);
    }

    /** Llega un caso crítico: mismos destinatarios que la propuesta pendiente. */
    @Transactional
    public void notificarCasoCritico(Pqrs pqrs) {
        String texto = "Nuevo caso crítico " + referencia(pqrs) + " · requiere atención";
        crearPara(destinatariosResponsableOEquipo(pqrs), TipoNotificacion.CASO_CRITICO, pqrs, texto);
    }

    /** Un caso pasa a ESCALADA: avisa a todos los admins activos. */
    @Transactional
    public void notificarCasoEscalado(Pqrs pqrs) {
        String texto = "Caso escalado " + referencia(pqrs);
        crearPara(activosConRol(Rol.ADMIN), TipoNotificacion.CASO_ESCALADO, pqrs, texto);
    }

    /** Un caso se delega: avisa al operador que lo recibe (si no está bloqueado). */
    @Transactional
    public void notificarCasoDelegado(Pqrs pqrs, Usuario destino) {
        if (destino == null || destino.isBloqueado()) {
            return;
        }
        String texto = "Te delegaron el caso " + referencia(pqrs);
        crearPara(List.of(destino), TipoNotificacion.CASO_DELEGADO, pqrs, texto);
    }

    /** Un Operador solicita escalar un caso (CU-04-HU-03): avisa a todos los Admin activos. */
    @Transactional
    public void notificarSolicitudEscalamiento(Pqrs pqrs, Usuario solicitante) {
        String quien = solicitante == null ? "Un operador" : solicitante.getNombre();
        String texto = quien + " solicita escalar el caso " + referencia(pqrs);
        crearPara(activosConRol(Rol.ADMIN), TipoNotificacion.SOLICITUD_ESCALAMIENTO, pqrs, texto);
    }

    /** Un Operador solicita delegar un caso (CU-04-HU-04): avisa a todos los Admin activos. */
    @Transactional
    public void notificarSolicitudDelegacion(Pqrs pqrs, Usuario solicitante) {
        String quien = solicitante == null ? "Un operador" : solicitante.getNombre();
        String texto = quien + " solicita delegar el caso " + referencia(pqrs);
        crearPara(activosConRol(Rol.ADMIN), TipoNotificacion.SOLICITUD_DELEGACION, pqrs, texto);
    }

    /**
     * Un Admin aceptó o rechazó una solicitud (CU-04-HU-03 y HU-04): avisa al Operador que la hizo (si no está
     * bloqueado).
     */
    @Transactional
    public void notificarSolicitudResuelta(Pqrs pqrs, Usuario solicitante, boolean aceptada) {
        if (solicitante == null || solicitante.isBloqueado()) {
            return;
        }
        String decision = aceptada ? "aceptada" : "rechazada";
        String texto = "Tu solicitud sobre el caso " + referencia(pqrs) + " fue " + decision;
        crearPara(List.of(solicitante), TipoNotificacion.SOLICITUD_RESUELTA, pqrs, texto);
    }

    /**
     * Aviso de plazo próximo (CU-00-HU-05, M24): faltan pocos días hábiles. Una sola vez por caso y tipo. Al
     * responsable o, si no tiene, a los Admin activos. {@code diasRestantes} es solo para el texto.
     */
    @Transactional
    public void notificarPlazoProximo(Pqrs pqrs, int diasRestantes) {
        String texto = "El caso " + referencia(pqrs) + " vence en " + diasRestantes + " día(s) hábil(es)";
        crearUnaVezPara(destinatariosResponsableOAdmins(pqrs), TipoNotificacion.PLAZO_PROXIMO, pqrs, texto);
    }

    /**
     * Aviso de caso vencido (CU-00-HU-05, M24): la fecha límite ya pasó. Una sola vez por caso y tipo. Al
     * responsable o, si no tiene, a los Admin activos.
     */
    @Transactional
    public void notificarCasoVencido(Pqrs pqrs) {
        String texto = "El caso " + referencia(pqrs) + " venció su plazo de atención";
        crearUnaVezPara(destinatariosResponsableOAdmins(pqrs), TipoNotificacion.CASO_VENCIDO, pqrs, texto);
    }

    // ---------- destinatarios

    /** El responsable del caso si lo hay y no está bloqueado; si no, todos los operadores y admins activos. */
    private List<Usuario> destinatariosResponsableOEquipo(Pqrs pqrs) {
        Usuario responsable = pqrs.getResponsable();
        if (responsable != null && !responsable.isBloqueado()) {
            return List.of(responsable);
        }
        return usuarioRepository.findByRolInAndBloqueadoFalse(List.of(Rol.OPERADOR, Rol.ADMIN));
    }

    private List<Usuario> activosConRol(Rol rol) {
        return usuarioRepository.findByRolAndBloqueadoFalse(rol);
    }

    /** El responsable del caso si lo hay y no está bloqueado; si no, todos los Admin activos (alertas de plazo). */
    private List<Usuario> destinatariosResponsableOAdmins(Pqrs pqrs) {
        Usuario responsable = pqrs.getResponsable();
        if (responsable != null && !responsable.isBloqueado()) {
            return List.of(responsable);
        }
        return activosConRol(Rol.ADMIN);
    }

    /**
     * Crea la notificación una sola vez por caso y tipo (CU-00-HU-05): si ya existe una de ese tipo para el caso,
     * no hace nada (sin importar el destinatario ni si ya se leyó). Así las pasadas diarias no repiten el aviso.
     */
    private void crearUnaVezPara(List<Usuario> destinatarios, TipoNotificacion tipo, Pqrs pqrs, String texto) {
        if (notificacionRepository.existsByPqrsIdAndTipo(pqrs.getId(), tipo)) {
            return;
        }
        crearPara(destinatarios, tipo, pqrs, texto);
    }

    /** Crea una notificación por cada destinatario (sin repetir por id) y nunca para un usuario bloqueado. */
    private void crearPara(List<Usuario> destinatarios, TipoNotificacion tipo, Pqrs pqrs, String texto) {
        Set<Long> vistos = new LinkedHashSet<>();
        LocalDateTime ahora = LocalDateTime.now(reloj);
        for (Usuario destinatario : destinatarios) {
            if (destinatario == null || destinatario.isBloqueado() || !vistos.add(destinatario.getId())) {
                continue;
            }
            Notificacion notificacion = new Notificacion();
            notificacion.setUsuario(destinatario);
            notificacion.setTipo(tipo);
            notificacion.setPqrs(pqrs);
            notificacion.setTexto(recortar(texto));
            notificacion.setCreadaEn(ahora);
            notificacion.setLeida(false);
            notificacionRepository.save(notificacion);
        }
    }

    // ---------- apoyo a la automatización supervisada

    /**
     * Reemplaza en el texto las variables entre llaves ({@code {nombre}}, {@code {radicado}},
     * {@code {fecha_limite}}) con los datos del caso. Misma regla que usa la respuesta sugerida; se expone para
     * que {@link PqrsService} arme la respuesta propuesta al confirmar la automatización.
     */
    public String personalizar(String texto, Pqrs pqrs) {
        if (texto == null) {
            return null;
        }
        Matcher matcher = VARIABLES.matcher(texto);
        StringBuilder resultado = new StringBuilder();
        while (matcher.find()) {
            String valor = valorDe(matcher.group(), pqrs);
            matcher.appendReplacement(resultado, Matcher.quoteReplacement(valor != null ? valor : matcher.group()));
        }
        matcher.appendTail(resultado);
        return resultado.toString();
    }

    private String valorDe(String marcador, Pqrs pqrs) {
        if (VariablePlantilla.NOMBRE.getMarcador().equals(marcador)) {
            return pqrs.getCliente() != null ? pqrs.getCliente().getNombre() : null;
        }
        if (VariablePlantilla.RADICADO.getMarcador().equals(marcador)) {
            return pqrs.getRadicado();
        }
        if (VariablePlantilla.FECHA_LIMITE.getMarcador().equals(marcador)) {
            return pqrs.getFechaLimite() != null ? pqrs.getFechaLimite().format(FORMATO_FECHA) : null;
        }
        return null;
    }

    /** Referencia corta del caso para el texto de la notificación: el radicado, o el id si aún no tiene. */
    private String referencia(Pqrs pqrs) {
        if (pqrs.getRadicado() != null && !pqrs.getRadicado().isBlank()) {
            return pqrs.getRadicado();
        }
        return "#" + pqrs.getId();
    }

    private String recortar(String texto) {
        if (texto == null) {
            return "";
        }
        return texto.length() <= LARGO_MAXIMO_TEXTO ? texto : texto.substring(0, LARGO_MAXIMO_TEXTO);
    }

    /** Lista inmutable vacía para las pruebas que no esperan destinatarios. */
    static List<Usuario> ninguno() {
        return new ArrayList<>();
    }
}
