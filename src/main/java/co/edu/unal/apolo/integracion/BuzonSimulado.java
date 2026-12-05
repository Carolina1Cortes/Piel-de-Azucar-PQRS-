package co.edu.unal.apolo.integracion;

import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Bandeja de entrada en memoria del modo simulado (M14, CU-01-HU-04). Guarda los {@link CorreoEntrante} que
 * deposita el simulador hasta que {@link LectorCorreoSimulado} los entrega a la capa de servicios y los confirma
 * como procesados. Así el camino del simulador es el mismo que el de Gmail: depositar en la bandeja y leer del
 * puerto {@link LectorCorreo}, en vez de crear la PQRS directamente.
 * <p>
 * Es seguro entre hilos ({@link ConcurrentLinkedQueue}) porque el hilo de la petición web que deposita y el
 * proceso de recepción pueden coincidir; no sale a la red y siempre existe como bean (en los dos modos), aunque
 * solo lo usa {@link LectorCorreoSimulado}.
 */
@Component
public class BuzonSimulado {

    private final ConcurrentLinkedQueue<CorreoEntrante> correos = new ConcurrentLinkedQueue<>();

    /**
     * Deposita un correo simulado en la bandeja. El {@code messageId} debe venir con texto (el simulador usa el
     * prefijo {@code simulado-}) porque la recepción deduplica y confirma la lectura por ese identificador.
     */
    public void depositar(CorreoEntrante correo) {
        if (correo == null || !StringUtils.hasText(correo.messageId())) {
            throw new IllegalArgumentException("El correo simulado necesita un Message-ID para la bandeja");
        }
        correos.add(correo);
    }

    /** Devuelve una copia inmutable de los correos aún no confirmados, sin quitarlos de la bandeja. */
    public List<CorreoEntrante> pendientes() {
        return List.copyOf(correos);
    }

    /** Quita de la bandeja el correo ya procesado, identificado por su Message-ID. */
    public void confirmar(CorreoEntrante correo) {
        if (correo == null || !StringUtils.hasText(correo.messageId())) {
            return;
        }
        correos.removeIf(pendiente -> correo.messageId().equals(pendiente.messageId()));
    }
}
