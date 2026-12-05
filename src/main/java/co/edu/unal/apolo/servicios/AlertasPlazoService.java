package co.edu.unal.apolo.servicios;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import co.edu.unal.apolo.dominio.EstadoPqrs;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.persistencia.PqrsRepository;

/**
 * Alertas de plazo (CU-00-HU-05, M24). Una pasada diaria revisa los casos sin resolver y, según los días hábiles
 * que falten para la fecha límite, crea una notificación:
 * <ul>
 *   <li>{@code PLAZO_PROXIMO} cuando faltan {@value #DIAS_PROXIMO} días hábiles o menos (y aún no venció);</li>
 *   <li>{@code CASO_VENCIDO} cuando la fecha límite ya pasó.</li>
 * </ul>
 * La deduplicación "una sola vez por caso y tipo" la garantiza {@link NotificacionService}, así que repetir la
 * pasada no vuelve a avisar. No hay semáforo ni cronómetro en las pantallas (regla de producto). La hora "de hoy"
 * sale del {@link Clock} inyectado, de modo que las pruebas la controlan.
 */
@Service
public class AlertasPlazoService {

    private static final Logger LOG = LoggerFactory.getLogger(AlertasPlazoService.class);
    /** Umbral de "plazo próximo": faltan estos días hábiles o menos. */
    static final int DIAS_PROXIMO = 2;

    private final PqrsRepository pqrsRepository;
    private final DiasHabilesService diasHabiles;
    private final NotificacionService notificacionService;
    private final Clock reloj;

    public AlertasPlazoService(PqrsRepository pqrsRepository,
                               DiasHabilesService diasHabiles,
                               NotificacionService notificacionService,
                               Clock reloj) {
        this.pqrsRepository = pqrsRepository;
        this.diasHabiles = diasHabiles;
        this.notificacionService = notificacionService;
        this.reloj = reloj;
    }

    /**
     * Pasada diaria (por defecto cada 24 h; configurable con {@code apolo.alertas.plazo.intervalo-ms}). Revisa los
     * casos sin resolver y crea las alertas de plazo que correspondan. Cada caso se evalúa de forma aislada: un
     * fallo en uno no detiene a los demás.
     */
    @Scheduled(fixedDelayString = "${apolo.alertas.plazo.intervalo-ms:86400000}")
    public void revisarPlazos() {
        LocalDate hoy = LocalDate.now(reloj);
        List<Pqrs> abiertos = pqrsRepository.findByEstadoNot(EstadoPqrs.RESUELTA);
        LOG.info("[ALERTAS] Revisando el plazo de {} caso(s) sin resolver", abiertos.size());
        for (Pqrs pqrs : abiertos) {
            try {
                evaluar(pqrs, hoy);
            } catch (RuntimeException e) {
                LOG.error("[ALERTAS] No se pudo evaluar el plazo del caso {}: {}", pqrs.getId(), e.getMessage());
            }
        }
    }

    /** Decide la alerta de un caso: vencido si la fecha límite pasó; próximo si faltan pocos días hábiles. */
    @Transactional
    protected void evaluar(Pqrs pqrs, LocalDate hoy) {
        int restantes = diasHabiles.diasHabilesRestantes(hoy, pqrs.getFechaLimite());
        if (restantes < 0) {
            notificacionService.notificarCasoVencido(pqrs);
        } else if (restantes <= DIAS_PROXIMO) {
            notificacionService.notificarPlazoProximo(pqrs, restantes);
        }
    }
}
