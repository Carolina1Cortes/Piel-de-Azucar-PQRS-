package co.edu.unal.apolo.integracion;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Prueba unitaria directa del {@link GmailConfigurado} (M14): solo se cumple cuando el usuario Y la clave de
 * aplicación traen texto. Cubre las cuatro combinaciones de credenciales para garantizar que los beans reales de
 * Gmail se activan únicamente con las dos presentes.
 */
class GmailConfiguradoTest {

    private final GmailConfigurado condicion = new GmailConfigurado();
    private final AnnotatedTypeMetadata metadata = mock(AnnotatedTypeMetadata.class);

    @Test
    void noSeCumpleSinCredenciales() {
        assertThat(condicion.matches(contextoCon(null, null), metadata)).isFalse();
    }

    @Test
    void noSeCumpleConSoloUsuario() {
        assertThat(condicion.matches(contextoCon("prueba@correo.com", ""), metadata)).isFalse();
    }

    @Test
    void noSeCumpleConSoloClave() {
        assertThat(condicion.matches(contextoCon("   ", "una-clave"), metadata)).isFalse();
    }

    @Test
    void seCumpleConUsuarioYClave() {
        assertThat(condicion.matches(contextoCon("prueba@correo.com", "una-clave"), metadata)).isTrue();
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
