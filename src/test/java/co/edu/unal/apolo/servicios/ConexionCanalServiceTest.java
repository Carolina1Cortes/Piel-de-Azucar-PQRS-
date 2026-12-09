package co.edu.unal.apolo.servicios;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import co.edu.unal.apolo.integracion.ModoCanal;

/**
 * Pruebas de {@link ConexionCanalService} (M14): el modo es Gmail solo con usuario y clave; en cualquier otro
 * caso es simulado. Nunca expone la clave; la cuenta solo se muestra en modo Gmail.
 */
class ConexionCanalServiceTest {

    @Test
    void sinCredencialesElModoEsSimuladoYNoHayCuenta() {
        ConexionCanalService servicio = new ConexionCanalService("", "");

        assertThat(servicio.modo()).isEqualTo(ModoCanal.SIMULADO);
        assertThat(servicio.cuenta()).isEmpty();
    }

    @Test
    void conSoloUsuarioElModoEsSimulado() {
        ConexionCanalService servicio = new ConexionCanalService("cuenta@gmail.com", "");

        assertThat(servicio.modo()).isEqualTo(ModoCanal.SIMULADO);
        assertThat(servicio.cuenta()).isEmpty();
    }

    @Test
    void conSoloClaveElModoEsSimulado() {
        ConexionCanalService servicio = new ConexionCanalService("", "una-clave");

        assertThat(servicio.modo()).isEqualTo(ModoCanal.SIMULADO);
        assertThat(servicio.cuenta()).isEmpty();
    }

    @Test
    void conUsuarioYClaveElModoEsGmailYExponeLaCuentaNoLaClave() {
        ConexionCanalService servicio = new ConexionCanalService("cuenta@gmail.com", "una-clave");

        assertThat(servicio.modo()).isEqualTo(ModoCanal.GMAIL);
        assertThat(servicio.cuenta()).isEqualTo("cuenta@gmail.com");
    }

    @Test
    void ignoraEspaciosEnLasCredenciales() {
        ConexionCanalService servicio = new ConexionCanalService("  ", "   ");

        assertThat(servicio.modo()).isEqualTo(ModoCanal.SIMULADO);
    }
}
