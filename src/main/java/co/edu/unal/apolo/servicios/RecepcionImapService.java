package co.edu.unal.apolo.servicios;

import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import co.edu.unal.apolo.integracion.CorreoEntrante;
import co.edu.unal.apolo.integracion.LectorCorreo;
import co.edu.unal.apolo.persistencia.PqrsRepository;

/**
 * Entrada real de correos por Gmail (CU-01-HU-03): de forma programada lee los correos no vistos a traves del
 * puerto {@link LectorCorreo}, descarta los que ya tienen una PQRS (dedup por Message-ID en {@code id_externo}),
 * recorta los cuerpos de mas de 4000 caracteres y crea la PQRS reutilizando {@link RecepcionCorreoService} (el
 * mismo que usa el simulador), pasandole el Message-ID como {@code id_externo} real.
 * <p>
 * La lectura se confirma en dos fases: el correo solo se marca como leido ({@link LectorCorreo#confirmarProcesado})
 * despues de procesarlo con exito, de modo que un fallo lo deja sin leer para reintentarlo. No crea PQRS ni
 * acuse para remitentes automaticos (acuses, boletines, MAILER-DAEMON, no-reply o la propia cuenta): esos se
 * marcan leidos y se registran en el log para no reprocesarlos ni responderles en bucle.
 * <p>
 * Solo se activa con {@code apolo.gmail.lector.activo=true}; apagado por defecto. Cada correo se procesa de
 * forma aislada: un fallo en uno no tumba a los demas. Los logs nunca imprimen la clave ni el cuerpo completo.
 */
@Service
@ConditionalOnProperty(prefix = "apolo.gmail.lector", name = "activo", havingValue = "true")
public class RecepcionImapService {

    private static final Logger LOG = LoggerFactory.getLogger(RecepcionImapService.class);
    private static final int MAXIMO_CUERPO = 4000;
    private static final Set<String> PRECEDENCIAS_AUTOMATICAS = Set.of("bulk", "list", "junk");

    private final LectorCorreo lectorCorreo;
    private final RecepcionCorreoService recepcionCorreoService;
    private final PqrsRepository pqrsRepository;
    private final String cuentaGmail;

    public RecepcionImapService(LectorCorreo lectorCorreo,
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
     * {@code apolo.gmail.lector.intervalo-ms} (60s por defecto). No se ejecuta si el lector esta apagado:
     * el bean {@link LectorCorreo} real solo existe con {@code apolo.gmail.lector.activo=true}.
     */
    @Scheduled(fixedDelayString = "${apolo.gmail.lector.intervalo-ms:60000}")
    public void procesarCorreosNuevos() {
        for (CorreoEntrante correo : lectorCorreo.leerNoVistos()) {
            try {
                procesar(correo);
            } catch (RuntimeException e) {
                LOG.error("[IMAP] No se pudo procesar el correo {}: {}", correo.messageId(), e.getMessage());
            }
        }
    }

    /**
     * Procesa un correo. Los remitentes automaticos y los duplicados se marcan leidos y se omiten para no
     * reprocesarlos. Para un correo normal crea la PQRS con su Message-ID como {@code id_externo} y, solo si la
     * creacion tiene exito, confirma la lectura. Si {@link RecepcionCorreoService#recibir} falla con una
     * excepcion inesperada, esta sube y el correo queda sin leer para reintentarlo. Si falla por la carrera del
     * UNIQUE (otra pasada ya creo la PQRS), se confirma la lectura porque la PQRS ya existe: asi se evita un
     * bucle de reintentos.
     */
    private void procesar(CorreoEntrante correo) {
        String messageId = correo.messageId();
        if (esRemitenteAutomatico(correo)) {
            LOG.info("[IMAP] Correo {} de remitente automatico ({}); no se crea PQRS ni acuse, se marca leido",
                    messageId, motivoAutomatico(correo));
            lectorCorreo.confirmarProcesado(correo);
            return;
        }
        if (pqrsRepository.existsByIdExterno(messageId)) {
            LOG.info("[IMAP] Correo {} ya tiene PQRS; se marca leido y se omite para evitar duplicados",
                    messageId);
            lectorCorreo.confirmarProcesado(correo);
            return;
        }
        String cuerpo = recortar(correo.cuerpo(), messageId);
        try {
            recepcionCorreoService.recibir(correo.nombre(), correo.correo(), correo.asunto(), cuerpo, null,
                    messageId);
        } catch (DataIntegrityViolationException e) {
            LOG.info("[IMAP] Correo {} quedo duplicado por una carrera del UNIQUE; se marca leido y se omite",
                    messageId);
            lectorCorreo.confirmarProcesado(correo);
            return;
        }
        LOG.info("[IMAP] PQRS creada a partir del correo {}", messageId);
        lectorCorreo.confirmarProcesado(correo);
    }

    /**
     * Decide si el correo proviene de un remitente automatico que no debe generar PQRS ni acuse: cabecera
     * Auto-Submitted presente y distinta de "no", Precedence en {bulk, list, junk}, direccion o nombre con
     * "mailer-daemon", direccion con "no-reply"/"noreply", o la propia cuenta de Gmail configurada.
     */
    private boolean esRemitenteAutomatico(CorreoEntrante correo) {
        return motivoAutomatico(correo) != null;
    }

    /** Devuelve el motivo por el que el correo se considera automatico, o {@code null} si no lo es. */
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
        LOG.warn("[IMAP] Cuerpo del correo {} recortado de {} a {} caracteres",
                messageId, cuerpo.length(), MAXIMO_CUERPO);
        return cuerpo.substring(0, MAXIMO_CUERPO);
    }
}
