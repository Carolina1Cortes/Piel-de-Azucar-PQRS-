package co.edu.unal.apolo.integracion;

import java.util.List;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.mail.Flags;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.Store;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

/**
 * Pruebas de {@link LectorCorreoGmail} con mocks de Jakarta Mail (Store/Folder/Message) y un {@link MimeMessage}
 * real sobre una {@link Session} vacia. Ninguna abre una conexion real: el Store se inyecta sobrescribiendo
 * {@code abrirStore()} con un mock, de modo que solo se interactua con los mocks.
 */
class LectorCorreoGmailTest {

    private static final Session SESION_VACIA = Session.getInstance(new Properties());

    private Store store;
    private Folder bandeja;

    @BeforeEach
    void prepararMocks() {
        store = mock(Store.class);
        bandeja = mock(Folder.class);
        when(store.isConnected()).thenReturn(true);
    }

    @Test
    void extraeMessageIdRemitenteNombreAsuntoYCuerpoDelCorreo() throws Exception {
        MimeMessage mensaje = construirMensaje("<msg-1@gmail.com>", "Ana Perez", "ana@correo.com",
                "Mi pedido", "Hola, consulto por mi pedido.");
        LectorCorreoGmail lector = lectorCon(mensaje);

        List<CorreoEntrante> correos = lector.leerNoVistos();

        assertThat(correos).hasSize(1);
        CorreoEntrante correo = correos.get(0);
        assertThat(correo.messageId()).isEqualTo("<msg-1@gmail.com>");
        assertThat(correo.correo()).isEqualTo("ana@correo.com");
        assertThat(correo.nombre()).isEqualTo("Ana Perez");
        assertThat(correo.asunto()).isEqualTo("Mi pedido");
        assertThat(correo.cuerpo()).isEqualTo("Hola, consulto por mi pedido.");
    }

    @Test
    void marcaCadaCorreoComoVistoYCierraCarpetaYConexion() throws Exception {
        MimeMessage mensaje = construirMensaje("<msg-2@gmail.com>", "Ana", "ana@correo.com", "Asunto", "Cuerpo");
        LectorCorreoGmail lector = lectorCon(mensaje);

        lector.leerNoVistos();

        assertThat(mensaje.isSet(Flags.Flag.SEEN)).isTrue();
        verify(bandeja).close(false);
        verify(store).close();
    }

    @Test
    void noAbreUnaConexionRealSoloUsaLosMocks() throws Exception {
        MimeMessage mensaje = construirMensaje("<msg-3@gmail.com>", "Ana", "ana@correo.com", "Asunto", "Cuerpo");
        LectorCorreoGmail lector = lectorCon(mensaje);

        lector.leerNoVistos();

        verify(store).getFolder("INBOX");
        verify(bandeja).open(Folder.READ_WRITE);
    }

    @Test
    void sinUsuarioConfiguradoNoAbreElStore() throws Exception {
        LectorCorreoGmail lector = new LectorCorreoGmail("", "", "imap.gmail.com", 993, "INBOX") {
            @Override
            protected Store abrirStore() {
                throw new AssertionError("No debe abrir el Store sin usuario");
            }
        };

        List<CorreoEntrante> correos = lector.leerNoVistos();

        assertThat(correos).isEmpty();
        verify(store, never()).getFolder(eq("INBOX"));
    }

    private LectorCorreoGmail lectorCon(Message... mensajes) throws Exception {
        when(bandeja.isOpen()).thenReturn(true);
        when(bandeja.search(org.mockito.ArgumentMatchers.any())).thenReturn(mensajes);
        return new LectorCorreoGmail("buzon@gmail.com", "clave-aplicacion", "imap.gmail.com", 993, "INBOX") {
            @Override
            protected Store abrirStore() {
                try {
                    when(store.getFolder("INBOX")).thenReturn(bandeja);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
                return store;
            }
        };
    }

    private MimeMessage construirMensaje(String messageId, String nombre, String correo, String asunto,
            String cuerpo) throws Exception {
        MimeMessage mensaje = new MimeMessage(SESION_VACIA);
        mensaje.setFrom(new InternetAddress(correo, nombre));
        mensaje.setSubject(asunto);
        mensaje.setText(cuerpo);
        mensaje.setHeader("Message-ID", messageId);
        return mensaje;
    }
}
