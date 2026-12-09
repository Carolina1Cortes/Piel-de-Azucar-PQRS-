package co.edu.unal.apolo.integracion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Pruebas del {@link BuzonSimulado} (M14): la bandeja en memoria guarda los correos depositados, los devuelve
 * como copia y los retira al confirmarlos. No usa Spring ni red.
 */
class BuzonSimuladoTest {

    private BuzonSimulado buzon;

    @BeforeEach
    void preparar() {
        buzon = new BuzonSimulado();
    }

    private CorreoEntrante correo(String messageId) {
        return new CorreoEntrante(messageId, "Ana", "ana@correo.com", "Asunto", "Cuerpo", null, null);
    }

    @Test
    void guardaLosCorreosDepositadosYLosDevuelve() {
        buzon.depositar(correo("simulado-1"));
        buzon.depositar(correo("simulado-2"));

        assertThat(buzon.pendientes()).extracting(CorreoEntrante::messageId)
                .containsExactly("simulado-1", "simulado-2");
    }

    @Test
    void confirmarRetiraSoloElCorreoIndicado() {
        buzon.depositar(correo("simulado-1"));
        buzon.depositar(correo("simulado-2"));

        buzon.confirmar(correo("simulado-1"));

        assertThat(buzon.pendientes()).extracting(CorreoEntrante::messageId).containsExactly("simulado-2");
    }

    @Test
    void laListaDePendientesEsUnaCopiaInmutable() {
        buzon.depositar(correo("simulado-1"));

        assertThatThrownBy(() -> buzon.pendientes().add(correo("simulado-2")))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void rechazaDepositarUnCorreoSinMessageId() {
        assertThatThrownBy(() -> buzon.depositar(correo("  ")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> buzon.depositar(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void confirmarUnCorreoNuloOSinIdNoFalla() {
        buzon.depositar(correo("simulado-1"));

        buzon.confirmar(null);
        buzon.confirmar(correo("   "));

        assertThat(buzon.pendientes()).hasSize(1);
    }
}
