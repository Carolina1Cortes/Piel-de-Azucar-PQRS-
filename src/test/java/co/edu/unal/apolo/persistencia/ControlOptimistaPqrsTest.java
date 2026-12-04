package co.edu.unal.apolo.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import co.edu.unal.apolo.dominio.Pqrs;

/**
 * Comprueba contra el esquema real de H2 (schema.sql + data.sql) que el control optimista
 * con @Version + la columna pqrs.version funciona: al guardar una PQRS con version
 * desactualizada se lanza ObjectOptimisticLockingFailureException (CU-03-HU-07).
 */
@DataJpaTest
class ControlOptimistaPqrsTest {

    @Autowired private PqrsRepository pqrsRepository;
    @Autowired private TestEntityManager entityManager;

    @Test
    void lanzaChoqueCuandoDosOperadoresGuardanElMismoCasoConVersionDesactualizada() {
        // Un operador carga el caso y obtiene una copia 'vieja' con la version original.
        Pqrs copiaVieja = pqrsRepository.findById(1L).orElseThrow();
        long versionInicial = copiaVieja.getVersion();
        entityManager.detach(copiaVieja);

        // Otro operador carga, modifica y guarda el mismo caso: la version en BD sube.
        Pqrs copiaActual = pqrsRepository.findById(1L).orElseThrow();
        copiaActual.setAsunto("Modificado por el primer operador");
        pqrsRepository.saveAndFlush(copiaActual);
        entityManager.clear();

        assertThat(copiaActual.getVersion()).isGreaterThan(versionInicial);

        // El segundo operador guarda su copia vieja: debe chocar por version desactualizada.
        copiaVieja.setAsunto("Modificado por el segundo operador");
        assertThatThrownBy(() -> pqrsRepository.saveAndFlush(copiaVieja))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }
}
