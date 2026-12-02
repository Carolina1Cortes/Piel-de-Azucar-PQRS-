package co.edu.unal.apolo.servicios;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.Mockito.when;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import co.edu.unal.apolo.dominio.Adjunto;
import co.edu.unal.apolo.dominio.Cliente;
import co.edu.unal.apolo.dominio.PlantillaRespuesta;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.TipoConsulta;
import co.edu.unal.apolo.integracion.AlmacenArchivos;
import co.edu.unal.apolo.persistencia.AdjuntoRepository;
import co.edu.unal.apolo.persistencia.PlantillaRespuestaRepository;
import co.edu.unal.apolo.persistencia.PqrsRepository;

@ExtendWith(MockitoExtension.class)
class RespuestaSugeridaServiceTest {

    private static final byte[] PDF = {'%', 'P', 'D', 'F', '-'};

    @Mock private PqrsRepository pqrsRepository;
    @Mock private PlantillaRespuestaRepository plantillaRepository;
    @Mock private AdjuntoRepository adjuntoRepository;
    @Mock private AlmacenArchivos almacen;

    private RespuestaSugeridaService servicio;

    @BeforeEach
    void preparar() {
        servicio = new RespuestaSugeridaService(pqrsRepository, plantillaRepository, adjuntoRepository, almacen);
    }

    // ---------- sugerir

    @Test
    void sugiereLaPlantillaActivaDelTipoDeConsultaConElNombreDeLaPersonaCliente() {
        when(pqrsRepository.findByIdConDetalle(3L)).thenReturn(Optional.of(caso(11L, "Daniela")));
        when(plantillaRepository.findByTipoConsultaId(11L))
                .thenReturn(List.of(plantilla(2L, true, "Hola {nombre}, mira la guía.")));
        when(adjuntoRepository.findByPlantillaId(2L))
                .thenReturn(List.of(adjuntoDePlantilla("guia_modo_de_uso.pdf", "adjuntos/plantillas/guia_modo_de_uso.pdf")));

        RespuestaSugerida sugerida = servicio.sugerir(3L).orElseThrow();

        assertThat(sugerida.plantillaId()).isEqualTo(2L);
        assertThat(sugerida.cuerpo()).isEqualTo("Hola Daniela, mira la guía.");
        assertThat(sugerida.adjuntos()).containsExactly("guia_modo_de_uso.pdf");
    }

    @Test
    void sinPlantillaActivaParaElTipoNoHaySugerencia() {
        when(pqrsRepository.findByIdConDetalle(3L)).thenReturn(Optional.of(caso(11L, "Daniela")));
        when(plantillaRepository.findByTipoConsultaId(11L))
                .thenReturn(List.of(plantilla(2L, false, "Hola {nombre}")));

        assertThat(servicio.sugerir(3L)).isEmpty();
    }

    @Test
    void conVariasPlantillasActivasTomaLaDeMenorId() {
        when(pqrsRepository.findByIdConDetalle(3L)).thenReturn(Optional.of(caso(11L, "Daniela")));
        when(plantillaRepository.findByTipoConsultaId(11L))
                .thenReturn(List.of(plantilla(9L, true, "Nueve"), plantilla(4L, true, "Cuatro")));
        when(adjuntoRepository.findByPlantillaId(4L)).thenReturn(List.of());

        assertThat(servicio.sugerir(3L).orElseThrow().plantillaId()).isEqualTo(4L);
    }

    @Test
    void unaPlantillaSinArchivosSeSugiereSinAdjuntos() {
        when(pqrsRepository.findByIdConDetalle(3L)).thenReturn(Optional.of(caso(11L, "Daniela")));
        when(plantillaRepository.findByTipoConsultaId(11L)).thenReturn(List.of(plantilla(1L, true, "Hola")));
        when(adjuntoRepository.findByPlantillaId(1L)).thenReturn(List.of());

        assertThat(servicio.sugerir(3L).orElseThrow().adjuntos()).isEmpty();
    }

    @Test
    void sugerirFallaSiElCasoNoExiste() {
        when(pqrsRepository.findByIdConDetalle(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.sugerir(99L)).isInstanceOf(RecursoNoEncontradoException.class);
    }

    // ---------- archivosDePlantilla

    @Test
    void sinPlantillaNoHayArchivosQuePrecargar() {
        assertThat(servicio.archivosDePlantilla(null)).isEmpty();
    }

    @Test
    void leeLosArchivosDeLaPlantillaDelAlmacen() {
        when(plantillaRepository.findById(2L)).thenReturn(Optional.of(plantilla(2L, true, "Hola")));
        when(adjuntoRepository.findByPlantillaId(2L))
                .thenReturn(List.of(adjuntoDePlantilla("guia_modo_de_uso.pdf", "adjuntos/plantillas/guia_modo_de_uso.pdf")));
        when(almacen.leer("adjuntos/plantillas/guia_modo_de_uso.pdf")).thenReturn(PDF);

        List<ArchivoAdjunto> archivos = servicio.archivosDePlantilla(2L);

        assertThat(archivos).hasSize(1);
        assertThat(archivos.get(0).nombre()).isEqualTo("guia_modo_de_uso.pdf");
        assertThat(archivos.get(0).contenido()).isEqualTo(PDF);
    }

    @Test
    void rechazaUnaPlantillaInactiva() {
        when(plantillaRepository.findById(2L)).thenReturn(Optional.of(plantilla(2L, false, "Hola")));

        assertThatThrownBy(() -> servicio.archivosDePlantilla(2L))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("inactiva");
    }

    @Test
    void rechazaUnaPlantillaQueYaNoExiste() {
        when(plantillaRepository.findById(2L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.archivosDePlantilla(2L))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("ya no existe");
    }

    @Test
    void avisaSiElArchivoDeLaPlantillaNoEstaEnElAlmacen() {
        when(plantillaRepository.findById(2L)).thenReturn(Optional.of(plantilla(2L, true, "Hola")));
        when(adjuntoRepository.findByPlantillaId(2L))
                .thenReturn(List.of(adjuntoDePlantilla("guia_modo_de_uso.pdf", "adjuntos/plantillas/guia_modo_de_uso.pdf")));
        when(almacen.leer("adjuntos/plantillas/guia_modo_de_uso.pdf"))
                .thenThrow(new UncheckedIOException(new IOException("no existe")));

        assertThatThrownBy(() -> servicio.archivosDePlantilla(2L))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("guia_modo_de_uso.pdf");
    }

    // ---------- ayudas

    private static Pqrs caso(Long tipoId, String nombreCliente) {
        TipoConsulta tipo = new TipoConsulta();
        tipo.setId(tipoId);
        Cliente cliente = new Cliente();
        cliente.setNombre(nombreCliente);
        Pqrs pqrs = new Pqrs();
        pqrs.setTipoConsulta(tipo);
        pqrs.setCliente(cliente);
        return pqrs;
    }

    private static PlantillaRespuesta plantilla(Long id, boolean activa, String cuerpo) {
        PlantillaRespuesta plantilla = new PlantillaRespuesta();
        plantilla.setId(id);
        plantilla.setNombre("Plantilla " + id);
        plantilla.setAsunto("Asunto " + id);
        plantilla.setCuerpo(cuerpo);
        plantilla.setActiva(activa);
        return plantilla;
    }

    private static Adjunto adjuntoDePlantilla(String nombre, String ruta) {
        Adjunto adjunto = new Adjunto();
        adjunto.setNombreArchivo(nombre);
        adjunto.setRuta(ruta);
        return adjunto;
    }
}
