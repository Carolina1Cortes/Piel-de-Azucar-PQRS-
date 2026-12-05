package co.edu.unal.apolo.integracion;

import java.util.List;
import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.springframework.util.unit.DataSize;

import co.edu.unal.apolo.configuracion.AdjuntosPropiedades;
import jakarta.activation.DataHandler;
import jakarta.mail.BodyPart;
import jakarta.mail.Flags;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.Store;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import jakarta.mail.util.ByteArrayDataSource;

/**
 * Pruebas de {@link LectorCorreoGmail} con mocks de Jakarta Mail (Store/Folder/Message) y un {@link MimeMessage}
 * real sobre una {@link Session} vacia. Ninguna abre una conexion real: el Store se inyecta sobrescribiendo
 * {@code abrirStore()} con un mock, de modo que solo se interactua con los mocks.
 */
class LectorCorreoGmailTest {

    private static final Session SESION_VACIA = Session.getInstance(new Properties());
    private static final AdjuntosPropiedades ADJUNTOS =
            new AdjuntosPropiedades(Map.of("gmail", DataSize.ofKilobytes(100)));
    private static final byte[] FIRMA_JPG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] FIRMA_PDF = {'%', 'P', 'D', 'F', '-'};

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
    void leerNoVistosYaNoMarcaComoVistoPeroCierraCarpetaYConexion() throws Exception {
        MimeMessage mensaje = construirMensaje("<msg-2@gmail.com>", "Ana", "ana@correo.com", "Asunto", "Cuerpo");
        LectorCorreoGmail lector = lectorCon(mensaje);

        lector.leerNoVistos();

        assertThat(mensaje.isSet(Flags.Flag.SEEN)).isFalse();
        verify(bandeja).open(Folder.READ_ONLY);
        verify(bandeja).close(false);
        verify(store).close();
    }

    @Test
    void noAbreUnaConexionRealSoloUsaLosMocks() throws Exception {
        MimeMessage mensaje = construirMensaje("<msg-3@gmail.com>", "Ana", "ana@correo.com", "Asunto", "Cuerpo");
        LectorCorreoGmail lector = lectorCon(mensaje);

        lector.leerNoVistos();

        verify(store).getFolder("INBOX");
        verify(bandeja).open(Folder.READ_ONLY);
    }

    @Test
    void confirmarProcesadoReabreEnEscrituraYMarcaSeenPorMessageId() throws Exception {
        MimeMessage mensaje = construirMensaje("<msg-4@gmail.com>", "Ana", "ana@correo.com", "Asunto", "Cuerpo");
        LectorCorreoGmail lector = lectorCon(mensaje);
        CorreoEntrante correo = new CorreoEntrante("<msg-4@gmail.com>", "Ana", "ana@correo.com", "Asunto",
                "Cuerpo", null, null);

        lector.confirmarProcesado(correo);

        assertThat(mensaje.isSet(Flags.Flag.SEEN)).isTrue();
        verify(bandeja).open(Folder.READ_WRITE);
        verify(bandeja).close(false);
        verify(store).close();
    }

    @Test
    void confirmarProcesadoSinMessageIdNoAbreElStore() {
        LectorCorreoGmail lector = new LectorCorreoGmail("buzon@gmail.com", "clave", "imap.gmail.com", 993,
                "INBOX", ADJUNTOS) {
            @Override
            protected Store abrirStore() {
                throw new AssertionError("No debe abrir el Store sin Message-ID");
            }
        };
        CorreoEntrante correo = new CorreoEntrante("  ", "Ana", "ana@correo.com", "Asunto", "Cuerpo", null, null);

        lector.confirmarProcesado(correo);
    }

    @Test
    void extraeElTextoPlanoDeUnMultipartAnidado() throws Exception {
        MimeMultipart alternativa = new MimeMultipart("alternative");
        BodyPart plano = new MimeBodyPart();
        plano.setText("Texto plano interno");
        BodyPart html = new MimeBodyPart();
        html.setContent("<p>Hola <b>mundo</b></p>", "text/html; charset=utf-8");
        alternativa.addBodyPart(html);
        alternativa.addBodyPart(plano);

        MimeBodyPart contenedor = new MimeBodyPart();
        contenedor.setContent(alternativa);
        MimeMultipart mixto = new MimeMultipart("mixed");
        mixto.addBodyPart(contenedor);

        MimeMessage mensaje = construirMensajeMultipart("<msg-mp@gmail.com>", "Ana", "ana@correo.com",
                "Asunto", mixto);
        LectorCorreoGmail lector = lectorCon(mensaje);

        List<CorreoEntrante> correos = lector.leerNoVistos();

        assertThat(correos).hasSize(1);
        assertThat(correos.get(0).cuerpo()).isEqualTo("Texto plano interno");
    }

    @Test
    void sinTextoPlanoUsaElHtmlSinEtiquetas() throws Exception {
        MimeMultipart alternativa = new MimeMultipart("alternative");
        BodyPart html = new MimeBodyPart();
        html.setContent("<html><body><p>Hola &amp; bienvenido</p></body></html>", "text/html; charset=utf-8");
        alternativa.addBodyPart(html);

        MimeMessage mensaje = construirMensajeMultipart("<msg-html@gmail.com>", "Ana", "ana@correo.com",
                "Asunto", alternativa);
        LectorCorreoGmail lector = lectorCon(mensaje);

        List<CorreoEntrante> correos = lector.leerNoVistos();

        assertThat(correos).hasSize(1);
        assertThat(correos.get(0).cuerpo()).isEqualTo("Hola & bienvenido");
    }

    @Test
    void asuntoVacioSeSaneaATextoPorDefecto() throws Exception {
        MimeMessage mensaje = construirMensaje("<msg-sa@gmail.com>", "Ana", "ana@correo.com", "", "Cuerpo");
        LectorCorreoGmail lector = lectorCon(mensaje);

        List<CorreoEntrante> correos = lector.leerNoVistos();

        assertThat(correos.get(0).asunto()).isEqualTo("(Sin asunto)");
    }

    @Test
    void cuerpoVacioSeSaneaATextoPorDefecto() throws Exception {
        MimeMessage mensaje = construirMensaje("<msg-sc@gmail.com>", "Ana", "ana@correo.com", "Asunto", "");
        LectorCorreoGmail lector = lectorCon(mensaje);

        List<CorreoEntrante> correos = lector.leerNoVistos();

        assertThat(correos.get(0).cuerpo()).isEqualTo("(Mensaje sin texto)");
    }

    @Test
    void copiaLasCabecerasAutoSubmittedYPrecedence() throws Exception {
        MimeMessage mensaje = construirMensaje("<msg-h@gmail.com>", "Ana", "ana@correo.com", "Asunto", "Cuerpo");
        mensaje.setHeader("Auto-Submitted", "auto-replied");
        mensaje.setHeader("Precedence", "bulk");
        LectorCorreoGmail lector = lectorCon(mensaje);

        List<CorreoEntrante> correos = lector.leerNoVistos();

        assertThat(correos.get(0).autoSubmitted()).isEqualTo("auto-replied");
        assertThat(correos.get(0).precedence()).isEqualTo("bulk");
    }

    @Test
    void sinUsuarioConfiguradoNoAbreElStore() throws Exception {
        LectorCorreoGmail lector = new LectorCorreoGmail("", "", "imap.gmail.com", 993, "INBOX", ADJUNTOS) {
            @Override
            protected Store abrirStore() {
                throw new AssertionError("No debe abrir el Store sin usuario");
            }
        };

        List<CorreoEntrante> correos = lector.leerNoVistos();

        assertThat(correos).isEmpty();
        verify(store, never()).getFolder(eq("INBOX"));
    }

    @Test
    void extraeSoloLosAdjuntosJpgPngYPdfDelCorreo() throws Exception {
        MimeMultipart mixto = new MimeMultipart("mixed");
        BodyPart cuerpo = new MimeBodyPart();
        cuerpo.setText("Hola, adjunto mi comprobante.");
        mixto.addBodyPart(cuerpo);
        mixto.addBodyPart(adjunto("foto.jpg", "image/jpeg", FIRMA_JPG, 10));
        mixto.addBodyPart(adjunto("comprobante.pdf", "application/pdf", FIRMA_PDF, 20));

        MimeMessage mensaje = construirMensajeMultipart("<msg-adj@gmail.com>", "Ana", "ana@correo.com",
                "Asunto", mixto);
        LectorCorreoGmail lector = lectorCon(mensaje);

        List<CorreoEntrante> correos = lector.leerNoVistos();

        assertThat(correos).hasSize(1);
        assertThat(correos.get(0).adjuntos()).extracting(AdjuntoEntrante::nombre)
                .containsExactly("foto.jpg", "comprobante.pdf");
    }

    @Test
    void ignoraElAdjuntoDeTipoNoPermitido() throws Exception {
        MimeMultipart mixto = new MimeMultipart("mixed");
        BodyPart cuerpo = new MimeBodyPart();
        cuerpo.setText("Hola.");
        mixto.addBodyPart(cuerpo);
        mixto.addBodyPart(adjunto("notas.txt", "text/plain", "texto".getBytes(), 0));
        mixto.addBodyPart(adjunto("foto.jpg", "image/jpeg", FIRMA_JPG, 10));

        MimeMessage mensaje = construirMensajeMultipart("<msg-txt@gmail.com>", "Ana", "ana@correo.com",
                "Asunto", mixto);
        LectorCorreoGmail lector = lectorCon(mensaje);

        List<CorreoEntrante> correos = lector.leerNoVistos();

        assertThat(correos.get(0).adjuntos()).extracting(AdjuntoEntrante::nombre).containsExactly("foto.jpg");
    }

    @Test
    void ignoraElAdjuntoQueSuperaElMaximoDelCanal() throws Exception {
        MimeMultipart mixto = new MimeMultipart("mixed");
        BodyPart cuerpo = new MimeBodyPart();
        cuerpo.setText("Hola.");
        mixto.addBodyPart(cuerpo);
        // El maximo de gmail en las pruebas es 100 KB: este PDF de 200 KB se ignora.
        mixto.addBodyPart(adjunto("grande.pdf", "application/pdf", FIRMA_PDF, 200 * 1024));
        mixto.addBodyPart(adjunto("chica.jpg", "image/jpeg", FIRMA_JPG, 10));

        MimeMessage mensaje = construirMensajeMultipart("<msg-grande@gmail.com>", "Ana", "ana@correo.com",
                "Asunto", mixto);
        LectorCorreoGmail lector = lectorCon(mensaje);

        List<CorreoEntrante> correos = lector.leerNoVistos();

        assertThat(correos.get(0).adjuntos()).extracting(AdjuntoEntrante::nombre).containsExactly("chica.jpg");
    }

    /**
     * Arma una parte adjunta con su firma al inicio y relleno hasta {@code tamanoTotal} bytes (como mínimo la
     * firma), marcada como ATTACHMENT con nombre de archivo, para probar el filtro de tipo y de tamaño.
     */
    private BodyPart adjunto(String nombre, String tipoMime, byte[] firma, int tamanoTotal) throws Exception {
        int largo = Math.max(firma.length, tamanoTotal);
        byte[] contenido = new byte[largo];
        System.arraycopy(firma, 0, contenido, 0, firma.length);
        MimeBodyPart parte = new MimeBodyPart();
        parte.setDataHandler(new DataHandler(new ByteArrayDataSource(contenido, tipoMime)));
        parte.setFileName(nombre);
        parte.setDisposition(Part.ATTACHMENT);
        return parte;
    }

    private LectorCorreoGmail lectorCon(Message... mensajes) throws Exception {
        when(bandeja.isOpen()).thenReturn(true);
        when(bandeja.search(org.mockito.ArgumentMatchers.any())).thenReturn(mensajes);
        return new LectorCorreoGmail("buzon@gmail.com", "clave-aplicacion", "imap.gmail.com", 993, "INBOX",
                ADJUNTOS) {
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

    private MimeMessage construirMensajeMultipart(String messageId, String nombre, String correo, String asunto,
            MimeMultipart contenido) throws Exception {
        MimeMessage mensaje = new MimeMessage(SESION_VACIA);
        mensaje.setFrom(new InternetAddress(correo, nombre));
        mensaje.setSubject(asunto);
        mensaje.setContent(contenido);
        mensaje.setHeader("Message-ID", messageId);
        mensaje.saveChanges();
        mensaje.setHeader("Message-ID", messageId);
        return mensaje;
    }
}
