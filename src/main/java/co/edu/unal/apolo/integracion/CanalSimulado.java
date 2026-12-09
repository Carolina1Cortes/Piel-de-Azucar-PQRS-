package co.edu.unal.apolo.integracion;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

import co.edu.unal.apolo.dominio.Adjunto;
import co.edu.unal.apolo.dominio.Mensaje;

/**
 * Canal de prueba: no sale a internet, solo deja el envío en el log.
 * Permite que la aplicación sea útil sin credenciales de Gmail.
 * Es el único bean de {@link CanalMensajeria} activo en el modo simulado, es decir cuando NO están configuradas
 * las dos credenciales de Gmail, gracias a {@link GmailNoConfigurado} (el negado exacto de
 * {@link GmailConfigurado}, que verifica que el usuario y la clave de aplicación traigan texto).
 * No se usa {@code @ConditionalOnProperty(havingValue = "")} porque esa anotación casa con cualquier valor
 * presente distinto de {@code false} (incluido un usuario real), lo que activaría este bean junto con
 * {@link GmailCanal}. Al usar el negado exacto, exactamente uno de los dos beans del puerto queda activo en
 * todas las filas: con las dos credenciales se activa {@link GmailCanal} y aquí no, de modo que nunca hay dos
 * beans a la vez (CU-01-HU-04, CU-02-HU-03).
 */
@Component
@Conditional(GmailNoConfigurado.class)
public class CanalSimulado implements CanalMensajeria {

    private static final Logger LOG = LoggerFactory.getLogger(CanalSimulado.class);

    @Override
    public void enviar(Mensaje mensaje, List<Adjunto> adjuntos) {
        LOG.info("[CANAL SIMULADO] Mensaje '{}' enviado a la persona cliente de la PQRS {} con {} adjunto(s) {}",
                mensaje.getAsunto(), mensaje.getPqrs().getId(), adjuntos.size(),
                adjuntos.stream().map(Adjunto::getNombreArchivo).toList());
    }
}
