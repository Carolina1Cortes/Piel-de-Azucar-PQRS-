package co.edu.unal.apolo.servicios;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.integracion.CorreoEntrante;
import co.edu.unal.apolo.integracion.LectorCorreo;
import co.edu.unal.apolo.persistencia.PqrsRepository;

/**
 * Pruebas de {@link RecepcionImapService} con Mockito (sin Spring). Mockean el puerto {@link LectorCorreo}, el
 * servicio de recepcion de M4 y el repositorio, para comprobar la dedup por Message-ID, el recorte del cuerpo y
 * la sobrescritura del id_externo con el Message-ID real. Ninguna abre una conexion real.
 */
@ExtendWith(MockitoExtension.class)
class RecepcionImapServiceTest {

    @Mock
    private LectorCorreo lectorCorreo;

    @Mock
    private RecepcionCorreoService recepcionCorreoService;

    @Mock
    private PqrsRepository pqrsRepository;

    @InjectMocks
    private RecepcionImapService recepcionImapService;

    private Pqrs pqrs;

    @BeforeEach
    void prepararPqrs() {
        pqrs = new Pqrs();
        pqrs.setId(1000L);
        pqrs.setIdExterno("simulado-abc");
    }

    @Test
    void creaLaPqrsYFijaElMessageIdRealEnElIdExterno() {
        CorreoEntrante correo = new CorreoEntrante("<msg-1@gmail.com>", "Ana", "ana@correo.com",
                "Mi pedido no llego", "Hola, mi pedido no ha llegado.");
        when(lectorCorreo.leerNoVistos()).thenReturn(List.of(correo));
        when(pqrsRepository.existsByIdExterno("<msg-1@gmail.com>")).thenReturn(false);
        when(recepcionCorreoService.recibir(anyString(), anyString(), anyString(), anyString(), isNull()))
                .thenReturn(pqrs);

        recepcionImapService.procesarCorreosNuevos();

        verify(recepcionCorreoService).recibir("Ana", "ana@correo.com", "Mi pedido no llego",
                "Hola, mi pedido no ha llegado.", null);
        ArgumentCaptor<Pqrs> captor = ArgumentCaptor.forClass(Pqrs.class);
        verify(pqrsRepository).save(captor.capture());
        assertThat(captor.getValue().getIdExterno()).isEqualTo("<msg-1@gmail.com>");
    }

    @Test
    void saltaElCorreoCuyoMessageIdYaExiste() {
        CorreoEntrante correo = new CorreoEntrante("<msg-dup@gmail.com>", "Ana", "ana@correo.com",
                "Asunto", "Cuerpo");
        when(lectorCorreo.leerNoVistos()).thenReturn(List.of(correo));
        when(pqrsRepository.existsByIdExterno("<msg-dup@gmail.com>")).thenReturn(true);

        recepcionImapService.procesarCorreosNuevos();

        verify(recepcionCorreoService, never()).recibir(anyString(), anyString(), anyString(), anyString(),
                anyLong());
        verify(pqrsRepository, never()).save(any(Pqrs.class));
    }

    @Test
    void recortaElCuerpoDeMasDe4000CaracteresAntesDeRecibir() {
        String cuerpoLargo = "a".repeat(4500);
        CorreoEntrante correo = new CorreoEntrante("<msg-largo@gmail.com>", "Ana", "ana@correo.com",
                "Asunto", cuerpoLargo);
        when(lectorCorreo.leerNoVistos()).thenReturn(List.of(correo));
        when(pqrsRepository.existsByIdExterno(anyString())).thenReturn(false);
        when(recepcionCorreoService.recibir(anyString(), anyString(), anyString(), anyString(), isNull()))
                .thenReturn(pqrs);

        recepcionImapService.procesarCorreosNuevos();

        ArgumentCaptor<String> cuerpoCaptor = ArgumentCaptor.forClass(String.class);
        verify(recepcionCorreoService).recibir(anyString(), anyString(), anyString(), cuerpoCaptor.capture(),
                isNull());
        assertThat(cuerpoCaptor.getValue()).hasSize(4000);
    }

    @Test
    void noRecortaElCuerpoCorto() {
        String cuerpoCorto = "Solo unas lineas.";
        CorreoEntrante correo = new CorreoEntrante("<msg-corto@gmail.com>", "Ana", "ana@correo.com",
                "Asunto", cuerpoCorto);
        when(lectorCorreo.leerNoVistos()).thenReturn(List.of(correo));
        when(pqrsRepository.existsByIdExterno(anyString())).thenReturn(false);
        when(recepcionCorreoService.recibir(anyString(), anyString(), anyString(), anyString(), isNull()))
                .thenReturn(pqrs);

        recepcionImapService.procesarCorreosNuevos();

        verify(recepcionCorreoService).recibir(anyString(), anyString(), anyString(), eq(cuerpoCorto), isNull());
    }

    @Test
    void registraYNoPropagaLaViolacionDelUniquePorCarrera() {
        CorreoEntrante correo = new CorreoEntrante("<msg-carrera@gmail.com>", "Ana", "ana@correo.com",
                "Asunto", "Cuerpo");
        when(lectorCorreo.leerNoVistos()).thenReturn(List.of(correo));
        when(pqrsRepository.existsByIdExterno(anyString())).thenReturn(false);
        when(recepcionCorreoService.recibir(anyString(), anyString(), anyString(), anyString(), isNull()))
                .thenReturn(pqrs);
        when(pqrsRepository.save(any(Pqrs.class)))
                .thenThrow(new DataIntegrityViolationException("uq_pqrs_id_externo"));

        recepcionImapService.procesarCorreosNuevos();

        verify(pqrsRepository).save(any(Pqrs.class));
    }

    @Test
    void sinCorreosNoHaceNada() {
        when(lectorCorreo.leerNoVistos()).thenReturn(List.of());

        recepcionImapService.procesarCorreosNuevos();

        verify(recepcionCorreoService, never()).recibir(anyString(), anyString(), anyString(), anyString(),
                anyLong());
        verify(pqrsRepository, never()).save(any(Pqrs.class));
    }
}
