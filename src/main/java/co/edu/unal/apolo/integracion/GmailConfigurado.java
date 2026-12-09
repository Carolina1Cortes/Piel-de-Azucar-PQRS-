package co.edu.unal.apolo.integracion;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.StringUtils;

/**
 * Condición única del interruptor de canal (M14, CU-01-HU-04, CU-02-HU-03): se cumple solo cuando
 * {@code apolo.gmail.usuario} <b>y</b> {@code apolo.gmail.clave-aplicacion} traen texto (ambas no vacías).
 * Reemplaza a las antiguas {@code UsuarioGmailConfigurado}/{@code UsuarioGmailNoConfigurado}, que solo miraban
 * el usuario: pegar la cuenta y la clave de aplicación activa el modo Gmail (SMTP para enviar e IMAP para
 * recibir) y borrar cualquiera de las dos vuelve al modo simulado.
 * <p>
 * Hace falta una condición propia porque {@code @ConditionalOnProperty} no distingue "ausente" de "presente
 * pero vacío" ni permite exigir dos propiedades con texto a la vez: sin {@code havingValue} casa con cualquier
 * valor distinto de {@code false}, incluido el string vacío que es el valor por defecto versionado en
 * {@code application.properties} ({@code apolo.gmail.usuario=} y {@code apolo.gmail.clave-aplicacion=}). Con
 * esta condición los beans reales de Gmail ({@link GmailCanal}, {@link LectorCorreoGmail}) se activan solo con
 * ambas credenciales; en cualquier otro caso quedan activos los simulados ({@link CanalSimulado},
 * {@link LectorCorreoSimulado}), de modo que nunca hay dos beans del mismo puerto a la vez.
 */
public class GmailConfigurado implements Condition {

    static final String PROPIEDAD_USUARIO = "apolo.gmail.usuario";
    static final String PROPIEDAD_CLAVE = "apolo.gmail.clave-aplicacion";

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        return StringUtils.hasText(context.getEnvironment().getProperty(PROPIEDAD_USUARIO))
                && StringUtils.hasText(context.getEnvironment().getProperty(PROPIEDAD_CLAVE));
    }
}
