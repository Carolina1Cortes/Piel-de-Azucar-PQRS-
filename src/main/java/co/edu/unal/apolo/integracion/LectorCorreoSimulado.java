package co.edu.unal.apolo.integracion;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

/**
 * Lector de entrada del modo simulado (M14, CU-01-HU-04): implementación de {@link LectorCorreo} que no sale a
 * internet y lee los correos que el simulador depositó en el {@link BuzonSimulado}. Es el único bean del puerto
 * activo cuando no hay credenciales de Gmail ({@link GmailNoConfigurado}); con las dos credenciales se activa
 * {@link LectorCorreoGmail} en su lugar, de modo que nunca hay dos beans del puerto a la vez.
 * <p>
 * Igual que el lector real, la lectura es en dos fases: {@link #leerNoVistos()} solo lee (no quita de la
 * bandeja) y {@link #confirmarProcesado(CorreoEntrante)} quita el correo de la bandeja después de que el
 * servicio lo procesó con éxito, de modo que un fallo lo deja pendiente para reintentarlo.
 */
@Component
@Conditional(GmailNoConfigurado.class)
public class LectorCorreoSimulado implements LectorCorreo {

    private static final Logger LOG = LoggerFactory.getLogger(LectorCorreoSimulado.class);

    private final BuzonSimulado buzon;

    public LectorCorreoSimulado(BuzonSimulado buzon) {
        this.buzon = buzon;
    }

    @Override
    public List<CorreoEntrante> leerNoVistos() {
        List<CorreoEntrante> pendientes = buzon.pendientes();
        LOG.info("[BUZON SIMULADO] {} correo(s) pendiente(s) en la bandeja en memoria", pendientes.size());
        return pendientes;
    }

    @Override
    public void confirmarProcesado(CorreoEntrante correo) {
        buzon.confirmar(correo);
        if (correo != null) {
            LOG.info("[BUZON SIMULADO] Correo {} confirmado y retirado de la bandeja", correo.messageId());
        }
    }
}
