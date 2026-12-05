package co.edu.unal.apolo.integracion;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Pruebas del {@link LectorCorreoSimulado} (M14): lee del {@link BuzonSimulado} sin red y, al confirmar, retira
 * el correo de la bandeja. Usa un {@link BuzonSimulado} real (no mock) para comprobar la integración entre ambos.
 */
class LectorCorreoSimuladoTest {

    private BuzonSimulado buzon;
    private LectorCorreoSimulado lector;

    @BeforeEach
    void preparar() {
        buzon = new BuzonSimulado();
        lector = new LectorCorreoSimulado(buzon);
    }

    private CorreoEntrante correo(String messageId) {
        return new CorreoEntrante(messageId, "Ana", "ana@correo.com", "Asunto", "Cuerpo", null, null);
    }

    @Test
    void leeLosCorreosDepositadosEnElBuzon() {
        buzon.depositar(correo("simulado-1"));
        buzon.depositar(correo("simulado-2"));

        List<CorreoEntrante> correos = lector.leerNoVistos();

        assertThat(correos).extracting(CorreoEntrante::messageId).containsExactly("simulado-1", "simulado-2");
    }

    @Test
    void sinCorreosDevuelveListaVacia() {
        assertThat(lector.leerNoVistos()).isEmpty();
    }

    @Test
    void confirmarProcesadoRetiraElCorreoDelBuzon() {
        CorreoEntrante correo = correo("simulado-1");
        buzon.depositar(correo);

        lector.confirmarProcesado(correo);

        assertThat(lector.leerNoVistos()).isEmpty();
    }

    @Test
    void leerNoVistosNoRetiraLosCorreos() {
        buzon.depositar(correo("simulado-1"));

        lector.leerNoVistos();

        assertThat(lector.leerNoVistos()).hasSize(1);
    }
}
