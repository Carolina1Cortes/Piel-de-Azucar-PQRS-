package co.edu.unal.apolo.servicios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;

import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.TipoConsulta;
import co.edu.unal.apolo.integracion.BuzonSimulado;
import co.edu.unal.apolo.integracion.CorreoEntrante;
import co.edu.unal.apolo.persistencia.PqrsRepository;
import co.edu.unal.apolo.persistencia.TipoConsultaRepository;

/**
 * Pruebas de {@link EntradaSimuladaService} con Mockito (M14): el simulador deposita el correo en el
 * {@link BuzonSimulado}, pide a {@link RecepcionProgramadaService} que procese y devuelve la PQRS creada
 * buscándola por su identificador, de modo que recorre el mismo camino que Gmail.
 */
@ExtendWith(MockitoExtension.class)
class EntradaSimuladaServiceTest {

    @Mock private TipoConsultaRepository tipoConsultaRepository;
    @Mock private BuzonSimulado buzon;
    @Mock private RecepcionProgramadaService recepcionProgramadaService;
    @Mock private PqrsRepository pqrsRepository;
    @Mock private AdjuntoService adjuntoService;

    private EntradaSimuladaService servicio;

    @BeforeEach
    void preparar() {
        servicio = new EntradaSimuladaService(tipoConsultaRepository, buzon, recepcionProgramadaService,
                pqrsRepository, adjuntoService);
    }

    @Test
    void registrarCorreoDepositaEnElBuzonConIdSimuladoYProcesa() {
        Pqrs creada = new Pqrs();
        creada.setId(1000L);
        ArgumentCaptor<CorreoEntrante> correoCaptor = ArgumentCaptor.forClass(CorreoEntrante.class);
        when(pqrsRepository.findByIdExterno(any())).thenReturn(Optional.of(creada));

        Pqrs resultado = servicio.registrarCorreoEntrante("Ana Torres", "ana@example.com", "Mi pedido", "Hola");

        assertThat(resultado).isSameAs(creada);
        verify(buzon).depositar(correoCaptor.capture());
        CorreoEntrante depositado = correoCaptor.getValue();
        assertThat(depositado.messageId()).startsWith("simulado-");
        assertThat(depositado.nombre()).isEqualTo("Ana Torres");
        assertThat(depositado.correo()).isEqualTo("ana@example.com");
        assertThat(depositado.asunto()).isEqualTo("Mi pedido");
        assertThat(depositado.cuerpo()).isEqualTo("Hola");
        verify(recepcionProgramadaService).procesarCorreosNuevos();
    }

    @Test
    void depositaAntesDeProcesarYProcesaAntesDeBuscarLaPqrs() {
        // El orden importa: la PQRS la crea procesarCorreosNuevos, así que se deposita, se procesa y recién
        // entonces se busca por id_externo, igual que el camino de Gmail.
        Pqrs creada = new Pqrs();
        creada.setId(2000L);
        when(pqrsRepository.findByIdExterno(any())).thenReturn(Optional.of(creada));

        servicio.registrarCorreoEntrante("Ana", "ana@example.com", "Hola", "Buenas");

        InOrder orden = org.mockito.Mockito.inOrder(buzon, recepcionProgramadaService, pqrsRepository);
        orden.verify(buzon).depositar(any(CorreoEntrante.class));
        orden.verify(recepcionProgramadaService).procesarCorreosNuevos();
        orden.verify(pqrsRepository).findByIdExterno(any());
    }

    @Test
    void siNoSeCreaLaPqrsLanzaReglaNegocio() {
        when(pqrsRepository.findByIdExterno(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.registrarCorreoEntrante("Ana", "ana@example.com", "Hola", "Buenas"))
                .isInstanceOf(ReglaNegocioException.class);
    }

    @Test
    void listarTiposConsultaOrdenaPorId() {
        List<TipoConsulta> tipos = List.of(new TipoConsulta(), new TipoConsulta());
        when(tipoConsultaRepository.findAll(Sort.by("id"))).thenReturn(tipos);

        assertThat(servicio.listarTiposConsulta()).isSameAs(tipos);
        verify(tipoConsultaRepository).findAll(Sort.by("id"));
    }

    @Test
    void conAdjuntosLosValidaYLosDepositaEnElCorreo() {
        Pqrs creada = new Pqrs();
        creada.setId(1000L);
        when(pqrsRepository.findByIdExterno(any())).thenReturn(Optional.of(creada));
        ArgumentCaptor<CorreoEntrante> correoCaptor = ArgumentCaptor.forClass(CorreoEntrante.class);
        List<ArchivoAdjunto> archivos = List.of(new ArchivoAdjunto("foto.jpg", new byte[] {1, 2, 3}));

        servicio.registrarCorreoEntrante("Ana", "ana@example.com", "Hola", "Buenas", archivos);

        verify(adjuntoService).validar(archivos, co.edu.unal.apolo.dominio.Canal.GMAIL);
        verify(buzon).depositar(correoCaptor.capture());
        assertThat(correoCaptor.getValue().adjuntos()).singleElement()
                .satisfies(a -> assertThat(a.nombre()).isEqualTo("foto.jpg"));
    }

    @Test
    void siLosAdjuntosNoSonValidosNoDepositaNada() {
        List<ArchivoAdjunto> archivos = List.of(new ArchivoAdjunto("virus.exe", new byte[] {1}));
        org.mockito.Mockito.doThrow(new ReglaNegocioException("Solo se pueden adjuntar archivos JPG, PNG o PDF"))
                .when(adjuntoService).validar(archivos, co.edu.unal.apolo.dominio.Canal.GMAIL);

        assertThatThrownBy(() -> servicio.registrarCorreoEntrante("Ana", "ana@example.com", "Hola", "Buenas", archivos))
                .isInstanceOf(ReglaNegocioException.class);
        org.mockito.Mockito.verifyNoInteractions(buzon);
    }
}
