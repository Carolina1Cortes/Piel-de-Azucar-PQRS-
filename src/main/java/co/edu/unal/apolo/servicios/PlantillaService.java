package co.edu.unal.apolo.servicios;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import co.edu.unal.apolo.dominio.Categoria;
import co.edu.unal.apolo.dominio.PlantillaRespuesta;
import co.edu.unal.apolo.dominio.TipoConsulta;
import co.edu.unal.apolo.dominio.VariablePlantilla;
import co.edu.unal.apolo.persistencia.AdjuntoRepository;
import co.edu.unal.apolo.persistencia.PlantillaRespuestaRepository;
import co.edu.unal.apolo.persistencia.TipoConsultaRepository;

/**
 * Administración de las plantillas de respuesta (CU-05-HU-01). Solo el Líder de Servicio (rol Admin) llega aquí; la
 * restricción está en SeguridadConfig. Las plantillas se leen siempre de la base de datos, sin caché.
 */
@Service
public class PlantillaService {

    /** Todo texto sin espacios entre llaves se toma como variable dinámica, para detectar las mal escritas. */
    private static final Pattern PATRON_VARIABLE = Pattern.compile("\\{([^{}\\s]*)}");

    private static final Set<String> CLAVES_PERMITIDAS = Arrays.stream(VariablePlantilla.values())
            .map(VariablePlantilla::getClave)
            .collect(Collectors.toUnmodifiableSet());

    private final PlantillaRespuestaRepository plantillaRepository;
    private final AdjuntoRepository adjuntoRepository;
    private final TipoConsultaRepository tipoConsultaRepository;

    public PlantillaService(PlantillaRespuestaRepository plantillaRepository, AdjuntoRepository adjuntoRepository,
                            TipoConsultaRepository tipoConsultaRepository) {
        this.plantillaRepository = plantillaRepository;
        this.adjuntoRepository = adjuntoRepository;
        this.tipoConsultaRepository = tipoConsultaRepository;
    }

    /** Todas las plantillas, agrupadas por categoría y luego por título. */
    @Transactional(readOnly = true)
    public List<PlantillaRespuesta> listar() {
        return listar(null);
}

    /** Plantillas filtradas por estado: true solo las activas, false solo las inactivas, null todas. */
    @Transactional(readOnly = true)
    public List<PlantillaRespuesta> listar(Boolean activa) {
        List<PlantillaRespuesta> plantillas = plantillaRepository.findAll(Sort.by("categoria", "nombre"));
        if (activa == null) {
            return plantillas;
    }
    return plantillas.stream()
            .filter(plantilla -> plantilla.isActiva() == activa)
            .toList();
}

    /** Tipos de consulta a los que se puede asociar una plantilla. */
    @Transactional(readOnly = true)
    public List<TipoConsulta> listarTiposConsulta() {
        return tipoConsultaRepository.findAll(Sort.by("id"));
    }

    @Transactional(readOnly = true)
    public PlantillaRespuesta obtener(Long id) {
        return buscar(id);
    }

    /**
     * Las plantillas nuevas quedan activas. El tipo de consulta es opcional: es lo que permite sugerir la plantilla
     * en los casos de ese tipo.
     */
    @Transactional
    public PlantillaRespuesta crear(String nombre, Categoria categoria, Long tipoConsultaId, String asunto,
                                    String cuerpo, String palabrasClave) {
        PlantillaRespuesta plantilla = new PlantillaRespuesta();
        plantilla.setActiva(true);
        aplicar(plantilla, nombre, categoria, tipoConsultaId, asunto, cuerpo, palabrasClave);
        return plantillaRepository.save(plantilla);
    }

    @Transactional
    public PlantillaRespuesta actualizar(Long id, String nombre, Categoria categoria, Long tipoConsultaId,
                                         String asunto, String cuerpo, String palabrasClave) {
        PlantillaRespuesta plantilla = buscar(id);
        aplicar(plantilla, nombre, categoria, tipoConsultaId, asunto, cuerpo, palabrasClave);
        return plantillaRepository.save(plantilla);
    }
    /** Oculta la plantilla a los agentes sin borrarla: el historial de los casos donde se usó queda intacto. */
    @Transactional
    public PlantillaRespuesta inactivar(Long id) {
        return cambiarEstado(id, false);
    }

    /** Vuelve a dejar la plantilla disponible para los agentes. */
    @Transactional
    public PlantillaRespuesta reactivar(Long id) {
        return cambiarEstado(id, true);
    }   

    private PlantillaRespuesta cambiarEstado(Long id, boolean activa) {
        PlantillaRespuesta plantilla = buscar(id);
        if (plantilla.isActiva() == activa) {
            throw new ReglaNegocioException(activa ? "La plantilla ya está activa" : "La plantilla ya está inactiva");
        }
        plantilla.setActiva(activa);
        return plantillaRepository.save(plantilla);
    }
    /** Borra la plantilla junto con los registros de sus adjuntos (un adjunto no puede quedar sin dueño). */
    @Transactional
    public void eliminar(Long id) {
        PlantillaRespuesta plantilla = buscar(id);
        adjuntoRepository.deleteAll(adjuntoRepository.findByPlantillaId(id));
        plantillaRepository.delete(plantilla);
    }

    private void aplicar(PlantillaRespuesta plantilla, String nombre, Categoria categoria, Long tipoConsultaId,
                         String asunto, String cuerpo, String palabrasClave) {
        exigirTexto(nombre, "El título de la plantilla es obligatorio");
        if (categoria == null) {
            throw new ReglaNegocioException("Debe elegir una categoría para la plantilla");
        }
        exigirTexto(asunto, "El asunto de la plantilla es obligatorio");
        exigirTexto(cuerpo, "El cuerpo de la plantilla es obligatorio");
        exigirVariablesConocidas(asunto, "asunto");
        exigirVariablesConocidas(cuerpo, "cuerpo");
        TipoConsulta tipoConsulta = tipoConsultaId == null ? null : tipoConsultaRepository.findById(tipoConsultaId)
                .orElseThrow(() -> new ReglaNegocioException("El tipo de consulta elegido no existe"));

        plantilla.setNombre(nombre.strip());
        plantilla.setCategoria(categoria);
        plantilla.setTipoConsulta(tipoConsulta);
        plantilla.setAsunto(asunto.strip());
        plantilla.setCuerpo(cuerpo.strip());
        plantilla.setPalabrasClave(palabrasClave == null || palabrasClave.isBlank() ? null : palabrasClave.strip());
    }

    /** Una variable mal escrita llegaría tal cual a la persona cliente, por eso se rechaza al guardar. */
    private void exigirVariablesConocidas(String texto, String campo) {
        List<String> desconocidas = variablesUsadas(texto).stream()
                .filter(variable -> !CLAVES_PERMITIDAS.contains(variable))
                .map(variable -> "{" + variable + "}")
                .toList();
        if (!desconocidas.isEmpty()) {
            String permitidas = Arrays.stream(VariablePlantilla.values())
                    .map(VariablePlantilla::getMarcador)
                    .collect(Collectors.joining(", "));
            throw new ReglaNegocioException("El " + campo + " usa variables que no existen: "
                    + String.join(", ", desconocidas) + ". Las variables disponibles son: " + permitidas);
        }
    }

    /** Variables dinámicas que aparecen en el texto, en el orden en que se escribieron y sin repetir. */
    private Set<String> variablesUsadas(String texto) {
        Set<String> variables = new LinkedHashSet<>();
        Matcher coincidencia = PATRON_VARIABLE.matcher(texto);
        while (coincidencia.find()) {
            variables.add(coincidencia.group(1));
        }
        return variables;
    }

    private PlantillaRespuesta buscar(Long id) {
        return plantillaRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Plantilla de respuesta", id));
    }

    private void exigirTexto(String valor, String mensaje) {
        if (valor == null || valor.isBlank()) {
            throw new ReglaNegocioException(mensaje);
        }
    }
}
