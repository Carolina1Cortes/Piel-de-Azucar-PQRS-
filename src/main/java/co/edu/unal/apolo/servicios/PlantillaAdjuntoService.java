package co.edu.unal.apolo.servicios;

import java.io.UncheckedIOException;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import co.edu.unal.apolo.configuracion.AdjuntosPropiedades;
import co.edu.unal.apolo.dominio.Adjunto;
import co.edu.unal.apolo.dominio.PlantillaRespuesta;
import co.edu.unal.apolo.dominio.TipoAdjunto;
import co.edu.unal.apolo.integracion.AlmacenArchivos;
import co.edu.unal.apolo.persistencia.AdjuntoRepository;
import co.edu.unal.apolo.persistencia.PlantillaRespuestaRepository;

/**
 * Archivos descargables de las plantillas de respuesta (CU-05-HU-02). Solo se aceptan los formatos que el envío de
 * respuestas ya admite (JPG, PNG y PDF), para que los archivos de una plantilla siempre se puedan enviar.
 */
@Service
public class PlantillaAdjuntoService {

    static final String CARPETA_PLANTILLAS = "adjuntos/plantillas";
    private static final String TIPO_MIME_GENERICO = "application/octet-stream";

    private final PlantillaRespuestaRepository plantillaRepository;
    private final AdjuntoRepository adjuntoRepository;
    private final AlmacenArchivos almacen;

    public PlantillaAdjuntoService(PlantillaRespuestaRepository plantillaRepository,
                                   AdjuntoRepository adjuntoRepository,
                                   AlmacenArchivos almacen) {
        this.plantillaRepository = plantillaRepository;
        this.adjuntoRepository = adjuntoRepository;
        this.almacen = almacen;
    }

    /**
     * Guarda el archivo en {@value #CARPETA_PLANTILLAS} con un nombre único y lo asocia a la plantilla.
     * Rechaza archivos vacíos, de más de 5 MB o que no sean JPG, PNG o PDF.
     */
    @Transactional
    public Adjunto adjuntar(Long plantillaId, ArchivoAdjunto archivo) {
        PlantillaRespuesta plantilla = plantillaRepository.findById(plantillaId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Plantilla de respuesta", plantillaId));
        if (archivo == null) {
            throw new ReglaNegocioException("Elige un archivo para subir");
        }
        String nombre = AdjuntoService.nombreLimpio(archivo.nombre());
        if (archivo.tamano() == 0) {
            throw new ReglaNegocioException("El archivo " + nombre + " está vacío");
        }
        long maximoPorArchivo = AdjuntosPropiedades.TAMANO_POR_DEFECTO.toBytes();
        if (archivo.tamano() > maximoPorArchivo) {
            throw new ReglaNegocioException("El archivo " + nombre + " pesa " + AdjuntoService.legible(archivo.tamano())
                    + " y el máximo por archivo es " + AdjuntoService.legible(maximoPorArchivo));
        }
        TipoAdjunto tipo = TipoAdjunto.detectar(nombre, archivo.contenido())
                .orElseThrow(() -> new ReglaNegocioException("Solo se pueden adjuntar archivos JPG, PNG o PDF: "
                        + nombre + " no es válido"));

        String nombreEnDisco = UUID.randomUUID() + "." + tipo.getExtension();
        String ruta;
        try {
            ruta = almacen.guardar(CARPETA_PLANTILLAS, nombreEnDisco, archivo.contenido());
        } catch (UncheckedIOException e) {
            throw new ReglaNegocioException("No se pudo guardar el archivo " + nombre + ". Intenta de nuevo.");
        }
        Adjunto adjunto = new Adjunto();
        adjunto.setNombreArchivo(nombre);
        adjunto.setRuta(ruta);
        adjunto.setTipoMime(tipo.getTipoMime());
        adjunto.setPlantilla(plantilla);
        return adjuntoRepository.save(adjunto);
    }

    /** Adjuntos de la plantilla, en el orden en que se subieron. */
    @Transactional(readOnly = true)
    public List<Adjunto> listar(Long plantillaId) {
        return adjuntoRepository.findByPlantillaId(plantillaId).stream()
                .sorted(Comparator.comparing(Adjunto::getId))
                .toList();
    }

    /**
     * Quita el archivo de su plantilla y lo borra del disco. Los casos donde ya se envió no se afectan: al responder,
     * los archivos de la plantilla se copian como adjuntos propios del mensaje.
     */
    @Transactional
    public void eliminarAdjunto(Long adjuntoId) {
        Adjunto adjunto = buscarAdjuntoDePlantilla(adjuntoId);
        adjuntoRepository.delete(adjunto);
        try {
            almacen.borrar(adjunto.getRuta());
        } catch (UncheckedIOException e) {
            throw new ReglaNegocioException("No se pudo borrar el archivo " + adjunto.getNombreArchivo()
                    + ". Intenta de nuevo.");
        }
    }

    /** Contenido de un archivo de plantilla, con su nombre original y su tipo. */
    @Transactional(readOnly = true)
    public AdjuntoDescargable descargar(Long adjuntoId) {
        Adjunto adjunto = buscarAdjuntoDePlantilla(adjuntoId);
        byte[] contenido;
        try {
            contenido = almacen.leer(adjunto.getRuta());
        } catch (UncheckedIOException e) {
            throw new ReglaNegocioException("El archivo " + adjunto.getNombreArchivo()
                    + " no está disponible. Elimínalo y vuelve a subirlo.");
        }
        String tipoMime = adjunto.getTipoMime() == null ? TIPO_MIME_GENERICO : adjunto.getTipoMime();
        return new AdjuntoDescargable(adjunto.getNombreArchivo(), tipoMime, contenido);
    }

    /** Solo los adjuntos de una plantilla: los de un mensaje son historial de un caso y no se tocan desde aquí. */
    private Adjunto buscarAdjuntoDePlantilla(Long adjuntoId) {
        return adjuntoRepository.findById(adjuntoId)
                .filter(adjunto -> adjunto.getPlantilla() != null)
                .orElseThrow(() -> new RecursoNoEncontradoException("Adjunto de plantilla", adjuntoId));
    }
}
