package co.edu.unal.apolo.servicios;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.integracion.CorreoEntrante;
import co.edu.unal.apolo.integracion.LectorCorreo;
import co.edu.unal.apolo.persistencia.PqrsRepository;

/**
 * Entrada real de correos por Gmail (CU-01-HU-03): de forma programada lee los correos no vistos a traves del
 * puerto {@link LectorCorreo}, descarta los que ya tienen una PQRS (dedup por Message-ID en {@code id_externo}),
 * recorta los cuerpos de mas de 4000 caracteres y crea la PQRS reutilizando {@link RecepcionCorreoService} (el
 * mismo que usa el simulador). Tras crear la PQRS fija el Message-ID real en {@code id_externo} para que el
 * UNIQUE evite duplicados reales. Solo se activa con {@code apolo.gmail.lector.activo=true}; apagado por
 * defecto. Cada correo se procesa de forma aislada: un fallo en uno no tumba a los demas. Los logs nunca
 * imprimen la clave ni el cuerpo completo del correo.
 */
@Service
@ConditionalOnProperty(prefix = "apolo.gmail.lector", name = "activo", havingValue = "true")
public class RecepcionImapService {

    private static final Logger LOG = LoggerFactory.getLogger(RecepcionImapService.class);
    private static final int MAXIMO_CUERPO = 4000;

    private final LectorCorreo lectorCorreo;
    private final RecepcionCorreoService recepcionCorreoService;
    private final PqrsRepository pqrsRepository;

    public RecepcionImapService(LectorCorreo lectorCorreo,
            RecepcionCorreoService recepcionCorreoService,
            PqrsRepository pqrsRepository) {
        this.lectorCorreo = lectorCorreo;
        this.recepcionCorreoService = recepcionCorreoService;
        this.pqrsRepository = pqrsRepository;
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

    private void procesar(CorreoEntrante correo) {
        String messageId = correo.messageId();
        if (pqrsRepository.existsByIdExterno(messageId)) {
            LOG.info("[IMAP] Correo {} ya tiene PQRS; se omite para evitar duplicados", messageId);
            return;
        }
        String cuerpo = recortar(correo.cuerpo(), messageId);
        Pqrs pqrs = recepcionCorreoService.recibir(correo.nombre(), correo.correo(), correo.asunto(), cuerpo, null);
        pqrs.setIdExterno(messageId);
        try {
            pqrsRepository.save(pqrs);
            LOG.info("[IMAP] PQRS {} creada a partir del correo {}", pqrs.getId(), messageId);
        } catch (DataIntegrityViolationException e) {
            LOG.info("[IMAP] Correo {} quedo duplicado por una carrera del UNIQUE; se omite", messageId);
        }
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
