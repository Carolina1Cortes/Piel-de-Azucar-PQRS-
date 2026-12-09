package co.edu.unal.apolo.servicios;

import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import co.edu.unal.apolo.integracion.CorreoEntrante;
import co.edu.unal.apolo.integracion.LectorCorreo;
import co.edu.unal.apolo.persistencia.PqrsRepository;

/**
 * Entrada programada de correos (CU-01-HU-03): de forma periódica lee los correos no vistos a través del puerto
 * {@link LectorCorreo}, descarta los que ya tienen una PQRS (dedup por Message-ID en {@code id_externo}), recorta
 * los cuerpos de más de 4000 caracteres y crea la PQRS reutilizando {@link RecepcionCorreoService} (el mismo que
 * usa el simulador), pasándole el Message-ID como {@code id_externo}.
 * <p>
 * Es independiente del modo (M14): lee del puerto {@link LectorCorreo}, así que da igual si detrás está el lector
 * real de Gmail (IMAP) o el simulado (bandeja en memoria). Por eso está <b>siempre activo</b> y no depende de
 * ninguna propiedad: el simulador deposita el correo en la bandeja en memoria y llama a este mismo servicio, de
 * modo que recorre exactamente el mismo camino que Gmail.
 * <p>
 * La lectura se confirma en dos fases: el correo solo se marca como procesado ({@link LectorCorreo#confirmarProcesado})
 * después de procesarlo con éxito, de modo que un fallo lo deja sin confirmar para reintentarlo. No crea PQRS ni
 * acuse para remitentes automáticos (acuses, boletines, MAILER-DAEMON, no-reply o la propia cuenta): esos se
 * confirman y se registran en el log para no reprocesarlos ni responderles en bucle. Cada correo se procesa de
 * forma aislada: un fallo en uno no tumba a los demás. Los logs nunca imprimen la clave ni el cuerpo completo.
 */
@Service
public class RecepcionProgramadaService {

    private static final Logger LOG = LoggerFactory.getLogger(RecepcionProgramadaService.class);
    private static final int MAXIMO_CUERPO = 4000;
    private static final Set<String> PRECEDENCIAS_AUTOMATICAS = Set.of("bulk", "list", "junk");

    private final LectorCorreo lectorCorreo;
    private final RecepcionCorreoService recepcionCorreoService;
    private final PqrsRepository pqrsRepository;
    private final String cuentaGmail;

    public RecepcionProgramadaService(LectorCorreo lectorCorreo,
            RecepcionCorreoService recepcionCorreoService,
            PqrsRepository pqrsRepository,
            @Value("${apolo.gmail.usuario:}") String cuentaGmail) {
        this.lectorCorreo = lectorCorreo;
        this.recepcionCorreoService = recepcionCorreoService;
        this.pqrsRepository = pqrsRepository;
        this.cuentaGmail = cuentaGmail;
    }

    /**
     * Lee los correos no vistos y crea una PQRS por cada uno que no exista ya. El intervalo sale de
     * {@code apolo.gmail.lector.intervalo-ms} (60s por defecto). En modo simulado la bandeja en memoria suele
     * estar vacía (el simulador procesa su correo de inmediato), así que esta pasada periódica solo recoge lo que
     * quedara pendiente por un fallo previo.
     */
    @Scheduled(fixedDelayString = "${apolo.gmail.lector.intervalo-ms:60000}")
    public void procesarCorreosNuevos() {
        for (CorreoEntrante correo : lectorCorreo.leerNoVistos()) {
            try {
                procesar(correo);
            } catch (RuntimeException e) {
                LOG.error("[RECEPCION] No se pudo procesar el correo {}: {}", correo.messageId(), e.getMessage());
            }
        }
    }

    /**
     * Procesa un correo. Los remitentes automáticos y los duplicados se confirman y se omiten para no
     * reprocesarlos. Para un correo normal crea la PQRS con su Message-ID como {@code id_externo} y, solo si la
     * creación tiene éxito, confirma la lectura. Si {@link RecepcionCorreoService#recibir} falla con una
     * excepción inesperada, esta sube y el correo queda sin confirmar para reintentarlo. Si falla por la carrera
     * del UNIQUE (otra pasada ya creó la PQRS), se confirma porque la PQRS ya existe: así se evita un bucle de
     * reintentos.
     */
    private void procesar(CorreoEntrante correo) {
        String messageId = correo.messageId();
        if (esRemitenteAutomatico(correo)) {
            LOG.info("[RECEPCION] Correo {} de remitente automatico ({}); no se crea PQRS ni acuse, se confirma",
                    messageId, motivoAutomatico(correo));
            lectorCorreo.confirmarProcesado(correo);
            return;
        }
        if (pqrsRepository.existsByIdExterno(messageId)) {
            LOG.info("[RECEPCION] Correo {} ya tiene PQRS; se confirma y se omite para evitar duplicados",
                    messageId);
            lectorCorreo.confirmarProcesado(correo);
            return;
        }
        String cuerpo = recortar(correo.cuerpo(), messageId);
        try {
            recepcionCorreoService.recibir(correo.nombre(), correo.correo(), correo.asunto(), cuerpo, null,
                    messageId);
        } catch (DataIntegrityViolationException e) {
            LOG.info("[RECEPCION] Correo {} quedo duplicado por una carrera del UNIQUE; se confirma y se omite",
                    messageId);
            lectorCorreo.confirmarProcesado(correo);
            return;
        }
        LOG.info("[RECEPCION] PQRS creada a partir del correo {}", messageId);
        lectorCorreo.confirmarProcesado(correo);
    }

    /**
     * Decide si el correo proviene de un remitente automático que no debe generar PQRS ni acuse: cabecera
     * Auto-Submitted presente y distinta de "no", Precedence en {bulk, list, junk}, dirección o nombre con
     * "mailer-daemon", dirección con "no-reply"/"noreply", o la propia cuenta de Gmail configurada.
     */
    private boolean esRemitenteAutomatico(CorreoEntrante correo) {
        return motivoAutomatico(correo) != null;
    }

    /** Devuelve el motivo por el que el correo se considera automático, o {@code null} si no lo es. */
    private String motivoAutomatico(CorreoEntrante correo) {
        String autoSubmitted = correo.autoSubmitted();
        if (StringUtils.hasText(autoSubmitted) && !"no".equalsIgnoreCase(autoSubmitted.strip())) {
            return "Auto-Submitted=" + autoSubmitted.strip();
        }
        String precedence = correo.precedence();
        if (StringUtils.hasText(precedence) && PRECEDENCIAS_AUTOMATICAS.contains(precedence.strip().toLowerCase())) {
            return "Precedence=" + precedence.strip();
        }
        String correoNormalizado = normalizar(correo.correo());
        String nombreNormalizado = normalizar(correo.nombre());
        if (correoNormalizado.contains("mailer-daemon") || nombreNormalizado.contains("mailer-daemon")) {
            return "mailer-daemon";
        }
        if (correoNormalizado.contains("no-reply") || correoNormalizado.contains("noreply")) {
            return "no-reply";
        }
        String cuenta = normalizar(cuentaGmail);
        if (!cuenta.isEmpty() && cuenta.equals(correoNormalizado)) {
            return "propia cuenta";
        }
        return null;
    }

    private static String normalizar(String valor) {
        return valor == null ? "" : valor.strip().toLowerCase();
    }

    /** Recorta el cuerpo a {@value #MAXIMO_CUERPO} caracteres y deja constancia en el log cuando lo hace. */
    private String recortar(String cuerpo, String messageId) {
        if (cuerpo == null) {
            return "";
        }
        if (cuerpo.length() <= MAXIMO_CUERPO) {
            return cuerpo;
        }
        LOG.warn("[RECEPCION] Cuerpo del correo {} recortado de {} a {} caracteres",
                messageId, cuerpo.length(), MAXIMO_CUERPO);
        return cuerpo.substring(0, MAXIMO_CUERPO);
    }
}
