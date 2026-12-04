package co.edu.unal.apolo.integracion;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Prueba unitaria directa del {@link UsuarioGmailNoConfigurado}: confirma que es el negado exacto de
 * {@link UsuarioGmailConfigurado}. Debe cumplirse (true) cuando {@code apolo.gmail.usuario} está ausente,
 * vacío o solo con espacios, y NO cumplirse (false) cuando trae texto. Si alguien revirtiera el negado,
 * los tres primeros casos pasarían a false y el último a true, y esta prueba fallaría. Así se garantiza que
 * exactamente uno de los dos beans del puerto queda activo en las cuatro filas (nunca dos a la vez).
 */
class UsuarioGmailNoConfiguradoTest {

    private final UsuarioGmailNoConfigurado condicion = new UsuarioGmailNoConfigurado();
    private final AnnotatedTypeMetadata metadata = mock(AnnotatedTypeMetadata.class);

    @Test
    void seCumpleCuandoLaPropiedadEstaAusente() {
        assertThat(condicion.matches(contextoCon(null), metadata)).isTrue();
    }

    @Test
    void seCumpleCuandoLaPropiedadEstaPresentePeroVacia() {
        assertThat(condicion.matches(contextoCon(""), metadata)).isTrue();
    }

    @Test
    void seCumpleCuandoLaPropiedadSoloTieneEspacios() {
        assertThat(condicion.matches(contextoCon("   "), metadata)).isTrue();
    }

    @Test
    void noSeCumpleCuandoLaPropiedadTraeUnUsuario() {
        assertThat(condicion.matches(contextoCon("prueba@correo.com"), metadata)).isFalse();
    }

    private ConditionContext contextoCon(String valorUsuario) {
        Environment environment = mock(Environment.class);
        when(environment.getProperty(UsuarioGmailConfigurado.PROPIEDAD_USUARIO)).thenReturn(valorUsuario);
        ConditionContext contexto = mock(ConditionContext.class);
        when(contexto.getEnvironment()).thenReturn(environment);
        return contexto;
    }
}
