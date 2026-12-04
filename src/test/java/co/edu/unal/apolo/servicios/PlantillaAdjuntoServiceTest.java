package co.edu.unal.apolo.servicios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import co.edu.unal.apolo.dominio.Adjunto;
import co.edu.unal.apolo.dominio.Mensaje;
import co.edu.unal.apolo.dominio.PlantillaRespuesta;
import co.edu.unal.apolo.integracion.AlmacenArchivos;
import co.edu.unal.apolo.persistencia.AdjuntoRepository;
import co.edu.unal.apolo.persistencia.PlantillaRespuestaRepository;

@ExtendWith(MockitoExtension.class)
class PlantillaAdjuntoServiceTest {

    private static final byte[] PDF = {'%', 'P', 'D', 'F', '-', '1'};
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final byte[] DOCX = {'P', 'K', 3, 4, 0};
    private static final int MEGABYTE = 1024 * 1024;

    @Mock private PlantillaRespuestaRepository plantillaRepository;
    @Mock private AdjuntoRepository adjuntoRepository;
    @Mock private AlmacenArchivos almacen;

    private PlantillaAdjuntoService servicio;

    @BeforeEach
    void preparar() {
        servicio = new PlantillaAdjuntoService(plantillaRepository, adjuntoRepository, almacen);
    }

    // ---------- adjuntar

    @Test
    void adjuntaUnPdfEnLaCarpetaDePlantillasConUnNombreUnico() {
        PlantillaRespuesta plantilla = plantilla(2L);
        when(plantillaRepository.findById(2L)).thenReturn(Optional.of(plantilla));
        when(almacen.guardar(eq("adjuntos/plantillas"), anyString(), eq(PDF)))
                .thenAnswer(invocacion -> "adjuntos/plantillas/" + invocacion.getArgument(1));
        when(adjuntoRepository.save(any(Adjunto.class))).thenAnswer(invocacion -> invocacion.getArgument(0));

        Adjunto adjunto = servicio.adjuntar(2L, new ArchivoAdjunto("guia.pdf", PDF));

        ArgumentCaptor<String> nombreEnDisco = ArgumentCaptor.forClass(String.class);
        verify(almacen).guardar(eq("adjuntos/plantillas"), nombreEnDisco.capture(), eq(PDF));
        assertThat(nombreEnDisco.getValue()).matches("[0-9a-f-]{36}\\.pdf");
        assertThat(adjunto.getNombreArchivo()).isEqualTo("guia.pdf");
        assertThat(adjunto.getRuta()).isEqualTo("adjuntos/plantillas/" + nombreEnDisco.getValue());
        assertThat(adjunto.getTipoMime()).isEqualTo("application/pdf");
        assertThat(adjunto.getPlantilla()).isSameAs(plantilla);
        assertThat(adjunto.getMensaje()).isNull();
    }

    @Test
    void dosArchivosConElMismoNombreNoSePisanEnDisco() {
        when(plantillaRepository.findById(2L)).thenReturn(Optional.of(plantilla(2L)));
        when(almacen.guardar(anyString(), anyString(), any())).thenReturn("ruta");
        when(adjuntoRepository.save(any(Adjunto.class))).thenAnswer(invocacion -> invocacion.getArgument(0));

        servicio.adjuntar(2L, new ArchivoAdjunto("foto.png", PNG));
        servicio.adjuntar(2L, new ArchivoAdjunto("foto.png", PNG));

        ArgumentCaptor<String> nombres = ArgumentCaptor.forClass(String.class);
        verify(almacen, times(2)).guardar(anyString(), nombres.capture(), any());
        assertThat(nombres.getAllValues()).doesNotHaveDuplicates().allMatch(nombre -> nombre.endsWith(".png"));
    }

    @Test
    void guardaElNombreSinLaRutaQueEnviaElNavegador() {
        when(plantillaRepository.findById(2L)).thenReturn(Optional.of(plantilla(2L)));
        when(almacen.guardar(anyString(), anyString(), any())).thenReturn("ruta");
        when(adjuntoRepository.save(any(Adjunto.class))).thenAnswer(invocacion -> invocacion.getArgument(0));

        Adjunto adjunto = servicio.adjuntar(2L, new ArchivoAdjunto("C:\\Users\\paula\\guia.pdf", PDF));

        assertThat(adjunto.getNombreArchivo()).isEqualTo("guia.pdf");
    }

    @Test
    void rechazaAdjuntarAUnaPlantillaQueNoExiste() {
        when(plantillaRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.adjuntar(99L, new ArchivoAdjunto("guia.pdf", PDF)))
                .isInstanceOf(RecursoNoEncontradoException.class);
        verify(almacen, never()).guardar(anyString(), anyString(), any());
    }

    @Test
    void rechazaSiNoSeEligioNingunArchivo() {
        when(plantillaRepository.findById(2L)).thenReturn(Optional.of(plantilla(2L)));

        assertThatThrownBy(() -> servicio.adjuntar(2L, null))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("Elige un archivo para subir");
    }

    @Test
    void rechazaUnArchivoVacio() {
        when(plantillaRepository.findById(2L)).thenReturn(Optional.of(plantilla(2L)));

        assertThatThrownBy(() -> servicio.adjuntar(2L, new ArchivoAdjunto("guia.pdf", new byte[0])))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("El archivo guia.pdf está vacío");
        verify(almacen, never()).guardar(anyString(), anyString(), any());
    }

    @Test
    void rechazaUnArchivoDeMasDeCincoMegas() {
        when(plantillaRepository.findById(2L)).thenReturn(Optional.of(plantilla(2L)));
        byte[] grande = pdfDeBytes(5 * MEGABYTE + 1);

        assertThatThrownBy(() -> servicio.adjuntar(2L, new ArchivoAdjunto("grande.pdf", grande)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("el máximo por archivo es 5 MB");
        verify(almacen, never()).guardar(anyString(), anyString(), any());
    }

    @Test
    void aceptaUnArchivoDeExactamenteCincoMegas() {
        when(plantillaRepository.findById(2L)).thenReturn(Optional.of(plantilla(2L)));
        when(almacen.guardar(anyString(), anyString(), any())).thenReturn("ruta");
        when(adjuntoRepository.save(any(Adjunto.class))).thenAnswer(invocacion -> invocacion.getArgument(0));

        Adjunto adjunto = servicio.adjuntar(2L, new ArchivoAdjunto("justo.pdf", pdfDeBytes(5 * MEGABYTE)));

        assertThat(adjunto.getNombreArchivo()).isEqualTo("justo.pdf");
    }

    @Test
    void rechazaUnFormatoQueElEnvioNoAdmite() {
        when(plantillaRepository.findById(2L)).thenReturn(Optional.of(plantilla(2L)));

        assertThatThrownBy(() -> servicio.adjuntar(2L, new ArchivoAdjunto("contrato.docx", DOCX)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("Solo se pueden adjuntar archivos JPG, PNG o PDF: contrato.docx no es válido");
        verify(almacen, never()).guardar(anyString(), anyString(), any());
    }

    @Test
    void rechazaUnArchivoRenombradoComoPdfQueNoLoEs() {
        when(plantillaRepository.findById(2L)).thenReturn(Optional.of(plantilla(2L)));

        assertThatThrownBy(() -> servicio.adjuntar(2L, new ArchivoAdjunto("guia.pdf", new byte[] {'h', 'o', 'l', 'a'})))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("Solo se pueden adjuntar archivos JPG, PNG o PDF");
    }

    @Test
    void siNoSePuedeGuardarElArchivoAvisaYNoCreaElRegistro() {
        when(plantillaRepository.findById(2L)).thenReturn(Optional.of(plantilla(2L)));
        when(almacen.guardar(anyString(), anyString(), any()))
                .thenThrow(new UncheckedIOException(new IOException("disco lleno")));

        assertThatThrownBy(() -> servicio.adjuntar(2L, new ArchivoAdjunto("guia.pdf", PDF)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("No se pudo guardar el archivo guia.pdf. Intenta de nuevo.");
        verify(adjuntoRepository, never()).save(any());
    }

    // ---------- listar

    @Test
    void listaLosAdjuntosDeLaPlantillaEnElOrdenEnQueSeSubieron() {
        Adjunto segundo = adjuntoDePlantilla(1001L);
        Adjunto primero = adjuntoDePlantilla(1000L);
        when(adjuntoRepository.findByPlantillaId(2L)).thenReturn(List.of(segundo, primero));

        assertThat(servicio.listar(2L)).containsExactly(primero, segundo);
    }

    // ---------- eliminarAdjunto

    @Test
    void eliminaElRegistroYElArchivoDelDisco() {
        Adjunto adjunto = adjuntoDePlantilla(1000L);
        when(adjuntoRepository.findById(1000L)).thenReturn(Optional.of(adjunto));

        servicio.eliminarAdjunto(1000L);

        verify(adjuntoRepository).delete(adjunto);
        verify(almacen).borrar(adjunto.getRuta());
    }

    @Test
    void noEliminaElAdjuntoDeUnMensajeParaNoBorrarElHistorialDeUnCaso() {
        when(adjuntoRepository.findById(1L)).thenReturn(Optional.of(adjuntoDeMensaje(1L)));

        assertThatThrownBy(() -> servicio.eliminarAdjunto(1L))
                .isInstanceOf(RecursoNoEncontradoException.class);
        verify(adjuntoRepository, never()).delete(any());
        verify(almacen, never()).borrar(anyString());
    }

    @Test
    void rechazaEliminarUnAdjuntoQueNoExiste() {
        when(adjuntoRepository.findById(5000L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.eliminarAdjunto(5000L))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void siNoSePuedeBorrarElArchivoAvisa() {
        Adjunto adjunto = adjuntoDePlantilla(1000L);
        when(adjuntoRepository.findById(1000L)).thenReturn(Optional.of(adjunto));
        doThrow(new UncheckedIOException(new IOException("en uso"))).when(almacen).borrar(adjunto.getRuta());

        assertThatThrownBy(() -> servicio.eliminarAdjunto(1000L))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("No se pudo borrar el archivo archivo1000.pdf. Intenta de nuevo.");
    }

    // ---------- descargar

    @Test
    void descargaElArchivoConSuNombreOriginalYSuTipo() {
        Adjunto adjunto = adjuntoDePlantilla(1000L);
        when(adjuntoRepository.findById(1000L)).thenReturn(Optional.of(adjunto));
        when(almacen.leer(adjunto.getRuta())).thenReturn(PDF);

        AdjuntoDescargable descargable = servicio.descargar(1000L);

        assertThat(descargable.nombre()).isEqualTo("archivo1000.pdf");
        assertThat(descargable.tipoMime()).isEqualTo("application/pdf");
        assertThat(descargable.contenido()).isEqualTo(PDF);
    }

    @Test
    void sinTipoGuardadoSeDescargaComoArchivoGenerico() {
        Adjunto adjunto = adjuntoDePlantilla(1000L);
        adjunto.setTipoMime(null);
        when(adjuntoRepository.findById(1000L)).thenReturn(Optional.of(adjunto));
        when(almacen.leer(adjunto.getRuta())).thenReturn(PDF);

        assertThat(servicio.descargar(1000L).tipoMime()).isEqualTo("application/octet-stream");
    }

    @Test
    void siElArchivoNoEstaEnDiscoLaDescargaAvisa() {
        Adjunto adjunto = adjuntoDePlantilla(1000L);
        when(adjuntoRepository.findById(1000L)).thenReturn(Optional.of(adjunto));
        when(almacen.leer(adjunto.getRuta())).thenThrow(new UncheckedIOException(new IOException("no existe")));

        assertThatThrownBy(() -> servicio.descargar(1000L))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("El archivo archivo1000.pdf no está disponible. Elimínalo y vuelve a subirlo.");
    }

    @Test
    void noDescargaElAdjuntoDeUnMensajeDesdeLasPlantillas() {
        when(adjuntoRepository.findById(1L)).thenReturn(Optional.of(adjuntoDeMensaje(1L)));

        assertThatThrownBy(() -> servicio.descargar(1L))
                .isInstanceOf(RecursoNoEncontradoException.class);
        verify(almacen, never()).leer(anyString());
    }

    // ---------- ayudantes

    private static PlantillaRespuesta plantilla(Long id) {
        PlantillaRespuesta plantilla = new PlantillaRespuesta();
        plantilla.setId(id);
        plantilla.setNombre("Modo de uso");
        plantilla.setActiva(true);
        return plantilla;
    }

    private static Adjunto adjuntoDePlantilla(Long id) {
        Adjunto adjunto = new Adjunto();
        adjunto.setId(id);
        adjunto.setNombreArchivo("archivo" + id + ".pdf");
        adjunto.setRuta("adjuntos/plantillas/" + id + ".pdf");
        adjunto.setTipoMime("application/pdf");
        adjunto.setPlantilla(plantilla(2L));
        return adjunto;
    }

    private static Adjunto adjuntoDeMensaje(Long id) {
        Adjunto adjunto = new Adjunto();
        adjunto.setId(id);
        adjunto.setNombreArchivo("foto.jpg");
        adjunto.setRuta("adjuntos/mensajes/foto.jpg");
        adjunto.setMensaje(new Mensaje());
        return adjunto;
    }

    /** Un PDF en memoria del tamaño pedido: la firma %PDF- y el resto en ceros. */
    private static byte[] pdfDeBytes(int tamano) {
        return Arrays.copyOf(PDF, tamano);
    }
}
