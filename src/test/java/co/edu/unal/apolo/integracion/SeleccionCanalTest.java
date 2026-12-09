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
 * Prueba de selección de beans de los dos puertos ({@link CanalMensajeria} y {@link LectorCorreo}) sin levantar
 * la aplicación completa (M14). Mecanismo: con {@code @Conditional} las condiciones solo se evalúan cuando los
 * beans se registran vía {@code @Configuration}/{@code @Bean} o {@code @ComponentScan}, nunca con {@code withBean}.
 * Por eso se importa una {@link ConfiguracionCanales} que importa las cuatro implementaciones (así se evalúan sus
 * condiciones) y el {@link BuzonSimulado}; los colaboradores de {@link GmailCanal} (JavaMailSender,
 * AlmacenArchivos, AdjuntosPropiedades) se aportan como beans de prueba (mocks o instancias) para que el contexto
 * arranque sin salir a la red.
 * <p>
 * Cubre las cuatro combinaciones de credenciales, todas con <b>exactamente un bean de cada puerto</b>: credenciales
 * vacías, solo usuario y solo clave activan el modo simulado ({@link CanalSimulado} + {@link LectorCorreoSimulado});
 * solo cuando el usuario y la clave de aplicación traen texto se activa el modo Gmail ({@link GmailCanal} +
 * {@link LectorCorreoGmail}). Como los beans simulados usan {@link GmailNoConfigurado} (el negado exacto de
 * {@link GmailConfigurado}), en el cuarto caso sí se apagan y no coexisten con los reales.
 */
class SeleccionCanalTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(ConfiguracionCanales.class);

    @Test
    void sinCredencialesSoloQuedanLosBeansSimulados() {
        runner.run(contexto -> {
            assertThat(contexto).hasSingleBean(CanalMensajeria.class);
            assertThat(contexto).hasSingleBean(CanalSimulado.class);
            assertThat(contexto).doesNotHaveBean(GmailCanal.class);
            assertThat(contexto).hasSingleBean(LectorCorreo.class);
            assertThat(contexto).hasSingleBean(LectorCorreoSimulado.class);
            assertThat(contexto).doesNotHaveBean(LectorCorreoGmail.class);
        });
    }

    @Test
    void conSoloUsuarioSinClaveSoloQuedanLosBeansSimulados() {
        runner.withPropertyValues("apolo.gmail.usuario=prueba@correo.com", "apolo.gmail.clave-aplicacion=")
                .run(contexto -> {
                    assertThat(contexto).hasSingleBean(CanalMensajeria.class);
                    assertThat(contexto).hasSingleBean(CanalSimulado.class);
                    assertThat(contexto).doesNotHaveBean(GmailCanal.class);
                    assertThat(contexto).hasSingleBean(LectorCorreo.class);
                    assertThat(contexto).hasSingleBean(LectorCorreoSimulado.class);
                    assertThat(contexto).doesNotHaveBean(LectorCorreoGmail.class);
                });
    }

    @Test
    void conSoloClaveSinUsuarioSoloQuedanLosBeansSimulados() {
        runner.withPropertyValues("apolo.gmail.usuario=", "apolo.gmail.clave-aplicacion=una-clave")
                .run(contexto -> {
                    assertThat(contexto).hasSingleBean(CanalMensajeria.class);
                    assertThat(contexto).hasSingleBean(CanalSimulado.class);
                    assertThat(contexto).doesNotHaveBean(GmailCanal.class);
                    assertThat(contexto).hasSingleBean(LectorCorreo.class);
                    assertThat(contexto).hasSingleBean(LectorCorreoSimulado.class);
                    assertThat(contexto).doesNotHaveBean(LectorCorreoGmail.class);
                });
    }

    @Test
    void conUsuarioYClaveSoloQuedanLosBeansDeGmail() {
        runner.withPropertyValues("apolo.gmail.usuario=prueba@correo.com", "apolo.gmail.clave-aplicacion=una-clave")
                .run(contexto -> {
                    assertThat(contexto).hasSingleBean(CanalMensajeria.class);
                    assertThat(contexto).hasSingleBean(GmailCanal.class);
                    assertThat(contexto).doesNotHaveBean(CanalSimulado.class);
                    assertThat(contexto).hasSingleBean(LectorCorreo.class);
                    assertThat(contexto).hasSingleBean(LectorCorreoGmail.class);
                    assertThat(contexto).doesNotHaveBean(LectorCorreoSimulado.class);
                });
    }

    /**
     * Importa las cuatro implementaciones de los puertos (así Spring evalúa sus {@code @Conditional}) y el
     * {@link BuzonSimulado} del que depende {@link LectorCorreoSimulado}, más los colaboradores que
     * {@link GmailCanal} necesita, todos como mocks o instancias de prueba (nunca abren red).
     */
    @Configuration(proxyBeanMethods = false)
    @Import({CanalSimulado.class, GmailCanal.class, LectorCorreoSimulado.class, LectorCorreoGmail.class,
            BuzonSimulado.class})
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
