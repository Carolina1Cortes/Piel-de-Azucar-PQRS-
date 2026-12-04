package co.edu.unal.apolo.persistencia;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import co.edu.unal.apolo.dominio.PlantillaRespuesta;

/**
 * CU-05-HU-04 (M3): data.sql carga las 4 plantillas semilla (ids 1 a 4) con INSERT ... WHERE NOT EXISTS,
 * no con MERGE ... KEY(id). Así, al reiniciar la aplicación, lo que el operador edite o inactive en esas
 * plantillas no se revierte, pero una base nueva sí carga las 4.
 *
 * <p>El "reinicio" se simula volviendo a ejecutar las mismas sentencias de carga de las plantillas semilla
 * sobre la base que ya tiene los datos de data.sql (lo que hace Spring en cada arranque).
 */
@DataJpaTest
class PlantillasSemillaReinicioTest {

    @Autowired private PlantillaRespuestaRepository plantillaRepository;
    @Autowired private EntityManager entityManager;

    @Test
    void unaBaseNuevaCargaLasCuatroPlantillasSemilla() {
        // data.sql ya se ejecutó sobre la base en blanco de este test.
        assertThat(plantillaRepository.findAll()).hasSize(4);
        assertThat(plantillaRepository.findByActivaTrue()).hasSize(4);
    }

    @Test
    void noRevierteUnaPlantillaEditadaEInactivadaAlRecargarLosDatosSemilla() {
        PlantillaRespuesta plantilla = plantillaRepository.findById(1L).orElseThrow();
        plantilla.setNombre("Estado de pedido (editada por el operador)");
        plantilla.setActiva(false);
        plantillaRepository.saveAndFlush(plantilla);

        recargarPlantillasSemilla();

        PlantillaRespuesta despues = plantillaRepository.findById(1L).orElseThrow();
        assertThat(despues.getNombre()).isEqualTo("Estado de pedido (editada por el operador)");
        assertThat(despues.isActiva()).isFalse();
        assertThat(plantillaRepository.findAll()).hasSize(4);
    }

    @Test
    void recargaUnaPlantillaSemillaQueElOperadorBorro() {
        plantillaRepository.deleteById(3L);
        plantillaRepository.flush();
        assertThat(plantillaRepository.findById(3L)).isEmpty();

        recargarPlantillasSemilla();

        assertThat(plantillaRepository.findById(3L)).isPresent();
        assertThat(plantillaRepository.findAll()).hasSize(4);
    }

    /**
     * Reproduce el bloque de carga de las plantillas semilla de data.sql (ids 1 a 4). Debe coincidir con las
     * sentencias de src/main/resources/data.sql: insertar cada plantilla solo si su id aún no existe.
     */
    private void recargarPlantillasSemilla() {
        plantillaRepository.flush();
        ejecutar("""
                INSERT INTO plantilla_respuesta (id, nombre, categoria, asunto, cuerpo, palabras_clave, tipo_consulta_id, activa)
                    SELECT 1, 'Estado de pedido', 'PEDIDOS', 'Estado de tu pedido en Piel de Azúcar', 'Hola {nombre}, gracias por escribirnos. Tu pedido está en proceso y te avisaremos apenas salga. Cualquier duda, estamos pendientes.', 'pedido,estado,orden', 1, TRUE
                    WHERE NOT EXISTS (SELECT 1 FROM plantilla_respuesta WHERE id = 1)""");
        ejecutar("""
                INSERT INTO plantilla_respuesta (id, nombre, categoria, asunto, cuerpo, palabras_clave, tipo_consulta_id, activa)
                    SELECT 2, 'Modo de uso', 'PRODUCTOS_USO', 'Cómo usar tu producto', 'Hola {nombre}, te compartimos el modo de uso recomendado: aplica sobre el rostro limpio y seco, y complementa con protector solar durante el día.', 'uso,aplicar,rutina,modo', 11, TRUE
                    WHERE NOT EXISTS (SELECT 1 FROM plantilla_respuesta WHERE id = 2)""");
        ejecutar("""
                INSERT INTO plantilla_respuesta (id, nombre, categoria, asunto, cuerpo, palabras_clave, tipo_consulta_id, activa)
                    SELECT 3, 'Solicitud de cambio o devolución', 'CAMBIOS_DEVOLUCIONES', 'Tu solicitud de cambio o devolución', 'Hola {nombre}, recibimos tu solicitud. Para continuar, cuéntanos el número de pedido y envíanos una foto del producto.', 'cambio,devolucion,devolver', 22, TRUE
                    WHERE NOT EXISTS (SELECT 1 FROM plantilla_respuesta WHERE id = 3)""");
        ejecutar("""
                INSERT INTO plantilla_respuesta (id, nombre, categoria, asunto, cuerpo, palabras_clave, tipo_consulta_id, activa)
                    SELECT 4, 'Agradecimiento por sugerencia o felicitación', 'SUGERENCIAS_FELICITACIONES', '¡Gracias por escribirnos!', 'Hola {nombre}, gracias por tu mensaje. Lo compartiremos con todo el equipo de Piel de Azúcar.', 'gracias,felicitacion,sugerencia', 35, TRUE
                    WHERE NOT EXISTS (SELECT 1 FROM plantilla_respuesta WHERE id = 4)""");
        entityManager.clear();
    }

    private void ejecutar(String sql) {
        entityManager.createNativeQuery(sql).executeUpdate();
    }
}
