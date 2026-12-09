package co.edu.unal.apolo.presentacion;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.ui.ConcurrentModel;
import org.springframework.ui.Model;

import co.edu.unal.apolo.dominio.Pqrs;

/** Pruebas unitarias del @ControllerAdvice que convierte las excepciones en páginas amables. */
class ManejadorErroresTest {

    private final ManejadorErrores manejador = new ManejadorErrores();

    @Test
    void muestraMensajeClaroCuandoDosOperadoresTomanElMismoCaso() {
        Model model = new ConcurrentModel();

        String vista = manejador.choqueDeConcurrencia(
                new ObjectOptimisticLockingFailureException(Pqrs.class, 1L), model);

        assertThat(vista).isEqualTo("no-encontrado");
        assertThat(model.getAttribute("mensaje"))
                .asString()
                .contains("Otra persona tomo o modifico este caso");
    }
}
