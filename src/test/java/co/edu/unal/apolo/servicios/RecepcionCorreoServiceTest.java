package co.edu.unal.apolo.servicios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import co.edu.unal.apolo.dominio.Canal;
import co.edu.unal.apolo.dominio.Categoria;
import co.edu.unal.apolo.dominio.Cliente;
import co.edu.unal.apolo.dominio.DireccionMensaje;
import co.edu.unal.apolo.dominio.EstadoPqrs;
import co.edu.unal.apolo.dominio.Mensaje;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.Prioridad;
import co.edu.unal.apolo.dominio.TipoConsulta;
import co.edu.unal.apolo.integracion.AdjuntoEntrante;
import co.edu.unal.apolo.integracion.CanalMensajeria;
import co.edu.unal.apolo.persistencia.ClienteRepository;
import co.edu.unal.apolo.persistencia.MensajeRepository;
import co.edu.unal.apolo.persistencia.PqrsRepository;
import co.edu.unal.apolo.persistencia.TipoConsultaRepository;

@ExtendWith(MockitoExtension.class)
class RecepcionCorreoServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 11, 4);
    private static final byte[] FIRMA_JPG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] FIRMA_PDF = {'%', 'P', 'D', 'F', '-'};

    @Mock private ClienteRepository clienteRepository;
    @Mock private TipoConsultaRepository tipoConsultaRepository;
    @Mock private PqrsRepository pqrsRepository;
    @Mock private MensajeRepository mensajeRepository;
    @Mock private DiasHabilesService diasHabiles;
    @Mock private ClasificacionService clasificacionService;
    @Mock private AdjuntoService adjuntoService;
    @Mock private co.edu.unal.apolo.persistencia.PlantillaRespuestaRepository plantillaRepository;
    @Mock private NotificacionService notificacionService;
    @Mock private CanalMensajeria canal;

    private RecepcionCorreoService servicio;

    @BeforeEach
    void preparar() {
        Clock reloj = Clock.fixed(Instant.parse("2026-11-04T15:00:00Z"), ZoneId.of("UTC"));
        servicio = new RecepcionCorreoService(clienteRepository, tipoConsultaRepository, pqrsRepository,
                mensajeRepository, diasHabiles, clasificacionService, adjuntoService, plantillaRepository,
                notificacionService, reloj, canal);
    }

    @Test
    void conTipoExplicitoUsaEseTipoYNoClasifica() {
        TipoConsulta reaccion = tipo(7L, Categoria.REACCIONES, Prioridad.CRITICA);
        when(tipoConsultaRepository.findById(7L)).thenReturn(Optional.of(reaccion));
        when(clienteRepository.findByCorreo("ana@example.com")).thenReturn(Optional.empty());
        when(diasHabiles.calcularFechaLimite(HOY)).thenReturn(LocalDate.of(2026, 11, 25));
        asignarIdAlGuardar();

        Pqrs pqrs = servicio.recibir("  Ana Torres ", " Ana@Example.com ", " Me salió una alergia ",
                " Me ardió la cara después de usar el sérum. ", 7L, null);

        assertThat(pqrs.getIdExterno()).startsWith("simulado-");
        assertThat(pqrs.getCanal()).isEqualTo(Canal.GMAIL);
        assertThat(pqrs.getEstado()).isEqualTo(EstadoPqrs.PENDIENTE);
        assertThat(pqrs.getPrioridad()).isEqualTo(Prioridad.CRITICA);
        assertThat(pqrs.getAsunto()).isEqualTo("Me salió una alergia");
        assertThat(pqrs.getFechaLlegada()).isEqualTo(LocalDateTime.of(2026, 11, 4, 15, 0));
        assertThat(pqrs.getFechaLimite()).isEqualTo(LocalDate.of(2026, 11, 25));
        assertThat(pqrs.getResponsable()).isNull();
        assertThat(pqrs.getTipoConsulta()).isSameAs(reaccion);
        assertThat(pqrs.getCliente().getNombre()).isEqualTo("Ana Torres");
        assertThat(pqrs.getCliente().getCorreo()).isEqualTo("ana@example.com");
        assertThat(pqrs.getRadicado()).isEqualTo("PQRS-2026-001005");
        verify(pqrsRepository).save(pqrs);
        verifyNoInteractions(clasificacionService);

        ArgumentCaptor<Mensaje> captor = ArgumentCaptor.forClass(Mensaje.class);
        verify(mensajeRepository, times(2)).save(captor.capture());
        List<Mensaje> guardados = captor.getAllValues();

        Mensaje entrante = guardados.get(0);
        assertThat(entrante.getDireccion()).isEqualTo(DireccionMensaje.ENTRANTE);
        assertThat(entrante.getCuerpo()).isEqualTo("Me ardió la cara después de usar el sérum.");
        assertThat(entrante.getPqrs()).isSameAs(pqrs);
        assertThat(entrante.isAutomatico()).isFalse();

        Mensaje saliente = guardados.get(1);
        assertThat(saliente.getDireccion()).isEqualTo(DireccionMensaje.SALIENTE);
        assertThat(saliente.isAutomatico()).isTrue();
        assertThat(saliente.getAutor()).isNull();
        assertThat(saliente.getPqrs()).isSameAs(pqrs);
        assertThat(saliente.getAsunto()).isEqualTo("Recibimos tu solicitud - Radicado PQRS-2026-001005");
        assertThat(saliente.getCuerpo()).contains("Hola Ana Torres", "PQRS-2026-001005", "25/11/2026");
        verify(canal).enviar(saliente);
    }

    @Test
    void sinTipoClasificaAutomaticamenteYUsaElTipoDevuelto() {
        TipoConsulta seguimiento = tipo(3L, Categoria.ENVIOS_ENTREGAS, Prioridad.MEDIA);
        when(clasificacionService.clasificar("Mi envío", "¿Cuándo llega?")).thenReturn(seguimiento);
        when(clienteRepository.findByCorreo("ana@example.com")).thenReturn(Optional.empty());
        when(diasHabiles.calcularFechaLimite(HOY)).thenReturn(LocalDate.of(2026, 11, 25));
        asignarIdAlGuardar();

        Pqrs pqrs = servicio.recibir("Ana", "ana@example.com", "Mi envío", "¿Cuándo llega?", null, null);

        assertThat(pqrs.getTipoConsulta()).isSameAs(seguimiento);
        assertThat(pqrs.getPrioridad()).isEqualTo(Prioridad.MEDIA);
        verify(clasificacionService).clasificar("Mi envío", "¿Cuándo llega?");
        verify(tipoConsultaRepository, never()).findById(any());
    }

    @Test
    void sinTipoYSinCoincidenciasQuedaPorClasificarPeroIgualEnviaElAcuse() {
        TipoConsulta porClasificar = tipo(17L, Categoria.POR_CLASIFICAR, Prioridad.MEDIA);
        when(clasificacionService.clasificar("Hola", "Buenas")).thenReturn(porClasificar);
        when(clienteRepository.findByCorreo("ana@example.com")).thenReturn(Optional.empty());
        when(diasHabiles.calcularFechaLimite(HOY)).thenReturn(LocalDate.of(2026, 11, 25));
        asignarIdAlGuardar();

        Pqrs pqrs = servicio.recibir("Ana", "ana@example.com", "Hola", "Buenas", null, null);

        assertThat(pqrs.getTipoConsulta()).isSameAs(porClasificar);
        assertThat(pqrs.getTipoConsulta().getCategoria()).isEqualTo(Categoria.POR_CLASIFICAR);
        assertThat(pqrs.getEstado()).isEqualTo(EstadoPqrs.PENDIENTE);
        verify(mensajeRepository, times(2)).save(any());
        verify(canal).enviar(any());
    }

    @Test
    void reutilizaLaPersonaClienteSiYaExistePorCorreo() {
        Cliente existente = new Cliente();
        existente.setNombre("Camila Rojas");
        existente.setCorreo("camila.rojas@example.com");
        when(tipoConsultaRepository.findById(3L)).thenReturn(Optional.of(tipo(3L, Categoria.ENVIOS_ENTREGAS, Prioridad.MEDIA)));
        when(clienteRepository.findByCorreo("camila.rojas@example.com")).thenReturn(Optional.of(existente));
        when(diasHabiles.calcularFechaLimite(HOY)).thenReturn(LocalDate.of(2026, 11, 25));
        asignarIdAlGuardar();

        Pqrs pqrs = servicio.recibir("Camila R.", "camila.rojas@example.com", "Mi envío", "¿Dónde está?", 3L, null);

        assertThat(pqrs.getCliente()).isSameAs(existente);
        verify(clienteRepository, never()).save(any());
    }

    @Test
    void exigeTodosLosCamposDeTexto() {
        assertThatThrownBy(() -> servicio.recibir(" ", "a@b.co", "Asunto", "Texto", 1L, null))
                .isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> servicio.recibir("Ana", null, "Asunto", "Texto", 1L, null))
                .isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> servicio.recibir("Ana", "a@b.co", "", "Texto", 1L, null))
                .isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> servicio.recibir("Ana", "a@b.co", "Asunto", " ", 1L, null))
                .isInstanceOf(ReglaNegocioException.class);
        verify(pqrsRepository, never()).save(any());
        verifyNoInteractions(clasificacionService);
    }

    @Test
    void fallaSiElTipoDeConsultaExplicitoNoExiste() {
        when(tipoConsultaRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.recibir("Ana", "a@b.co", "Asunto", "Texto", 99L, null))
                .isInstanceOf(RecursoNoEncontradoException.class);
        verify(pqrsRepository, never()).save(any());
    }

    @Test
    void conIdExternoConTextoCreaLaPqrsConEseIdExternoExacto() {
        when(tipoConsultaRepository.findById(3L))
                .thenReturn(Optional.of(tipo(3L, Categoria.ENVIOS_ENTREGAS, Prioridad.MEDIA)));
        when(clienteRepository.findByCorreo("ana@example.com")).thenReturn(Optional.empty());
        when(diasHabiles.calcularFechaLimite(HOY)).thenReturn(LocalDate.of(2026, 11, 25));
        asignarIdAlGuardar();

        Pqrs pqrs = servicio.recibir("Ana", "ana@example.com", "Mi envío", "¿Dónde está?", 3L,
                "<msg-real@gmail.com>");

        assertThat(pqrs.getIdExterno()).isEqualTo("<msg-real@gmail.com>");
        assertThat(pqrs.getIdExterno()).doesNotStartWith("simulado-");
    }

    @Test
    void conMessageIdRealGuardaLaReferenciaDelHiloTalCual() {
        when(tipoConsultaRepository.findById(3L))
                .thenReturn(Optional.of(tipo(3L, Categoria.ENVIOS_ENTREGAS, Prioridad.MEDIA)));
        when(clienteRepository.findByCorreo("ana@example.com")).thenReturn(Optional.empty());
        when(diasHabiles.calcularFechaLimite(HOY)).thenReturn(LocalDate.of(2026, 11, 25));
        asignarIdAlGuardar();

        Pqrs pqrs = servicio.recibir("Ana", "ana@example.com", "Mi envío", "¿Dónde está?", 3L,
                "<msg-real@gmail.com>");

        assertThat(pqrs.getReferenciaHilo()).isEqualTo("<msg-real@gmail.com>");
    }

    @Test
    void conIdExternoEnBlancoNoGuardaReferenciaDelHilo() {
        when(tipoConsultaRepository.findById(3L))
                .thenReturn(Optional.of(tipo(3L, Categoria.ENVIOS_ENTREGAS, Prioridad.MEDIA)));
        when(clienteRepository.findByCorreo("ana@example.com")).thenReturn(Optional.empty());
        when(diasHabiles.calcularFechaLimite(HOY)).thenReturn(LocalDate.of(2026, 11, 25));
        asignarIdAlGuardar();

        Pqrs pqrs = servicio.recibir("Ana", "ana@example.com", "Mi envío", "¿Dónde está?", 3L, "   ");

        assertThat(pqrs.getReferenciaHilo()).isNull();
    }

    @Test
    void conIdExternoEnBlancoGeneraUnoConPrefijoSimulado() {
        when(tipoConsultaRepository.findById(3L))
                .thenReturn(Optional.of(tipo(3L, Categoria.ENVIOS_ENTREGAS, Prioridad.MEDIA)));
        when(clienteRepository.findByCorreo("ana@example.com")).thenReturn(Optional.empty());
        when(diasHabiles.calcularFechaLimite(HOY)).thenReturn(LocalDate.of(2026, 11, 25));
        asignarIdAlGuardar();

        Pqrs pqrs = servicio.recibir("Ana", "ana@example.com", "Mi envío", "¿Dónde está?", 3L, "   ");

        assertThat(pqrs.getIdExterno()).startsWith("simulado-");
    }

    @Test
    void conAdjuntosValidosLosGuardaLigadosAlMensajeEntrante() {
        when(tipoConsultaRepository.findById(3L))
                .thenReturn(Optional.of(tipo(3L, Categoria.ENVIOS_ENTREGAS, Prioridad.MEDIA)));
        when(clienteRepository.findByCorreo("ana@example.com")).thenReturn(Optional.empty());
        when(diasHabiles.calcularFechaLimite(HOY)).thenReturn(LocalDate.of(2026, 11, 25));
        asignarIdAlGuardar();

        List<AdjuntoEntrante> adjuntos = List.of(
                new AdjuntoEntrante("foto.jpg", FIRMA_JPG),
                new AdjuntoEntrante("comprobante.pdf", FIRMA_PDF));
        servicio.recibir("Ana", "ana@example.com", "Mi envío", "Adjunto comprobante", 3L,
                "<msg-adj@gmail.com>", adjuntos);

        ArgumentCaptor<Mensaje> mensajeCaptor = ArgumentCaptor.forClass(Mensaje.class);
        verify(mensajeRepository, times(2)).save(mensajeCaptor.capture());
        Mensaje entrante = mensajeCaptor.getAllValues().get(0);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ArchivoAdjunto>> archivosCaptor = ArgumentCaptor.forClass(List.class);
        verify(adjuntoService).validar(archivosCaptor.capture(), eq(Canal.GMAIL));
        verify(adjuntoService).guardar(eq(entrante), any());
        assertThat(archivosCaptor.getValue()).extracting(ArchivoAdjunto::nombre)
                .containsExactly("foto.jpg", "comprobante.pdf");
    }

    @Test
    void sinAdjuntosNoLlamaAlServicioDeAdjuntos() {
        when(tipoConsultaRepository.findById(3L))
                .thenReturn(Optional.of(tipo(3L, Categoria.ENVIOS_ENTREGAS, Prioridad.MEDIA)));
        when(clienteRepository.findByCorreo("ana@example.com")).thenReturn(Optional.empty());
        when(diasHabiles.calcularFechaLimite(HOY)).thenReturn(LocalDate.of(2026, 11, 25));
        asignarIdAlGuardar();

        servicio.recibir("Ana", "ana@example.com", "Mi envío", "Sin adjuntos", 3L, null, List.of());

        verifyNoInteractions(adjuntoService);
    }

    @Test
    void siUnAdjuntoNoEsDeTipoPermitidoNoGuardaNada() {
        when(tipoConsultaRepository.findById(3L))
                .thenReturn(Optional.of(tipo(3L, Categoria.ENVIOS_ENTREGAS, Prioridad.MEDIA)));
        when(clienteRepository.findByCorreo("ana@example.com")).thenReturn(Optional.empty());
        when(diasHabiles.calcularFechaLimite(HOY)).thenReturn(LocalDate.of(2026, 11, 25));
        asignarIdAlGuardar();
        org.mockito.Mockito.doThrow(new ReglaNegocioException("Solo se pueden adjuntar archivos JPG, PNG o PDF"))
                .when(adjuntoService).validar(any(), eq(Canal.GMAIL));

        List<AdjuntoEntrante> adjuntos = List.of(new AdjuntoEntrante("notas.txt", "texto".getBytes()));

        assertThatThrownBy(() -> servicio.recibir("Ana", "ana@example.com", "Mi envío", "Adjunto raro", 3L,
                "<msg-txt@gmail.com>", adjuntos))
                .isInstanceOf(ReglaNegocioException.class);
        verify(adjuntoService, never()).guardar(any(), any());
    }

    @Test
    void siUnAdjuntoSuperaElTamanoNoGuardaNada() {
        when(tipoConsultaRepository.findById(3L))
                .thenReturn(Optional.of(tipo(3L, Categoria.ENVIOS_ENTREGAS, Prioridad.MEDIA)));
        when(clienteRepository.findByCorreo("ana@example.com")).thenReturn(Optional.empty());
        when(diasHabiles.calcularFechaLimite(HOY)).thenReturn(LocalDate.of(2026, 11, 25));
        asignarIdAlGuardar();
        org.mockito.Mockito.doThrow(new ReglaNegocioException("pesa demasiado"))
                .when(adjuntoService).validar(any(), eq(Canal.GMAIL));

        List<AdjuntoEntrante> adjuntos = List.of(new AdjuntoEntrante("grande.pdf", FIRMA_PDF));

        assertThatThrownBy(() -> servicio.recibir("Ana", "ana@example.com", "Mi envío", "Adjunto grande", 3L,
                "<msg-grande@gmail.com>", adjuntos))
                .isInstanceOf(ReglaNegocioException.class);
        verify(adjuntoService, never()).guardar(any(), any());
    }

    @Test
    void unCasoAutomaticoNoCriticoConPlantillaActivaQuedaPendienteDeAutomatizacionYNotifica() {
        TipoConsulta auto = tipo(1L, Categoria.PEDIDOS, Prioridad.MEDIA);
        auto.setAutomatizacion(co.edu.unal.apolo.dominio.TipoAutomatizacion.AUTOMATICA);
        when(tipoConsultaRepository.findById(1L)).thenReturn(Optional.of(auto));
        when(clienteRepository.findByCorreo("ana@example.com")).thenReturn(Optional.empty());
        when(diasHabiles.calcularFechaLimite(HOY)).thenReturn(LocalDate.of(2026, 11, 25));
        asignarIdAlGuardar();
        co.edu.unal.apolo.dominio.PlantillaRespuesta plantilla = new co.edu.unal.apolo.dominio.PlantillaRespuesta();
        plantilla.setId(7L);
        when(plantillaRepository.findByTipoConsultaIdAndActivaTrue(1L)).thenReturn(List.of(plantilla));

        Pqrs pqrs = servicio.recibir("Ana", "ana@example.com", "Estado de mi pedido", "¿Cómo va?", 1L, null);

        assertThat(pqrs.getAutomatizacionEstado())
                .isEqualTo(co.edu.unal.apolo.dominio.EstadoAutomatizacion.PENDIENTE);
        assertThat(pqrs.getPlantillaPropuesta()).isSameAs(plantilla);
        verify(notificacionService).notificarAutomatizacionPendiente(pqrs);
        verify(notificacionService, never()).notificarCasoCritico(any());
    }

    @Test
    void unCasoAutomaticoSinPlantillaActivaNoQuedaPendienteNiNotifica() {
        TipoConsulta auto = tipo(1L, Categoria.PEDIDOS, Prioridad.MEDIA);
        auto.setAutomatizacion(co.edu.unal.apolo.dominio.TipoAutomatizacion.AUTOMATICA);
        when(tipoConsultaRepository.findById(1L)).thenReturn(Optional.of(auto));
        when(clienteRepository.findByCorreo("ana@example.com")).thenReturn(Optional.empty());
        when(diasHabiles.calcularFechaLimite(HOY)).thenReturn(LocalDate.of(2026, 11, 25));
        asignarIdAlGuardar();
        when(plantillaRepository.findByTipoConsultaIdAndActivaTrue(1L)).thenReturn(List.of());

        Pqrs pqrs = servicio.recibir("Ana", "ana@example.com", "Estado de mi pedido", "¿Cómo va?", 1L, null);

        assertThat(pqrs.getAutomatizacionEstado()).isNull();
        verify(notificacionService, never()).notificarAutomatizacionPendiente(any());
    }

    @Test
    void unCasoCriticoNotificaYNoQuedaPendienteDeAutomatizacion() {
        TipoConsulta reaccion = tipo(16L, Categoria.REACCIONES, Prioridad.CRITICA);
        reaccion.setAutomatizacion(co.edu.unal.apolo.dominio.TipoAutomatizacion.ATENCION_HUMANA);
        when(tipoConsultaRepository.findById(16L)).thenReturn(Optional.of(reaccion));
        when(clienteRepository.findByCorreo("ana@example.com")).thenReturn(Optional.empty());
        when(diasHabiles.calcularFechaLimite(HOY)).thenReturn(LocalDate.of(2026, 11, 25));
        asignarIdAlGuardar();

        Pqrs pqrs = servicio.recibir("Ana", "ana@example.com", "Me salió una alergia", "Ardor en la cara", 16L, null);

        verify(notificacionService).notificarCasoCritico(pqrs);
        assertThat(pqrs.getAutomatizacionEstado()).isNull();
        verify(plantillaRepository, never()).findByTipoConsultaIdAndActivaTrue(any());
    }

    @Test
    void unCasoNoAutomaticoNiCriticoNoTocaLaAutomatizacionNiNotifica() {
        TipoConsulta asistida = tipo(2L, Categoria.PEDIDOS, Prioridad.ALTA);
        asistida.setAutomatizacion(co.edu.unal.apolo.dominio.TipoAutomatizacion.ASISTIDA);
        when(tipoConsultaRepository.findById(2L)).thenReturn(Optional.of(asistida));
        when(clienteRepository.findByCorreo("ana@example.com")).thenReturn(Optional.empty());
        when(diasHabiles.calcularFechaLimite(HOY)).thenReturn(LocalDate.of(2026, 11, 25));
        asignarIdAlGuardar();

        Pqrs pqrs = servicio.recibir("Ana", "ana@example.com", "Mi pedido no llega", "¿Dónde está?", 2L, null);

        assertThat(pqrs.getAutomatizacionEstado()).isNull();
        verifyNoInteractions(notificacionService);
        verify(plantillaRepository, never()).findByTipoConsultaIdAndActivaTrue(any());
    }

    @Test
    void generaElRadicadoConElAnioYElIdConCerosALaIzquierda() {
        assertThat(RecepcionCorreoService.generarRadicado(2026, 7)).isEqualTo("PQRS-2026-000007");
    }

    private void asignarIdAlGuardar() {
        when(pqrsRepository.save(any())).thenAnswer(invocacion -> {
            Pqrs p = invocacion.getArgument(0);
            ReflectionTestUtils.setField(p, "id", 1005L);
            return p;
        });
    }

    private TipoConsulta tipo(Long id, Categoria categoria, Prioridad prioridad) {
        TipoConsulta tipo = new TipoConsulta();
        tipo.setId(id);
        tipo.setDescripcion("Tipo de prueba");
        tipo.setCategoria(categoria);
        tipo.setPrioridadPorDefecto(prioridad);
        return tipo;
    }
}
