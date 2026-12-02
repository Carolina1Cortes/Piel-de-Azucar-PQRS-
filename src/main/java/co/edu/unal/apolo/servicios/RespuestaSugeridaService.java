package co.edu.unal.apolo.servicios;

import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import co.edu.unal.apolo.dominio.Adjunto;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.PlantillaRespuesta;
import co.edu.unal.apolo.integracion.AlmacenArchivos;
import co.edu.unal.apolo.persistencia.AdjuntoRepository;
import co.edu.unal.apolo.persistencia.PlantillaRespuestaRepository;
import co.edu.unal.apolo.persistencia.PqrsRepository;

/**
 * Respuesta sugerida para un caso y precarga de sus recursos estándar (CU-02-HU-02, criterio 2).
 * La sugerencia es la plantilla activa del mismo tipo de consulta que el caso. Si esa plantilla tiene archivos
 * (por ejemplo, una guía de uso), se entregan como {@link ArchivoAdjunto} para que viajen junto al texto y pasen
 * por las mismas validaciones de tipo y tamaño que cualquier otro adjunto.
 */
@Service
public class RespuestaSugeridaService {

    private static final String VARIABLE_NOMBRE = "{nombre}";

    private final PqrsRepository pqrsRepository;
    private final PlantillaRespuestaRepository plantillaRepository;
    private final AdjuntoRepository adjuntoRepository;
    private final AlmacenArchivos almacen;

    public RespuestaSugeridaService(PqrsRepository pqrsRepository,
                                    PlantillaRespuestaRepository plantillaRepository,
                                    AdjuntoRepository adjuntoRepository,
                                    AlmacenArchivos almacen) {
        this.pqrsRepository = pqrsRepository;
        this.plantillaRepository = plantillaRepository;
        this.adjuntoRepository = adjuntoRepository;
        this.almacen = almacen;
    }

    /**
     * La plantilla activa del tipo de consulta del caso, con {nombre} reemplazado por el de la persona cliente.
     * Si hay varias, se toma la de menor id. Vacío si el tipo de consulta no tiene plantilla activa.
     */
    @Transactional(readOnly = true)
    public Optional<RespuestaSugerida> sugerir(Long pqrsId) {
        Pqrs pqrs = pqrsRepository.findByIdConDetalle(pqrsId)
                .orElseThrow(() -> new RecursoNoEncontradoException("PQRS", pqrsId));
        return plantillaRepository.findByTipoConsultaId(pqrs.getTipoConsulta().getId()).stream()
                .filter(PlantillaRespuesta::isActiva)
                .min(Comparator.comparing(PlantillaRespuesta::getId))
                .map(plantilla -> new RespuestaSugerida(
                        plantilla.getId(),
                        plantilla.getNombre(),
                        personalizar(plantilla.getAsunto(), pqrs),
                        personalizar(plantilla.getCuerpo(), pqrs),
                        adjuntoRepository.findByPlantillaId(plantilla.getId()).stream()
                                .map(Adjunto::getNombreArchivo)
                                .toList()));
    }

    /**
     * Lee del almacén los archivos de una plantilla activa para adjuntarlos a la respuesta.
     * Sin plantilla (id nulo) devuelve una lista vacía. Si la plantilla no existe, está inactiva o algún archivo
     * no se puede leer, lanza {@link ReglaNegocioException} y no se envía nada.
     */
    @Transactional(readOnly = true)
    public List<ArchivoAdjunto> archivosDePlantilla(Long plantillaId) {
        if (plantillaId == null) {
            return List.of();
        }
        PlantillaRespuesta plantilla = plantillaRepository.findById(plantillaId)
                .orElseThrow(() -> new ReglaNegocioException("La plantilla elegida ya no existe"));
        if (!plantilla.isActiva()) {
            throw new ReglaNegocioException("La plantilla elegida está inactiva");
        }
        List<ArchivoAdjunto> archivos = new ArrayList<>();
        for (Adjunto adjunto : adjuntoRepository.findByPlantillaId(plantillaId)) {
            try {
                archivos.add(new ArchivoAdjunto(adjunto.getNombreArchivo(), almacen.leer(adjunto.getRuta())));
            } catch (UncheckedIOException e) {
                throw new ReglaNegocioException("No se encontró el archivo " + adjunto.getNombreArchivo()
                        + " de la plantilla. Avisa al administrador.");
            }
        }
        return archivos;
    }

    private String personalizar(String texto, Pqrs pqrs) {
        return texto.replace(VARIABLE_NOMBRE, pqrs.getCliente().getNombre());
    }
}
