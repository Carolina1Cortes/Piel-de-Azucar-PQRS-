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
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.integracion.CorreoEntrante;
import co.edu.unal.apolo.integracion.LectorCorreo;
import co.edu.unal.apolo.persistencia.PqrsRepository;

/**
 * Pruebas de {@link RecepcionProgramadaService} con Mockito (sin Spring). Mockean el puerto {@link LectorCorreo}
 * (indistinto del modo: real o simulado), el servicio de recepción de M4 y el repositorio, para comprobar la
 * dedup por Message-ID, el recorte del cuerpo, el paso del Message-ID como id_externo, la confirmación de lectura
 * tras el éxito y el filtro de remitentes automáticos. Ninguna abre una conexión real.
 */
@ExtendWith(MockitoExtension.class)
class RecepcionProgramadaServiceTest {

    private static final String CUENTA_GMAIL = "buzon@gmail.com";

    @Mock
    private LectorCorreo lectorCorreo;

    @Mock
    private RecepcionCorreoService recepcionCorreoService;

    @Mock
    private PqrsRepository pqrsRepository;

    private RecepcionProgramadaService recepcionProgramadaService;

    private Pqrs pqrs;

    @BeforeEach
    void preparar() {
        recepcionProgramadaService = new RecepcionProgramadaService(lectorCorreo, recepcionCorreoService,
                pqrsRepository, CUENTA_GMAIL);
        pqrs = new Pqrs();
        pqrs.setId(1000L);
        pqrs.setIdExterno("<msg-1@gmail.com>");
    }

    private CorreoEntrante correoNormal(String messageId, String nombre, String correo, String asunto,
            String cuerpo) {
        return new CorreoEntrante(messageId, nombre, correo, asunto, cuerpo, null, null);
    }

    @Test
    void creaLaPqrsPasandoElMessageIdComoIdExternoYSinSegundoSave() {
        CorreoEntrante correo = correoNormal("<msg-1@gmail.com>", "Ana", "ana@correo.com",
                "Mi pedido no llego", "Hola, mi pedido no ha llegado.");
        when(lectorCorreo.leerNoVistos()).thenReturn(List.of(correo));
        when(pqrsRepository.existsByIdExterno("<msg-1@gmail.com>")).thenReturn(false);
        when(recepcionCorreoService.recibir(anyString(), anyString(), anyString(), anyString(), isNull(),
                anyString())).thenReturn(pqrs);

        recepcionProgramadaService.procesarCorreosNuevos();

        verify(recepcionCorreoService).recibir("Ana", "ana@correo.com", "Mi pedido no llego",
                "Hola, mi pedido no ha llegado.", null, "<msg-1@gmail.com>");
        verify(pqrsRepository, never()).save(any(Pqrs.class));
    }

    @Test
    void confirmaLaLecturaTrasCrearLaPqrsConExito() {
        CorreoEntrante correo = correoNormal("<msg-ok@gmail.com>", "Ana", "ana@correo.com",
                "Asunto", "Cuerpo");
        when(lectorCorreo.leerNoVistos()).thenReturn(List.of(correo));
        when(pqrsRepository.existsByIdExterno("<msg-ok@gmail.com>")).thenReturn(false);
        when(recepcionCorreoService.recibir(anyString(), anyString(), anyString(), anyString(), isNull(),
                anyString())).thenReturn(pqrs);

        recepcionProgramadaService.procesarCorreosNuevos();

        verify(lectorCorreo).confirmarProcesado(correo);
    }

    @Test
    void noConfirmaLaLecturaSiRecibirLanzaExcepcion() {
        CorreoEntrante correo = correoNormal("<msg-falla@gmail.com>", "Ana", "ana@correo.com",
                "Asunto", "Cuerpo");
        when(lectorCorreo.leerNoVistos()).thenReturn(List.of(correo));
        when(pqrsRepository.existsByIdExterno("<msg-falla@gmail.com>")).thenReturn(false);
        when(recepcionCorreoService.recibir(anyString(), anyString(), anyString(), anyString(), isNull(),
                anyString())).thenThrow(new RuntimeException("fallo al crear la PQRS"));

        recepcionProgramadaService.procesarCorreosNuevos();

        verify(lectorCorreo, never()).confirmarProcesado(any(CorreoEntrante.class));
    }

    @Test
    void saltaElCorreoCuyoMessageIdYaExisteYLoMarcaLeido() {
        CorreoEntrante correo = correoNormal("<msg-dup@gmail.com>", "Ana", "ana@correo.com",
                "Asunto", "Cuerpo");
        when(lectorCorreo.leerNoVistos()).thenReturn(List.of(correo));
        when(pqrsRepository.existsByIdExterno("<msg-dup@gmail.com>")).thenReturn(true);

        recepcionProgramadaService.procesarCorreosNuevos();

        verify(recepcionCorreoService, never()).recibir(anyString(), anyString(), anyString(), anyString(),
                any(), anyString());
        verify(pqrsRepository, never()).save(any(Pqrs.class));
        verify(lectorCorreo).confirmarProcesado(correo);
    }

    @Test
    void recortaElCuerpoDeMasDe4000CaracteresAntesDeRecibir() {
        String cuerpoLargo = "a".repeat(4500);
        CorreoEntrante correo = correoNormal("<msg-largo@gmail.com>", "Ana", "ana@correo.com",
                "Asunto", cuerpoLargo);
        when(lectorCorreo.leerNoVistos()).thenReturn(List.of(correo));
        when(pqrsRepository.existsByIdExterno(anyString())).thenReturn(false);
        when(recepcionCorreoService.recibir(anyString(), anyString(), anyString(), anyString(), isNull(),
                anyString())).thenReturn(pqrs);

        recepcionProgramadaService.procesarCorreosNuevos();

        ArgumentCaptor<String> cuerpoCaptor = ArgumentCaptor.forClass(String.class);
        verify(recepcionCorreoService).recibir(anyString(), anyString(), anyString(), cuerpoCaptor.capture(),
                isNull(), anyString());
        assertThat(cuerpoCaptor.getValue()).hasSize(4000);
    }

    @Test
    void noRecortaElCuerpoCorto() {
        String cuerpoCorto = "Solo unas lineas.";
        CorreoEntrante correo = correoNormal("<msg-corto@gmail.com>", "Ana", "ana@correo.com",
                "Asunto", cuerpoCorto);
        when(lectorCorreo.leerNoVistos()).thenReturn(List.of(correo));
        when(pqrsRepository.existsByIdExterno(anyString())).thenReturn(false);
        when(recepcionCorreoService.recibir(anyString(), anyString(), anyString(), anyString(), isNull(),
                anyString())).thenReturn(pqrs);

        recepcionProgramadaService.procesarCorreosNuevos();

        verify(recepcionCorreoService).recibir(anyString(), anyString(), anyString(), eq(cuerpoCorto), isNull(),
                anyString());
    }

    @Test
    void confirmaLaLecturaCuandoRecibirFallaPorCarreraDelUnique() {
        CorreoEntrante correo = correoNormal("<msg-carrera@gmail.com>", "Ana", "ana@correo.com",
                "Asunto", "Cuerpo");
        when(lectorCorreo.leerNoVistos()).thenReturn(List.of(correo));
        when(pqrsRepository.existsByIdExterno(anyString())).thenReturn(false);
        when(recepcionCorreoService.recibir(anyString(), anyString(), anyString(), anyString(), isNull(),
                anyString()))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("uq_pqrs_id_externo"));

        recepcionProgramadaService.procesarCorreosNuevos();

        verify(lectorCorreo).confirmarProcesado(correo);
    }

    @Test
    void sinCorreosNoHaceNada() {
        when(lectorCorreo.leerNoVistos()).thenReturn(List.of());

        recepcionProgramadaService.procesarCorreosNuevos();

        verify(recepcionCorreoService, never()).recibir(anyString(), anyString(), anyString(), anyString(),
                anyLong(), anyString());
        verify(lectorCorreo, never()).confirmarProcesado(any(CorreoEntrante.class));
    }

    @Test
    void omiteYMarcaLeidoElCorreoConAutoSubmittedDistintoDeNo() {
        CorreoEntrante correo = new CorreoEntrante("<msg-auto@gmail.com>", "Sistema", "sistema@correo.com",
                "Asunto", "Cuerpo", "auto-replied", null);
        when(lectorCorreo.leerNoVistos()).thenReturn(List.of(correo));

        recepcionProgramadaService.procesarCorreosNuevos();

        verificarOmitidoComoAutomatico(correo);
    }

    @Test
    void omiteYMarcaLeidoElCorreoConPrecedenceBulk() {
        verificarPrecedenceAutomatica("bulk");
    }

    @Test
    void omiteYMarcaLeidoElCorreoConPrecedenceList() {
        verificarPrecedenceAutomatica("list");
    }

    @Test
    void omiteYMarcaLeidoElCorreoConPrecedenceJunk() {
        verificarPrecedenceAutomatica("junk");
    }

    @Test
    void omiteYMarcaLeidoElCorreoDeMailerDaemon() {
        CorreoEntrante correo = new CorreoEntrante("<msg-md@gmail.com>", "Mail Delivery System",
                "mailer-daemon@googlemail.com", "Returned mail", "No se pudo entregar", null, null);
        when(lectorCorreo.leerNoVistos()).thenReturn(List.of(correo));

        recepcionProgramadaService.procesarCorreosNuevos();

        verificarOmitidoComoAutomatico(correo);
    }

    @Test
    void omiteYMarcaLeidoElCorreoDeNoReply() {
        CorreoEntrante correo = new CorreoEntrante("<msg-nr@gmail.com>", "Notificaciones",
                "no-reply@tienda.com", "Tu pedido", "Gracias por tu compra", null, null);
        when(lectorCorreo.leerNoVistos()).thenReturn(List.of(correo));

        recepcionProgramadaService.procesarCorreosNuevos();

        verificarOmitidoComoAutomatico(correo);
    }

    @Test
    void omiteYMarcaLeidoElCorreoDeNoreplySinGuion() {
        CorreoEntrante correo = new CorreoEntrante("<msg-nr2@gmail.com>", "Notificaciones",
                "noreply@tienda.com", "Tu pedido", "Gracias por tu compra", null, null);
        when(lectorCorreo.leerNoVistos()).thenReturn(List.of(correo));

        recepcionProgramadaService.procesarCorreosNuevos();

        verificarOmitidoComoAutomatico(correo);
    }

    @Test
    void omiteYMarcaLeidoElCorreoDeLaPropiaCuentaDeGmail() {
        CorreoEntrante correo = new CorreoEntrante("<msg-propio@gmail.com>", "Apolo",
                "  Buzon@Gmail.com ", "Reenvio", "Copia a mi mismo", null, null);
        when(lectorCorreo.leerNoVistos()).thenReturn(List.of(correo));

        recepcionProgramadaService.procesarCorreosNuevos();

        verificarOmitidoComoAutomatico(correo);
    }

    private void verificarPrecedenceAutomatica(String precedence) {
        CorreoEntrante correo = new CorreoEntrante("<msg-" + precedence + "@gmail.com>", "Boletin",
                "boletin@correo.com", "Novedades", "Cuerpo", null, precedence);
        when(lectorCorreo.leerNoVistos()).thenReturn(List.of(correo));

        recepcionProgramadaService.procesarCorreosNuevos();

        verificarOmitidoComoAutomatico(correo);
    }

    private void verificarOmitidoComoAutomatico(CorreoEntrante correo) {
        verify(recepcionCorreoService, never()).recibir(anyString(), anyString(), anyString(), anyString(),
                any(), anyString());
        verify(pqrsRepository, never()).existsByIdExterno(anyString());
        verify(pqrsRepository, never()).save(any(Pqrs.class));
        verify(lectorCorreo).confirmarProcesado(correo);
    }
}
