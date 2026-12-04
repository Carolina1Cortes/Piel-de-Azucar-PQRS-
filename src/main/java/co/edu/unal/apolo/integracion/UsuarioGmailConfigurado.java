package co.edu.unal.apolo.integracion;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.StringUtils;

/**
 * Condición propia que se cumple solo cuando {@code apolo.gmail.usuario} trae texto (un usuario no vacío).
 * Hace falta porque {@code @ConditionalOnProperty} no distingue "ausente" de "presente pero vacío": sin
 * {@code havingValue} casa con cualquier valor distinto de {@code false}, incluido el string vacío, que es
 * justo el valor por defecto versionado en {@code application.properties} ({@code apolo.gmail.usuario=}).
 * Con esta condición {@link GmailCanal} se activa únicamente con un usuario no vacío, mientras que el valor
 * vacío o la ausencia dejan activo a {@link CanalSimulado}, de modo que nunca hay dos beans del puerto a la vez.
 */
public class UsuarioGmailConfigurado implements Condition {

    static final String PROPIEDAD_USUARIO = "apolo.gmail.usuario";

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        return StringUtils.hasText(context.getEnvironment().getProperty(PROPIEDAD_USUARIO));
    }
}
