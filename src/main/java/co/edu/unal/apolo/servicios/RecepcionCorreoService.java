package co.edu.unal.apolo.servicios;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import co.edu.unal.apolo.dominio.Canal;
import co.edu.unal.apolo.dominio.Cliente;
import co.edu.unal.apolo.dominio.DireccionMensaje;
import co.edu.unal.apolo.dominio.EstadoAutomatizacion;
import co.edu.unal.apolo.dominio.EstadoPqrs;
import co.edu.unal.apolo.dominio.Mensaje;
import co.edu.unal.apolo.dominio.PlantillaRespuesta;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.Prioridad;
import co.edu.unal.apolo.dominio.TipoAutomatizacion;
import co.edu.unal.apolo.dominio.TipoConsulta;
import co.edu.unal.apolo.integracion.AdjuntoEntrante;
import co.edu.unal.apolo.integracion.CanalMensajeria;
import co.edu.unal.apolo.persistencia.ClienteRepository;
import co.edu.unal.apolo.persistencia.MensajeRepository;
import co.edu.unal.apolo.persistencia.PlantillaRespuestaRepository;
import co.edu.unal.apolo.persistencia.PqrsRepository;
import co.edu.unal.apolo.persistencia.TipoConsultaRepository;

/**
 * Recepción genérica de un correo entrante (CU-01-HU-02): crea la PQRS con su persona cliente, su mensaje entrante,
 * canal Gmail, la prioridad por defecto del tipo de consulta y la fecha límite en días hábiles, y envía el acuse de
 * recibo. El tipo de consulta es opcional: si no llega, se clasifica automáticamente; si nada coincide, la PQRS
 * queda en el tipo "Por clasificar manualmente". Este servicio lo reutilizará la entrada real por Gmail (M6).
 */
@Service
public class RecepcionCorreoService {

    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ClienteRepository clienteRepository;
    private final TipoConsultaRepository tipoConsultaRepository;
    private final PqrsRepository pqrsRepository;
    private final MensajeRepository mensajeRepository;
    private final DiasHabilesService diasHabiles;
    private final ClasificacionService clasificacionService;
    private final AdjuntoService adjuntoService;
    private final PlantillaRespuestaRepository plantillaRepository;
    private final NotificacionService notificacionService;
    private final Clock reloj;
    private final CanalMensajeria canal;

    public RecepcionCorreoService(ClienteRepository clienteRepository,
                                  TipoConsultaRepository tipoConsultaRepository,
                                  PqrsRepository pqrsRepository,
                                  MensajeRepository mensajeRepository,
                                  DiasHabilesService diasHabiles,
                                  ClasificacionService clasificacionService,
                                  AdjuntoService adjuntoService,
                                  PlantillaRespuestaRepository plantillaRepository,
                                  NotificacionService notificacionService,
                                  Clock reloj,
                                  CanalMensajeria canal) {
        this.clienteRepository = clienteRepository;
        this.tipoConsultaRepository = tipoConsultaRepository;
        this.pqrsRepository = pqrsRepository;
        this.mensajeRepository = mensajeRepository;
        this.diasHabiles = diasHabiles;
        this.clasificacionService = clasificacionService;
        this.adjuntoService = adjuntoService;
        this.plantillaRepository = plantillaRepository;
        this.notificacionService = notificacionService;
        this.reloj = reloj;
        this.canal = canal;
    }

    /**
     * Recibe un correo y crea la PQRS. El {@code tipoConsultaId} es opcional: si viene (corrección manual del
     * operador) se respeta ese tipo; si es {@code null}, se clasifica automáticamente por palabras clave. El
     * {@code idExterno} es opcional: si trae texto (entrada real por Gmail, es el Message-ID) se usa tal cual
     * como {@code id_externo} de la PQRS; si es {@code null} o en blanco (camino del simulador) se genera uno
     * propio con el prefijo "simulado-". Ese mismo Message-ID real se guarda ademas en {@code referenciaHilo}
     * (CU-02-HU-03) para responder en el mismo hilo de Gmail; el simulador no tiene hilo real y lo deja null.
     */
    @Transactional
    public Pqrs recibir(String nombreCliente, String correoCliente, String asunto, String cuerpo,
                        Long tipoConsultaId, String idExterno) {
        return recibir(nombreCliente, correoCliente, asunto, cuerpo, tipoConsultaId, idExterno, List.of());
    }

    /**
     * Igual que {@link #recibir(String, String, String, String, Long, String)} pero además guarda los adjuntos
     * del correo (CU-01-HU-05) ligados al mensaje entrante. Los {@code adjuntos} llegan ya filtrados por el lector
     * a JPG, PNG y PDF dentro del máximo del canal; aquí se revalidan con {@link AdjuntoService#validar} (misma
     * regla de tipo y tamaño que las respuestas) y se guardan con {@link AdjuntoService#guardar}. Todo ocurre en la
     * misma transacción: si guardar un adjunto falla, no queda ni la PQRS ni el acuse y el correo se reintenta.
     */
    @Transactional
    public Pqrs recibir(String nombreCliente, String correoCliente, String asunto, String cuerpo,
                        Long tipoConsultaId, String idExterno, List<AdjuntoEntrante> adjuntos) {
        exigirTexto(nombreCliente, "El nombre de la persona cliente es obligatorio");
        exigirTexto(correoCliente, "El correo de la persona cliente es obligatorio");
        exigirTexto(asunto, "El asunto es obligatorio");
        exigirTexto(cuerpo, "El mensaje es obligatorio");

        TipoConsulta tipo;
        if (tipoConsultaId != null) {
            tipo = tipoConsultaRepository.findById(tipoConsultaId)
                    .orElseThrow(() -> new RecursoNoEncontradoException("Tipo de consulta", tipoConsultaId));
        } else {
            tipo = clasificacionService.clasificar(asunto, cuerpo);
        }

        String correo = correoCliente.strip().toLowerCase();
        Cliente cliente = clienteRepository.findByCorreo(correo).orElseGet(() -> {
            Cliente nuevo = new Cliente();
            nuevo.setNombre(nombreCliente.strip());
            nuevo.setCorreo(correo);
            clienteRepository.save(nuevo);
            return nuevo;
        });

        LocalDateTime ahora = LocalDateTime.now(reloj);
        Pqrs pqrs = new Pqrs();
        pqrs.setIdExterno(StringUtils.hasText(idExterno) ? idExterno : "simulado-" + UUID.randomUUID());
        // CU-02-HU-03: solo el flujo IMAP (idExterno = Message-ID real) deja referencia del hilo para responder
        // en el mismo hilo de Gmail; el simulador (idExterno null/blanco) no tiene hilo real, queda en null.
        if (StringUtils.hasText(idExterno)) {
            pqrs.setReferenciaHilo(idExterno);
        }
        pqrs.setCanal(Canal.GMAIL);
        pqrs.setFechaLlegada(ahora);
        pqrs.setAsunto(asunto.strip());
        pqrs.setEstado(EstadoPqrs.PENDIENTE);
        pqrs.setPrioridad(tipo.getPrioridadPorDefecto());
        pqrs.setFechaLimite(diasHabiles.calcularFechaLimite(ahora.toLocalDate()));
        pqrs.setCliente(cliente);
        pqrs.setTipoConsulta(tipo);
        pqrsRepository.save(pqrs);
        pqrs.setRadicado(generarRadicado(ahora.getYear(), pqrs.getId()));

        Mensaje entrante = new Mensaje();
        entrante.setPqrs(pqrs);
        entrante.setFecha(ahora);
        entrante.setAsunto(pqrs.getAsunto());
        entrante.setCuerpo(cuerpo.strip());
        entrante.setDireccion(DireccionMensaje.ENTRANTE);
        entrante.setAutomatico(false);
        mensajeRepository.save(entrante);

        guardarAdjuntos(entrante, adjuntos);

        prepararAutomatizacionYNotificar(pqrs, tipo);

        // Acuse de recibo, no respuesta de contenido: se envía también en casos críticos y por clasificar.
        Mensaje confirmacion = new Mensaje();
        confirmacion.setPqrs(pqrs);
        confirmacion.setFecha(ahora);
        confirmacion.setAsunto("Recibimos tu solicitud - Radicado " + pqrs.getRadicado());
        confirmacion.setCuerpo("Hola " + cliente.getNombre() + ", recibimos tu solicitud con radicado "
                + pqrs.getRadicado() + ". La atenderemos a más tardar el "
                + pqrs.getFechaLimite().format(FORMATO_FECHA) + ". Guarda este número para cualquier consulta.");
        confirmacion.setDireccion(DireccionMensaje.SALIENTE);
        confirmacion.setAutomatico(true);
        confirmacion.setAutor(null);
        mensajeRepository.save(confirmacion);
        canal.enviar(confirmacion);

        return pqrs;
    }

    /**
     * Guarda los adjuntos del correo ligados al mensaje entrante, reutilizando la misma validación de tipo y
     * tamaño que las respuestas ({@link AdjuntoService}). Los archivos llegan como {@link AdjuntoEntrante} crudos
     * desde la capa de integración y se adaptan a {@link ArchivoAdjunto} para no mezclar los tipos del protocolo
     * con los del servicio. Sin adjuntos no hace nada.
     */
    private void guardarAdjuntos(Mensaje entrante, List<AdjuntoEntrante> adjuntos) {
        if (adjuntos == null || adjuntos.isEmpty()) {
            return;
        }
        List<ArchivoAdjunto> archivos = adjuntos.stream()
                .map(a -> new ArchivoAdjunto(a.nombre(), a.contenido()))
                .toList();
        adjuntoService.validar(archivos, Canal.GMAIL);
        adjuntoService.guardar(entrante, archivos);
    }

    /**
     * Automatización supervisada (CU-02-HU-04) y notificaciones (CU-00-HU-04) al recibir el caso:
     * <ul>
     *   <li>Si el tipo es {@code AUTOMATICA}, el caso no es crítico y existe una plantilla <b>activa</b> de ese
     *       tipo exacto, deja el caso con {@code automatizacion_estado = PENDIENTE} y la plantilla propuesta, y
     *       notifica "automatización pendiente". Nada se envía solo: el operador confirma después.</li>
     *   <li>Si el caso es crítico, notifica "caso crítico".</li>
     * </ul>
     */
    private void prepararAutomatizacionYNotificar(Pqrs pqrs, TipoConsulta tipo) {
        boolean critico = pqrs.getPrioridad() == Prioridad.CRITICA;
        if (critico) {
            notificacionService.notificarCasoCritico(pqrs);
            return;
        }
        if (tipo.getAutomatizacion() != TipoAutomatizacion.AUTOMATICA) {
            return;
        }
        plantillaRepository.findByTipoConsultaIdAndActivaTrue(tipo.getId()).stream()
                .min(java.util.Comparator.comparing(PlantillaRespuesta::getId))
                .ifPresent(plantilla -> {
                    pqrs.setAutomatizacionEstado(EstadoAutomatizacion.PENDIENTE);
                    pqrs.setPlantillaPropuesta(plantilla);
                    pqrsRepository.save(pqrs);
                    notificacionService.notificarAutomatizacionPendiente(pqrs);
                });
    }

    /** Radicado visible para la persona cliente: PQRS-AAAA-NNNNNN (año de llegada e id con ceros a la izquierda). */
    static String generarRadicado(int anio, long id) {
        return String.format("PQRS-%d-%06d", anio, id);
    }

    private void exigirTexto(String valor, String mensaje) {
        if (valor == null || valor.isBlank()) {
            throw new ReglaNegocioException(mensaje);
        }
    }
}
