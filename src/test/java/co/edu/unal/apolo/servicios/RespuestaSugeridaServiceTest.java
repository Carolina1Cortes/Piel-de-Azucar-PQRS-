package co.edu.unal.apolo.servicios;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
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
import co.edu.unal.apolo.dominio.Categoria;
import co.edu.unal.apolo.dominio.Cliente;
import co.edu.unal.apolo.dominio.DireccionMensaje;
import co.edu.unal.apolo.dominio.Mensaje;
import co.edu.unal.apolo.dominio.PlantillaRespuesta;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.TipoConsulta;
import co.edu.unal.apolo.integracion.AlmacenArchivos;
import co.edu.unal.apolo.persistencia.AdjuntoRepository;
import co.edu.unal.apolo.persistencia.MensajeRepository;
import co.edu.unal.apolo.persistencia.PlantillaRespuestaRepository;
import co.edu.unal.apolo.persistencia.PqrsRepository;

@ExtendWith(MockitoExtension.class)
class RespuestaSugeridaServiceTest {

    private static final byte[] PDF = {'%', 'P', 'D', 'F', '-'};

    @Mock private PqrsRepository pqrsRepository;
    @Mock private PlantillaRespuestaRepository plantillaRepository;
    @Mock private AdjuntoRepository adjuntoRepository;
    @Mock private MensajeRepository mensajeRepository;
    @Mock private AlmacenArchivos almacen;

    private RespuestaSugeridaService servicio;

    @BeforeEach
    void preparar() {
        servicio = new RespuestaSugeridaService(pqrsRepository, plantillaRepository, adjuntoRepository,
                mensajeRepository, almacen);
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
    void reemplazaTodasLasVariablesEnElAsuntoYElCuerpo() {
        Pqrs pqrs = caso(11L, "Daniela");
        pqrs.setRadicado("PQRS-2026-0042");
        pqrs.setFechaLimite(LocalDate.of(2026, 3, 9));
        PlantillaRespuesta plantilla = plantilla(2L, true,
                "Hola {nombre}, tu caso {radicado} se atiende antes del {fecha_limite}. Ref {radicado}.");
        plantilla.setAsunto("Caso {radicado} de {nombre} ({fecha_limite})");
        when(pqrsRepository.findByIdConDetalle(3L)).thenReturn(Optional.of(pqrs));
        when(plantillaRepository.findByTipoConsultaId(11L)).thenReturn(List.of(plantilla));
        when(adjuntoRepository.findByPlantillaId(2L)).thenReturn(List.of());

        RespuestaSugerida sugerida = servicio.sugerir(3L).orElseThrow();

        assertThat(sugerida.asunto()).isEqualTo("Caso PQRS-2026-0042 de Daniela (09/03/2026)");
        assertThat(sugerida.cuerpo())
                .isEqualTo("Hola Daniela, tu caso PQRS-2026-0042 se atiende antes del 09/03/2026. Ref PQRS-2026-0042.");
    }

    @Test
    void losValoresDelCasoNoSeVuelvenAInterpretarComoVariables() {
        Pqrs pqrs = caso(11L, "{radicado} $1 \\");
        pqrs.setRadicado("{fecha_limite}");
        pqrs.setFechaLimite(LocalDate.of(2026, 3, 9));
        when(pqrsRepository.findByIdConDetalle(3L)).thenReturn(Optional.of(pqrs));
        when(plantillaRepository.findByTipoConsultaId(11L))
                .thenReturn(List.of(plantilla(2L, true, "{nombre} / {radicado} / {otra}")));
        when(adjuntoRepository.findByPlantillaId(2L)).thenReturn(List.of());

        assertThat(servicio.sugerir(3L).orElseThrow().cuerpo())
                .isEqualTo("{radicado} $1 \\ / {fecha_limite} / {otra}");
    }

    @Test
    void sinDatoEnElCasoLaVariableQuedaTalCual() {
        when(pqrsRepository.findByIdConDetalle(3L)).thenReturn(Optional.of(caso(11L, "Daniela")));
        when(plantillaRepository.findByTipoConsultaId(11L))
                .thenReturn(List.of(plantilla(2L, true, "Hola {nombre}, caso {radicado} hasta {fecha_limite}")));
        when(adjuntoRepository.findByPlantillaId(2L)).thenReturn(List.of());

        assertThat(servicio.sugerir(3L).orElseThrow().cuerpo())
                .isEqualTo("Hola Daniela, caso {radicado} hasta {fecha_limite}");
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

    // ---------- sugerirPorPalabrasClave

    @Test
    void sugierePlantillasCuyasPalabrasClaveCoincidenOrdenadasPorCoincidenciasDescYLuegoId() {
        Pqrs pqrs = casoConAsunto(5L, "Me salió enrojecimiento y ardor con el sérum");
        when(pqrsRepository.findByIdConDetalle(5L)).thenReturn(Optional.of(pqrs));
        when(mensajeRepository.findByPqrsIdOrderByFechaAsc(5L)).thenReturn(List.of());
        PlantillaRespuesta reaccion = plantillaConClaves(7L, true, "enrojecimiento, ardor, alergia");
        PlantillaRespuesta cambio = plantillaConClaves(3L, true, "enrojecimiento");
        PlantillaRespuesta envio = plantillaConClaves(2L, true, "envio, guia");
        when(plantillaRepository.findByActivaTrue()).thenReturn(List.of(reaccion, cambio, envio));
        when(adjuntoRepository.findByPlantillaId(7L)).thenReturn(List.of());
        when(adjuntoRepository.findByPlantillaId(3L)).thenReturn(List.of());

        List<RespuestaSugerida> sugeridas = servicio.sugerirPorPalabrasClave(5L);

        assertThat(sugeridas).extracting(RespuestaSugerida::plantillaId).containsExactly(7L, 3L);
    }

    @Test
    void sugerirPorPalabrasClaveIgnoraLasPlantillasInactivas() {
        Pqrs pqrs = casoConAsunto(5L, "Quiero un cambio del producto");
        when(pqrsRepository.findByIdConDetalle(5L)).thenReturn(Optional.of(pqrs));
        when(mensajeRepository.findByPqrsIdOrderByFechaAsc(5L)).thenReturn(List.of());
        when(plantillaRepository.findByActivaTrue()).thenReturn(List.of(plantillaConClaves(4L, true, "cambio")));
        when(adjuntoRepository.findByPlantillaId(4L)).thenReturn(List.of());

        assertThat(servicio.sugerirPorPalabrasClave(5L))
                .extracting(RespuestaSugerida::plantillaId).containsExactly(4L);
    }

    @Test
    void sinCoincidenciasDevuelveListaVacia() {
        Pqrs pqrs = casoConAsunto(5L, "Consulta general sobre horarios");
        when(pqrsRepository.findByIdConDetalle(5L)).thenReturn(Optional.of(pqrs));
        when(mensajeRepository.findByPqrsIdOrderByFechaAsc(5L)).thenReturn(List.of());
        when(plantillaRepository.findByActivaTrue()).thenReturn(List.of(plantillaConClaves(4L, true, "cambio, devolucion")));

        assertThat(servicio.sugerirPorPalabrasClave(5L)).isEmpty();
    }

    @Test
    void sugerirPorPalabrasClavePersonalizaLasVariablesYTraeLosAdjuntos() {
        Pqrs pqrs = casoConAsunto(5L, "Necesito el modo de uso del sérum");
        pqrs.setRadicado("PQRS-2026-0042");
        pqrs.setFechaLimite(LocalDate.of(2026, 3, 9));
        when(pqrsRepository.findByIdConDetalle(5L)).thenReturn(Optional.of(pqrs));
        when(mensajeRepository.findByPqrsIdOrderByFechaAsc(5L)).thenReturn(List.of());
        PlantillaRespuesta plantilla = plantillaConClaves(6L, true, "modo de uso");
        plantilla.setCuerpo("Hola {nombre}, tu caso {radicado} se atiende antes del {fecha_limite}.");
        when(plantillaRepository.findByActivaTrue()).thenReturn(List.of(plantilla));
        when(adjuntoRepository.findByPlantillaId(6L))
                .thenReturn(List.of(adjuntoDePlantilla("guia_modo_de_uso.pdf", "adjuntos/plantillas/guia_modo_de_uso.pdf")));

        RespuestaSugerida sugerida = servicio.sugerirPorPalabrasClave(5L).get(0);

        assertThat(sugerida.cuerpo())
                .isEqualTo("Hola Daniela, tu caso PQRS-2026-0042 se atiende antes del 09/03/2026.");
        assertThat(sugerida.adjuntos()).containsExactly("guia_modo_de_uso.pdf");
    }

    @Test
    void usaElAsuntoYElCuerpoDeLosMensajesEntranteEIgnoraLosSalientes() {
        Pqrs pqrs = casoConAsunto(5L, "Consulta sobre mi pedido");
        when(pqrsRepository.findByIdConDetalle(5L)).thenReturn(Optional.of(pqrs));
        when(mensajeRepository.findByPqrsIdOrderByFechaAsc(5L)).thenReturn(List.of(
                mensaje(DireccionMensaje.ENTRANTE, "Tengo enrojecimiento en la piel"),
                mensaje(DireccionMensaje.SALIENTE, "Le ofrecemos un cambio de producto")));
        PlantillaRespuesta reaccion = plantillaConClaves(1L, true, "enrojecimiento");
        PlantillaRespuesta cambio = plantillaConClaves(2L, true, "cambio");
        when(plantillaRepository.findByActivaTrue()).thenReturn(List.of(reaccion, cambio));
        when(adjuntoRepository.findByPlantillaId(1L)).thenReturn(List.of());

        assertThat(servicio.sugerirPorPalabrasClave(5L))
                .extracting(RespuestaSugerida::plantillaId).containsExactly(1L);
    }

    @Test
    void coincidePorPrefijoDePalabraEInsensibleATildesYMayusculas() {
        Pqrs pqrs = casoConAsunto(5L, "ENROJECIMIENTO e irritación en la piel");
        when(pqrsRepository.findByIdConDetalle(5L)).thenReturn(Optional.of(pqrs));
        when(mensajeRepository.findByPqrsIdOrderByFechaAsc(5L)).thenReturn(List.of());
        when(plantillaRepository.findByActivaTrue())
                .thenReturn(List.of(plantillaConClaves(1L, true, "enroj, irritacion")));
        when(adjuntoRepository.findByPlantillaId(1L)).thenReturn(List.of());

        assertThat(servicio.sugerirPorPalabrasClave(5L))
                .extracting(RespuestaSugerida::plantillaId).containsExactly(1L);
    }

    @Test
    void sugerirPorPalabrasClaveFallaSiElCasoNoExiste() {
        when(pqrsRepository.findByIdConDetalle(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.sugerirPorPalabrasClave(99L))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    // ---------- sugerirPlantillas (tres vías)

    @Test
    void sugiereEnTresViasConSuOrigenSinRepetirPlantillas() {
        Pqrs pqrs = casoConTipo(11L, Categoria.REACCIONES, "Me salió enrojecimiento con el sérum");
        when(pqrsRepository.findByIdConDetalle(5L)).thenReturn(Optional.of(pqrs));
        when(mensajeRepository.findByPqrsIdOrderByFechaAsc(5L)).thenReturn(List.of());
        PlantillaRespuesta porTipo = plantilla(1L, true, "Por tipo");
        PlantillaRespuesta porCategoria = plantilla(2L, true, "Por categoria");
        PlantillaRespuesta porClaves = plantillaConClaves(3L, true, "enrojecimiento");
        when(plantillaRepository.findByTipoConsultaId(11L)).thenReturn(List.of(porTipo));
        when(plantillaRepository.findByCategoriaAndActivaTrue(Categoria.REACCIONES)).thenReturn(List.of(porCategoria));
        when(plantillaRepository.findByActivaTrue()).thenReturn(List.of(porClaves));
        when(adjuntoRepository.findByPlantillaId(1L)).thenReturn(List.of());
        when(adjuntoRepository.findByPlantillaId(2L)).thenReturn(List.of());
        when(adjuntoRepository.findByPlantillaId(3L)).thenReturn(List.of());

        List<RespuestaSugeridaService.SugerenciaPlantilla> sugerencias = servicio.sugerirPlantillas(5L);

        assertThat(sugerencias).extracting(s -> s.sugerida().plantillaId()).containsExactly(1L, 2L, 3L);
        assertThat(sugerencias).extracting(RespuestaSugeridaService.SugerenciaPlantilla::origen)
                .containsExactly("Por tipo", "Por categoría", "Por palabras clave");
    }

    @Test
    void unaPlantillaDeVariasViasApareceUnaSolaVezEnLaPrimera() {
        Pqrs pqrs = casoConTipo(11L, Categoria.REACCIONES, "Tengo enrojecimiento con el producto");
        when(pqrsRepository.findByIdConDetalle(5L)).thenReturn(Optional.of(pqrs));
        when(mensajeRepository.findByPqrsIdOrderByFechaAsc(5L)).thenReturn(List.of());
        // La misma plantilla 1 es del tipo exacto, de la categoría y coincide por palabras clave.
        PlantillaRespuesta comun = plantillaConClaves(1L, true, "enrojecimiento");
        when(plantillaRepository.findByTipoConsultaId(11L)).thenReturn(List.of(comun));
        when(plantillaRepository.findByCategoriaAndActivaTrue(Categoria.REACCIONES)).thenReturn(List.of(comun));
        when(plantillaRepository.findByActivaTrue()).thenReturn(List.of(comun));
        when(adjuntoRepository.findByPlantillaId(1L)).thenReturn(List.of());

        List<RespuestaSugeridaService.SugerenciaPlantilla> sugerencias = servicio.sugerirPlantillas(5L);

        assertThat(sugerencias).hasSize(1);
        assertThat(sugerencias.get(0).sugerida().plantillaId()).isEqualTo(1L);
        assertThat(sugerencias.get(0).origen()).isEqualTo("Por tipo");
    }

    @Test
    void sugerirPlantillasIgnoraLasInactivasEnTodasLasVias() {
        Pqrs pqrs = casoConTipo(11L, Categoria.REACCIONES, "enrojecimiento y cambio");
        when(pqrsRepository.findByIdConDetalle(5L)).thenReturn(Optional.of(pqrs));
        when(mensajeRepository.findByPqrsIdOrderByFechaAsc(5L)).thenReturn(List.of());
        when(plantillaRepository.findByTipoConsultaId(11L)).thenReturn(List.of(plantilla(1L, false, "Inactiva tipo")));
        when(plantillaRepository.findByCategoriaAndActivaTrue(Categoria.REACCIONES)).thenReturn(List.of());
        // findByActivaTrue solo trae activas; la inactiva por palabras clave no aparece aquí.
        when(plantillaRepository.findByActivaTrue()).thenReturn(List.of());

        assertThat(servicio.sugerirPlantillas(5L)).isEmpty();
    }

    @Test
    void laViaPorCategoriaRespetaElTopeDeCinco() {
        Pqrs pqrs = casoConTipo(11L, Categoria.REACCIONES, "Consulta general");
        when(pqrsRepository.findByIdConDetalle(5L)).thenReturn(Optional.of(pqrs));
        when(mensajeRepository.findByPqrsIdOrderByFechaAsc(5L)).thenReturn(List.of());
        when(plantillaRepository.findByTipoConsultaId(11L)).thenReturn(List.of());
        when(plantillaRepository.findByCategoriaAndActivaTrue(Categoria.REACCIONES)).thenReturn(List.of(
                plantilla(6L, true, "Seis"), plantilla(5L, true, "Cinco"), plantilla(4L, true, "Cuatro"),
                plantilla(3L, true, "Tres"), plantilla(2L, true, "Dos"), plantilla(1L, true, "Uno")));
        when(plantillaRepository.findByActivaTrue()).thenReturn(List.of());
        for (long id = 1; id <= 5; id++) {
            when(adjuntoRepository.findByPlantillaId(id)).thenReturn(List.of());
        }

        List<RespuestaSugeridaService.SugerenciaPlantilla> sugerencias = servicio.sugerirPlantillas(5L);

        assertThat(sugerencias).hasSize(5);
        assertThat(sugerencias).extracting(s -> s.sugerida().plantillaId()).containsExactly(1L, 2L, 3L, 4L, 5L);
        assertThat(sugerencias).extracting(RespuestaSugeridaService.SugerenciaPlantilla::origen)
                .containsOnly("Por categoría");
    }

    @Test
    void laViaPorTipoYCategoriaVanOrdenadasPorIdAscendente() {
        Pqrs pqrs = casoConTipo(11L, Categoria.REACCIONES, "Consulta");
        when(pqrsRepository.findByIdConDetalle(5L)).thenReturn(Optional.of(pqrs));
        when(mensajeRepository.findByPqrsIdOrderByFechaAsc(5L)).thenReturn(List.of());
        when(plantillaRepository.findByTipoConsultaId(11L))
                .thenReturn(List.of(plantilla(9L, true, "Nueve"), plantilla(4L, true, "Cuatro")));
        when(plantillaRepository.findByCategoriaAndActivaTrue(Categoria.REACCIONES))
                .thenReturn(List.of(plantilla(8L, true, "Ocho"), plantilla(6L, true, "Seis")));
        when(plantillaRepository.findByActivaTrue()).thenReturn(List.of());
        when(adjuntoRepository.findByPlantillaId(9L)).thenReturn(List.of());
        when(adjuntoRepository.findByPlantillaId(4L)).thenReturn(List.of());
        when(adjuntoRepository.findByPlantillaId(8L)).thenReturn(List.of());
        when(adjuntoRepository.findByPlantillaId(6L)).thenReturn(List.of());

        assertThat(servicio.sugerirPlantillas(5L)).extracting(s -> s.sugerida().plantillaId())
                .containsExactly(4L, 9L, 6L, 8L);
    }

    @Test
    void laViaPorPalabrasClaveVaPorCoincidenciasDescLuegoIdYExcluyeLasYaListadas() {
        Pqrs pqrs = casoConTipo(11L, Categoria.REACCIONES, "enrojecimiento ardor alergia");
        when(pqrsRepository.findByIdConDetalle(5L)).thenReturn(Optional.of(pqrs));
        when(mensajeRepository.findByPqrsIdOrderByFechaAsc(5L)).thenReturn(List.of());
        PlantillaRespuesta delTipo = plantillaConClaves(1L, true, "enrojecimiento");
        when(plantillaRepository.findByTipoConsultaId(11L)).thenReturn(List.of(delTipo));
        when(plantillaRepository.findByCategoriaAndActivaTrue(Categoria.REACCIONES)).thenReturn(List.of());
        PlantillaRespuesta tres = plantillaConClaves(3L, true, "enrojecimiento, ardor, alergia");
        PlantillaRespuesta dos = plantillaConClaves(2L, true, "ardor");
        when(plantillaRepository.findByActivaTrue()).thenReturn(List.of(delTipo, tres, dos));
        when(adjuntoRepository.findByPlantillaId(1L)).thenReturn(List.of());
        when(adjuntoRepository.findByPlantillaId(3L)).thenReturn(List.of());
        when(adjuntoRepository.findByPlantillaId(2L)).thenReturn(List.of());

        List<RespuestaSugeridaService.SugerenciaPlantilla> sugerencias = servicio.sugerirPlantillas(5L);

        // 1 entra por tipo; por palabras clave quedan 3 (3 coincidencias) antes de 2 (1 coincidencia).
        assertThat(sugerencias).extracting(s -> s.sugerida().plantillaId()).containsExactly(1L, 3L, 2L);
        assertThat(sugerencias).extracting(RespuestaSugeridaService.SugerenciaPlantilla::origen)
                .containsExactly("Por tipo", "Por palabras clave", "Por palabras clave");
    }

    @Test
    void sinCategoriaEnElTipoSeOmiteLaViaPorCategoria() {
        Pqrs pqrs = casoConTipo(11L, null, "enrojecimiento");
        when(pqrsRepository.findByIdConDetalle(5L)).thenReturn(Optional.of(pqrs));
        when(mensajeRepository.findByPqrsIdOrderByFechaAsc(5L)).thenReturn(List.of());
        when(plantillaRepository.findByTipoConsultaId(11L)).thenReturn(List.of());
        when(plantillaRepository.findByActivaTrue()).thenReturn(List.of(plantillaConClaves(3L, true, "enrojecimiento")));
        when(adjuntoRepository.findByPlantillaId(3L)).thenReturn(List.of());

        List<RespuestaSugeridaService.SugerenciaPlantilla> sugerencias = servicio.sugerirPlantillas(5L);

        assertThat(sugerencias).extracting(s -> s.sugerida().plantillaId()).containsExactly(3L);
        assertThat(sugerencias.get(0).origen()).isEqualTo("Por palabras clave");
    }

    @Test
    void sugerirPlantillasFallaSiElCasoNoExiste() {
        when(pqrsRepository.findByIdConDetalle(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.sugerirPlantillas(99L))
                .isInstanceOf(RecursoNoEncontradoException.class);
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

    private static Pqrs casoConAsunto(Long id, String asunto) {
        Cliente cliente = new Cliente();
        cliente.setNombre("Daniela");
        Pqrs pqrs = new Pqrs();
        pqrs.setId(id);
        pqrs.setAsunto(asunto);
        pqrs.setCliente(cliente);
        return pqrs;
    }

    private static Pqrs casoConTipo(Long tipoId, Categoria categoria, String asunto) {
        TipoConsulta tipo = new TipoConsulta();
        tipo.setId(tipoId);
        tipo.setCategoria(categoria);
        Cliente cliente = new Cliente();
        cliente.setNombre("Daniela");
        Pqrs pqrs = new Pqrs();
        pqrs.setId(5L);
        pqrs.setAsunto(asunto);
        pqrs.setCliente(cliente);
        pqrs.setTipoConsulta(tipo);
        return pqrs;
    }

    private static PlantillaRespuesta plantillaConClaves(Long id, boolean activa, String palabrasClave) {
        PlantillaRespuesta plantilla = plantilla(id, activa, "Cuerpo " + id);
        plantilla.setPalabrasClave(palabrasClave);
        return plantilla;
    }

    private static Mensaje mensaje(DireccionMensaje direccion, String cuerpo) {
        Mensaje mensaje = new Mensaje();
        mensaje.setDireccion(direccion);
        mensaje.setCuerpo(cuerpo);
        return mensaje;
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
