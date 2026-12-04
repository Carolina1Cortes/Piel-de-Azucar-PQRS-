package co.edu.unal.apolo.integracion;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Prueba unitaria directa del {@link UsuarioGmailConfigurado}: confirma que distingue "presente pero vacío"
 * (el default del repositorio) de "presente con texto". El caso vacío NO debe cumplir la condición, para que
 * con la configuración por defecto solo quede activo {@link CanalSimulado} y nunca dos beans del puerto.
 */
class UsuarioGmailConfiguradoTest {

    private final UsuarioGmailConfigurado condicion = new UsuarioGmailConfigurado();
    private final AnnotatedTypeMetadata metadata = mock(AnnotatedTypeMetadata.class);

    @Test
    void noSeCumpleCuandoLaPropiedadEstaAusente() {
        assertThat(condicion.matches(contextoCon(null), metadata)).isFalse();
    }

    @Test
    void noSeCumpleCuandoLaPropiedadEstaPresentePeroVacia() {
        assertThat(condicion.matches(contextoCon(""), metadata)).isFalse();
    }

    @Test
    void noSeCumpleCuandoLaPropiedadSoloTieneEspacios() {
        assertThat(condicion.matches(contextoCon("   "), metadata)).isFalse();
    }

    @Test
    void seCumpleCuandoLaPropiedadTraeUnUsuario() {
        assertThat(condicion.matches(contextoCon("prueba@correo.com"), metadata)).isTrue();
    }

    private ConditionContext contextoCon(String valorUsuario) {
        Environment environment = mock(Environment.class);
        when(environment.getProperty(UsuarioGmailConfigurado.PROPIEDAD_USUARIO)).thenReturn(valorUsuario);
        ConditionContext contexto = mock(ConditionContext.class);
        when(contexto.getEnvironment()).thenReturn(environment);
        return contexto;
    }
}
