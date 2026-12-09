package co.edu.unal.apolo.servicios;

import java.io.UncheckedIOException;
import java.text.Normalizer;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import co.edu.unal.apolo.dominio.Adjunto;
import co.edu.unal.apolo.dominio.Categoria;
import co.edu.unal.apolo.dominio.DireccionMensaje;
import co.edu.unal.apolo.dominio.Mensaje;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.PlantillaRespuesta;
import co.edu.unal.apolo.dominio.VariablePlantilla;
import co.edu.unal.apolo.integracion.AlmacenArchivos;
import co.edu.unal.apolo.persistencia.AdjuntoRepository;
import co.edu.unal.apolo.persistencia.MensajeRepository;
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

    /** Mismo formato con el que las vistas muestran la fecha límite. */
    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Cualquiera de las variables que admite una plantilla, por ejemplo {@code {radicado}}. */
    private static final Pattern VARIABLES = Pattern.compile(Arrays.stream(VariablePlantilla.values())
            .map(variable -> Pattern.quote(variable.getMarcador()))
            .collect(Collectors.joining("|")));

    /** Origen de la sugerencia: la plantilla sale del tipo de consulta exacto del caso. */
    public static final String ORIGEN_TIPO = "Por tipo";

    /** Origen de la sugerencia: la plantilla comparte la categoría del tipo de consulta del caso. */
    public static final String ORIGEN_CATEGORIA = "Por categoría";

    /** Origen de la sugerencia: la plantilla coincide por palabras clave con el correo. */
    public static final String ORIGEN_PALABRAS_CLAVE = "Por palabras clave";

    /** Tope máximo de plantillas que aporta la vía por categoría. */
    private static final int TOPE_POR_CATEGORIA = 5;

    /**
     * Una plantilla sugerida junto con la vía por la que entró en la lista unificada (CU-05-HU-03). Se envuelve el
     * DTO {@link RespuestaSugerida} en vez de agregarle un campo porque ese record no forma parte de los archivos de
     * esta tarea; así el origen vive solo aquí, al lado de la regla que lo decide.
     *
     * @param sugerida la plantilla ya personalizada, igual que en las demás sugerencias
     * @param origen   texto visible de la vía ({@link #ORIGEN_TIPO}, {@link #ORIGEN_CATEGORIA} o
     *                 {@link #ORIGEN_PALABRAS_CLAVE})
     */
    public record SugerenciaPlantilla(RespuestaSugerida sugerida, String origen) {
    }

    private final PqrsRepository pqrsRepository;
    private final PlantillaRespuestaRepository plantillaRepository;
    private final AdjuntoRepository adjuntoRepository;
    private final MensajeRepository mensajeRepository;
    private final AlmacenArchivos almacen;

    public RespuestaSugeridaService(PqrsRepository pqrsRepository,
                                    PlantillaRespuestaRepository plantillaRepository,
                                    AdjuntoRepository adjuntoRepository,
                                    MensajeRepository mensajeRepository,
                                    AlmacenArchivos almacen) {
        this.pqrsRepository = pqrsRepository;
        this.plantillaRepository = plantillaRepository;
        this.adjuntoRepository = adjuntoRepository;
        this.mensajeRepository = mensajeRepository;
        this.almacen = almacen;
    }

    /**
     * La plantilla activa del tipo de consulta del caso, con sus variables ({nombre}, {radicado}, {fecha_limite})
     * reemplazadas en el asunto y el cuerpo por los datos del caso.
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
     * Las plantillas activas cuyas palabras clave coinciden con el correo del caso (CU-05-HU-03). El texto que se
     * compara es el asunto del PQRS más el cuerpo de los mensajes ENTRANTE de la conversación. Cada plantilla se
     * personaliza igual que en {@link #sugerir(Long)} ({nombre}, {radicado}, {fecha_limite}) y trae los nombres de
     * sus archivos estándar. Se descartan las plantillas sin coincidencias y el resto se ordena por número de
     * palabras clave distintas que coinciden (mayor primero) y, a igualdad, por id ascendente.
     *
     * <p>El criterio de coincidencia (normalización y conteo) se copia a propósito de {@code ClasificacionService}
     * porque esa clase no forma parte de los archivos de esta tarea. A futuro conviene unificar ambas semánticas en
     * un solo lugar en vez de mantener esta copia.
     */
    @Transactional(readOnly = true)
    public List<RespuestaSugerida> sugerirPorPalabrasClave(Long pqrsId) {
        Pqrs pqrs = pqrsRepository.findByIdConDetalle(pqrsId)
                .orElseThrow(() -> new RecursoNoEncontradoException("PQRS", pqrsId));
        return plantillasPorPalabrasClave(pqrs).stream()
                .map(plantilla -> aSugerida(plantilla, pqrs))
                .toList();
    }

    /**
     * Las tres vías de sugerencia unificadas en una sola lista, sin repetir una plantilla ni mostrar inactivas
     * (CU-05-HU-03): primero las activas del tipo de consulta exacto del caso ({@link #ORIGEN_TIPO}), luego las
     * activas de la misma categoría que no sean ya del tipo exacto ({@link #ORIGEN_CATEGORIA}, hasta
     * {@value #TOPE_POR_CATEGORIA}) y por último las que coinciden por palabras clave y no aparecieron antes
     * ({@link #ORIGEN_PALABRAS_CLAVE}). Dentro de cada vía las plantillas van en el orden propio de la vía y cada
     * una se personaliza igual que en {@link #sugerir(Long)}.
     */
    @Transactional(readOnly = true)
    public List<SugerenciaPlantilla> sugerirPlantillas(Long pqrsId) {
        Pqrs pqrs = pqrsRepository.findByIdConDetalle(pqrsId)
                .orElseThrow(() -> new RecursoNoEncontradoException("PQRS", pqrsId));
        List<SugerenciaPlantilla> sugerencias = new ArrayList<>();
        Set<Long> yaIncluidas = new HashSet<>();

        // Vía 1: plantillas activas del tipo de consulta exacto, por id ascendente.
        plantillaRepository.findByTipoConsultaId(pqrs.getTipoConsulta().getId()).stream()
                .filter(PlantillaRespuesta::isActiva)
                .sorted(Comparator.comparing(PlantillaRespuesta::getId))
                .forEach(plantilla -> agregar(plantilla, ORIGEN_TIPO, pqrs, sugerencias, yaIncluidas));

        // Vía 2: plantillas activas de la misma categoría del tipo del caso, por id ascendente, con tope máximo.
        Categoria categoria = pqrs.getTipoConsulta().getCategoria();
        if (categoria != null) {
            plantillaRepository.findByCategoriaAndActivaTrue(categoria).stream()
                    .filter(plantilla -> !yaIncluidas.contains(plantilla.getId()))
                    .sorted(Comparator.comparing(PlantillaRespuesta::getId))
                    .limit(TOPE_POR_CATEGORIA)
                    .forEach(plantilla -> agregar(plantilla, ORIGEN_CATEGORIA, pqrs, sugerencias, yaIncluidas));
        }

        // Vía 3: plantillas que coinciden por palabras clave y no entraron por las vías anteriores.
        plantillasPorPalabrasClave(pqrs).stream()
                .filter(plantilla -> !yaIncluidas.contains(plantilla.getId()))
                .forEach(plantilla -> agregar(plantilla, ORIGEN_PALABRAS_CLAVE, pqrs, sugerencias, yaIncluidas));

        return sugerencias;
    }

    /** Agrega la plantilla como sugerencia con su origen si su id no se había incluido ya, y marca el id. */
    private void agregar(PlantillaRespuesta plantilla, String origen, Pqrs pqrs,
                         List<SugerenciaPlantilla> sugerencias, Set<Long> yaIncluidas) {
        if (yaIncluidas.add(plantilla.getId())) {
            sugerencias.add(new SugerenciaPlantilla(aSugerida(plantilla, pqrs), origen));
        }
    }

    /**
     * Las plantillas activas cuyas palabras clave coinciden con el correo del caso, ordenadas por número de palabras
     * clave distintas que coinciden (mayor primero) y, a igualdad, por id ascendente. Este es el criterio que
     * comparten {@link #sugerirPorPalabrasClave(Long)} y la vía por palabras clave de {@link #sugerirPlantillas(Long)}.
     */
    private List<PlantillaRespuesta> plantillasPorPalabrasClave(Pqrs pqrs) {
        String texto = textoDelCorreo(pqrs);
        return plantillaRepository.findByActivaTrue().stream()
                .map(plantilla -> new Coincidencia(plantilla,
                        contarCoincidencias(plantilla.getPalabrasClave(), texto)))
                .filter(c -> c.coincidencias() > 0)
                .sorted(Comparator.comparingInt(Coincidencia::coincidencias).reversed()
                        .thenComparing(c -> c.plantilla().getId()))
                .map(Coincidencia::plantilla)
                .toList();
    }

    /** Asunto del PQRS más el cuerpo de los mensajes ENTRANTE de la conversación, rodeado de espacios y normalizado. */
    private String textoDelCorreo(Pqrs pqrs) {
        StringBuilder bruto = new StringBuilder(pqrs.getAsunto() == null ? "" : pqrs.getAsunto());
        for (Mensaje mensaje : mensajeRepository.findByPqrsIdOrderByFechaAsc(pqrs.getId())) {
            if (mensaje.getDireccion() == DireccionMensaje.ENTRANTE && mensaje.getCuerpo() != null) {
                bruto.append(' ').append(mensaje.getCuerpo());
            }
        }
        return " " + normalizar(bruto.toString()) + " ";
    }

    private RespuestaSugerida aSugerida(PlantillaRespuesta plantilla, Pqrs pqrs) {
        return new RespuestaSugerida(
                plantilla.getId(),
                plantilla.getNombre(),
                personalizar(plantilla.getAsunto(), pqrs),
                personalizar(plantilla.getCuerpo(), pqrs),
                adjuntoRepository.findByPlantillaId(plantilla.getId()).stream()
                        .map(Adjunto::getNombreArchivo)
                        .toList());
    }

    /**
     * Cuántas palabras clave distintas aparecen en el texto ya normalizado y rodeado de espacios. Criterio copiado de
     * {@code ClasificacionService}: cada palabra clave coincide si empieza una palabra del texto
     * ({@code texto.contains(" " + palabra)}); las palabras clave van separadas por coma.
     */
    private int contarCoincidencias(String palabrasClave, String texto) {
        if (palabrasClave == null || palabrasClave.isBlank()) {
            return 0;
        }
        return (int) Arrays.stream(palabrasClave.split(","))
                .map(RespuestaSugeridaService::normalizar)
                .filter(palabra -> !palabra.isEmpty())
                .distinct()
                .filter(palabra -> texto.contains(" " + palabra))
                .count();
    }

    /**
     * Minúsculas, sin tildes y con cualquier signo reemplazado por un solo espacio ("¿Cómo?" → "como"). Criterio
     * copiado de {@code ClasificacionService}.
     */
    private static String normalizar(String texto) {
        String sinTildes = Normalizer.normalize(texto.toLowerCase(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        return sinTildes.replaceAll("[^a-z0-9]+", " ").strip();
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

    /**
     * Reemplaza las variables en una sola pasada, de modo que un valor del caso que contenga texto como
     * {@code {radicado}} no se vuelve a interpretar. Si el caso no tiene el dato, la variable queda tal cual.
     */
    private String personalizar(String texto, Pqrs pqrs) {
        if (texto == null) {
            return null;
        }
        Matcher matcher = VARIABLES.matcher(texto);
        StringBuilder resultado = new StringBuilder();
        while (matcher.find()) {
            String valor = valorDe(matcher.group(), pqrs);
            matcher.appendReplacement(resultado, Matcher.quoteReplacement(valor != null ? valor : matcher.group()));
        }
        matcher.appendTail(resultado);
        return resultado.toString();
    }

    private String valorDe(String marcador, Pqrs pqrs) {
        if (VariablePlantilla.NOMBRE.getMarcador().equals(marcador)) {
            return pqrs.getCliente() != null ? pqrs.getCliente().getNombre() : null;
        }
        if (VariablePlantilla.RADICADO.getMarcador().equals(marcador)) {
            return pqrs.getRadicado();
        }
        if (VariablePlantilla.FECHA_LIMITE.getMarcador().equals(marcador)) {
            return pqrs.getFechaLimite() != null ? pqrs.getFechaLimite().format(FORMATO_FECHA) : null;
        }
        return null;
    }

    private record Coincidencia(PlantillaRespuesta plantilla, int coincidencias) {
    }
}
