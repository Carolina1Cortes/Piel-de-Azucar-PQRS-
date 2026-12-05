package co.edu.unal.apolo.integracion;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * Condición propia que es el negado exacto de {@link GmailConfigurado}: se cumple cuando NO están configuradas
 * las dos credenciales de Gmail (falta o viene vacío el usuario, la clave de aplicación, o ambos). Es decir, el
 * modo simulado (M14, CU-01-HU-04).
 * <p>
 * Se usa en {@link CanalSimulado} y {@link LectorCorreoSimulado} en lugar de
 * {@code @ConditionalOnProperty(havingValue = "")}, porque esa anotación no significa "valor vacío" sino "valor
 * presente y distinto de {@code false}": con credenciales reales también casaría y dejaría activos los beans
 * simulados y los reales a la vez. Al delegar en {@link GmailConfigurado} y negar su resultado, exactamente uno
 * de los dos beans de cada puerto queda activo (con ambas credenciales => Gmail; en cualquier otro caso =>
 * simulado), sin duplicar la lógica de {@code hasText}.
 */
public class GmailNoConfigurado implements Condition {

    private final GmailConfigurado gmailConfigurado = new GmailConfigurado();

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        return !gmailConfigurado.matches(context, metadata);
    }
}
