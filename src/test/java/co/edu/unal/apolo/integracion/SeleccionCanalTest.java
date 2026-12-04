package co.edu.unal.apolo.integracion;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.util.unit.DataSize;

import co.edu.unal.apolo.configuracion.AdjuntosPropiedades;

/**
 * Prueba de selección de beans del puerto {@link CanalMensajeria} sin levantar la aplicación completa.
 * Mecanismo: con {@code @Conditional} las condiciones solo se evalúan cuando los beans se registran
 * vía {@code @Configuration}/{@code @Bean} o {@code @ComponentScan}, nunca con {@code withBean}. Por eso se importa
 * una {@link ConfiguracionCanales} que importa CanalSimulado y GmailCanal (así se evalúan sus condiciones);
 * los colaboradores de GmailCanal (JavaMailSender, AlmacenArchivos, AdjuntosPropiedades) se aportan como beans
 * de prueba (mocks o instancias) para que el contexto arranque sin salir a la red.
 * <p>
 * Cubre las cuatro filas del interruptor (todas con un único bean de {@link CanalMensajeria}): usuario ausente,
 * vacío o solo con espacios => solo {@link CanalSimulado}; usuario no vacío => solo {@link GmailCanal}. Como
 * {@link CanalSimulado} usa {@link UsuarioGmailNoConfigurado} (el negado exacto de {@link UsuarioGmailConfigurado}),
 * en la cuarta fila sí se apaga y no coexiste con {@link GmailCanal}.
 */
class SeleccionCanalTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(ConfiguracionCanales.class);

    @Test
    void sinUsuarioDeGmailSoloQuedaElCanalSimulado() {
        runner.run(contexto -> {
            assertThat(contexto).hasSingleBean(CanalMensajeria.class);
            assertThat(contexto).hasSingleBean(CanalSimulado.class);
            assertThat(contexto).doesNotHaveBean(GmailCanal.class);
        });
    }

    @Test
    void conUsuarioDeGmailVacioSoloQuedaElCanalSimulado() {
        runner.withPropertyValues("apolo.gmail.usuario=").run(contexto -> {
            assertThat(contexto).hasSingleBean(CanalMensajeria.class);
            assertThat(contexto).hasSingleBean(CanalSimulado.class);
            assertThat(contexto).doesNotHaveBean(GmailCanal.class);
        });
    }

    @Test
    void conUsuarioDeGmailEnBlancoSoloQuedaElCanalSimulado() {
        runner.withPropertyValues("apolo.gmail.usuario=   ").run(contexto -> {
            assertThat(contexto).hasSingleBean(CanalMensajeria.class);
            assertThat(contexto).hasSingleBean(CanalSimulado.class);
            assertThat(contexto).doesNotHaveBean(GmailCanal.class);
        });
    }

    @Test
    void conUsuarioDeGmailNoVacioSoloQuedaGmailCanal() {
        runner.withPropertyValues("apolo.gmail.usuario=prueba@correo.com").run(contexto -> {
            assertThat(contexto).hasSingleBean(CanalMensajeria.class);
            assertThat(contexto).hasSingleBean(GmailCanal.class);
            assertThat(contexto).doesNotHaveBean(CanalSimulado.class);
        });
    }

    /**
     * Importa CanalSimulado y GmailCanal como clases de componente (así Spring evalúa sus {@code @Conditional})
     * y aporta los colaboradores que GmailCanal necesita, todos como mocks o instancias de prueba (nunca abren red).
     */
    @Configuration(proxyBeanMethods = false)
    @Import({CanalSimulado.class, GmailCanal.class})
    static class ConfiguracionCanales {

        @Bean
        AlmacenArchivos almacenArchivos() {
            return mock(AlmacenArchivos.class);
        }

        @Bean
        JavaMailSender javaMailSender() {
            return mock(JavaMailSender.class);
        }

        @Bean
        AdjuntosPropiedades adjuntosPropiedades() {
            return new AdjuntosPropiedades(Map.of("gmail", DataSize.ofMegabytes(10)));
        }
    }
}
