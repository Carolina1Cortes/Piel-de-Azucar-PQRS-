package co.edu.unal.apolo.integracion;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Prueba unitaria directa del {@link GmailNoConfigurado} (M14): es el negado exacto de {@link GmailConfigurado}.
 * Debe cumplirse (true) en modo simulado (sin credenciales, solo usuario o solo clave) y NO cumplirse (false)
 * cuando el usuario y la clave de aplicación traen texto. Así se garantiza exactamente un bean de cada puerto.
 */
class GmailNoConfiguradoTest {

    private final GmailNoConfigurado condicion = new GmailNoConfigurado();
    private final AnnotatedTypeMetadata metadata = mock(AnnotatedTypeMetadata.class);

    @Test
    void seCumpleSinCredenciales() {
        assertThat(condicion.matches(contextoCon(null, null), metadata)).isTrue();
    }

    @Test
    void seCumpleConSoloUsuario() {
        assertThat(condicion.matches(contextoCon("prueba@correo.com", ""), metadata)).isTrue();
    }

    @Test
    void seCumpleConSoloClave() {
        assertThat(condicion.matches(contextoCon("", "una-clave"), metadata)).isTrue();
    }

    @Test
    void noSeCumpleConUsuarioYClave() {
        assertThat(condicion.matches(contextoCon("prueba@correo.com", "una-clave"), metadata)).isFalse();
    }

    private ConditionContext contextoCon(String usuario, String clave) {
        Environment environment = mock(Environment.class);
        when(environment.getProperty(GmailConfigurado.PROPIEDAD_USUARIO)).thenReturn(usuario);
        when(environment.getProperty(GmailConfigurado.PROPIEDAD_CLAVE)).thenReturn(clave);
        ConditionContext contexto = mock(ConditionContext.class);
        when(contexto.getEnvironment()).thenReturn(environment);
        return contexto;
    }
}
