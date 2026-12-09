package co.edu.unal.apolo.persistencia;

import co.edu.unal.apolo.dominio.Categoria;
import co.edu.unal.apolo.dominio.PlantillaRespuesta;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Acceso a datos de PlantillaRespuesta. Spring Data genera la implementación. */
public interface PlantillaRespuestaRepository extends JpaRepository<PlantillaRespuesta, Long> {

    List<PlantillaRespuesta> findByActivaTrue();

    List<PlantillaRespuesta> findByTipoConsultaId(Long tipoConsultaId);

    /** Plantillas activas de un tipo de consulta (CU-02-HU-04): la propuesta de automatización sale de aquí. */
    List<PlantillaRespuesta> findByTipoConsultaIdAndActivaTrue(Long tipoConsultaId);

    List<PlantillaRespuesta> findByCategoriaAndActivaTrue(Categoria categoria);
}
