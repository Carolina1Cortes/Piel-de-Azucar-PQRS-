package co.edu.unal.apolo.servicios;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import co.edu.unal.apolo.persistencia.AdjuntoRepository;
import co.edu.unal.apolo.persistencia.PlantillaRespuestaRepository;

/** Eliminar una plantilla contra el esquema real: la restricción ck_adjunto_dueno no permite dejar adjuntos sin dueño. */
@DataJpaTest
@Import(PlantillaService.class)
class PlantillaServicePersistenciaTest {

    @Autowired private PlantillaService plantillaService;
    @Autowired private PlantillaRespuestaRepository plantillaRepository;
    @Autowired private AdjuntoRepository adjuntoRepository;

    @Test
    void eliminaUnaPlantillaConAdjuntosSinViolarLasRestricciones() {
        // La plantilla semilla 2 ("Modo de uso") tiene un adjunto.
        assertThat(adjuntoRepository.findByPlantillaId(2L)).isNotEmpty();

        plantillaService.eliminar(2L);
        plantillaRepository.flush();

        assertThat(plantillaRepository.existsById(2L)).isFalse();
        assertThat(adjuntoRepository.findByPlantillaId(2L)).isEmpty();
    }
}
