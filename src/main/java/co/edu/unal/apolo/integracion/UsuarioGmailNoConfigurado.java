package co.edu.unal.apolo.integracion;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * Condición propia que es el negado exacto de {@link UsuarioGmailConfigurado}: se cumple cuando
 * {@code apolo.gmail.usuario} NO trae texto (ausente, vacío o solo espacios).
 * <p>
 * Se usa en {@link CanalSimulado} en lugar de {@code @ConditionalOnProperty(havingValue = "")}, porque esa
 * anotación no significa "valor igual a vacío" sino "valor presente y distinto de {@code false}": con un
 * usuario real ({@code apolo.gmail.usuario=real@x.com}) también casaría y dejaría activos CanalSimulado y
 * {@link GmailCanal} a la vez. Al delegar en {@link UsuarioGmailConfigurado} y negar su resultado, exactamente
 * uno de los dos beans del puerto queda activo en las cuatro filas (ausente/vacío/espacios => Simulado;
 * no vacío => Gmail), sin duplicar la lógica de {@code hasText} (CU-02-HU-03).
 */
public class UsuarioGmailNoConfigurado implements Condition {

    private final UsuarioGmailConfigurado usuarioConfigurado = new UsuarioGmailConfigurado();

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        return !usuarioConfigurado.matches(context, metadata);
    }
}
