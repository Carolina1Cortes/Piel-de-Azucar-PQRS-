package co.edu.unal.apolo.integracion;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import co.edu.unal.apolo.dominio.Adjunto;
import co.edu.unal.apolo.dominio.Mensaje;

/**
 * Canal de prueba: no sale a internet, solo deja el envío en el log.
 * Permite que la aplicación sea útil sin credenciales de Gmail.
 * Es el único bean de {@link CanalMensajeria} activo cuando {@code apolo.gmail.usuario} está vacío o ausente:
 * {@code havingValue=""} casa con el valor vacío (el default versionado en {@code application.properties})
 * y {@code matchIfMissing=true} cubre la ausencia. Cuando esa propiedad trae un usuario no vacío se activa
 * {@link GmailCanal} (vía {@link UsuarioGmailConfigurado}) en su lugar, de modo que nunca hay dos beans a la vez (CU-02-HU-03).
 */
@Component
@ConditionalOnProperty(name = "apolo.gmail.usuario", havingValue = "", matchIfMissing = true)
public class CanalSimulado implements CanalMensajeria {

    private static final Logger LOG = LoggerFactory.getLogger(CanalSimulado.class);

    @Override
    public void enviar(Mensaje mensaje, List<Adjunto> adjuntos) {
        LOG.info("[CANAL SIMULADO] Mensaje '{}' enviado a la persona cliente de la PQRS {} con {} adjunto(s) {}",
                mensaje.getAsunto(), mensaje.getPqrs().getId(), adjuntos.size(),
                adjuntos.stream().map(Adjunto::getNombreArchivo).toList());
    }
}
