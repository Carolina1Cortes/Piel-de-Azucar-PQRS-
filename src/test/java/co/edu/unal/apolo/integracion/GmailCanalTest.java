package co.edu.unal.apolo.integracion;

import java.util.List;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.util.unit.DataSize;

import co.edu.unal.apolo.configuracion.AdjuntosPropiedades;
import co.edu.unal.apolo.dominio.Adjunto;
import co.edu.unal.apolo.dominio.Cliente;
import co.edu.unal.apolo.dominio.Mensaje;
import co.edu.unal.apolo.dominio.Pqrs;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

/**
 * Pruebas de {@link GmailCanal} con mocks de {@link JavaMailSender} y {@link AlmacenArchivos}.
 * Ninguna abre una conexión real: el MimeMessage se construye sobre una {@link Session} vacía y el envío
 * se captura con un {@link ArgumentCaptor} para inspeccionar asunto, destinatario, cuerpo y adjuntos.
 */
class GmailCanalTest {

    private static final byte[] CONTENIDO_PDF = {'%', 'P', 'D', 'F', '-', '1'};
    private static final String REMITENTE = "soporte@pieldeazucar.co";

    private JavaMailSender javaMailSender;
    private AlmacenArchivos almacenArchivos;
    private GmailCanal gmailCanal;

    @BeforeEach
    void prepararCanal() {
        javaMailSender = mock(JavaMailSender.class);
        almacenArchivos = mock(AlmacenArchivos.class);
        when(javaMailSender.createMimeMessage())
                .thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        AdjuntosPropiedades propiedades = new AdjuntosPropiedades(
                java.util.Map.of("gmail", DataSize.ofMegabytes(10)));
        gmailCanal = new GmailCanal(javaMailSender, almacenArchivos, propiedades, REMITENTE);
    }

    @Test
    void enviaAsuntoCuerpoYDestinatarioDelClienteDeLaPqrs() throws Exception {
        Mensaje mensaje = mensajeDePrueba("Respuesta a tu solicitud", "Hola, tu caso quedó resuelto.");

        gmailCanal.enviar(mensaje, List.of());

        MimeMessage enviado = capturarEnvio();
        assertThat(enviado.getSubject()).isEqualTo("Respuesta a tu solicitud");
        assertThat(enviado.getAllRecipients()[0].toString()).isEqualTo("ana@correo.com");
        assertThat(enviado.getFrom()[0].toString()).isEqualTo(REMITENTE);
        assertThat(enviado.getContent().toString()).contains("Hola, tu caso quedó resuelto.");
    }

    @Test
    void anexaSoloLosAdjuntosJpgPngYPdfValidos() throws Exception {
        when(almacenArchivos.leer("adjuntos/guia.pdf")).thenReturn(CONTENIDO_PDF);
        when(almacenArchivos.leer("adjuntos/foto.png")).thenReturn(new byte[] {1, 2, 3});
        Mensaje mensaje = mensajeDePrueba("Asunto", "Cuerpo");
        Adjunto pdf = adjunto("guia.pdf", "adjuntos/guia.pdf", "application/pdf");
        Adjunto png = adjunto("foto.png", "adjuntos/foto.png", "image/png");

        gmailCanal.enviar(mensaje, List.of(pdf, png));

        MimeMessage enviado = capturarEnvio();
        assertThat(enviado.getContent()).isInstanceOf(jakarta.mail.Multipart.class);
        jakarta.mail.Multipart multipart = (jakarta.mail.Multipart) enviado.getContent();
        // El cuerpo ocupa una parte y cada adjunto una más.
        assertThat(multipart.getCount()).isEqualTo(3);
    }

    @Test
    void ignoraLosAdjuntosDeTipoNoPermitido() throws Exception {
        Mensaje mensaje = mensajeDePrueba("Asunto", "Cuerpo");
        Adjunto exe = adjunto("virus.exe", "adjuntos/virus.exe", "application/octet-stream");

        gmailCanal.enviar(mensaje, List.of(exe));

        verify(almacenArchivos, never()).leer(anyString());
        MimeMessage enviado = capturarEnvio();
        // Sin adjuntos válidos el mensaje no es multipart.
        assertThat(enviado.getContent()).isInstanceOf(String.class);
    }

    @Test
    void ignoraLosAdjuntosQueExcedenElTamanoMaximoDelCanal() throws Exception {
        AdjuntosPropiedades propiedadesPequenas = new AdjuntosPropiedades(
                java.util.Map.of("gmail", DataSize.ofBytes(4)));
        gmailCanal = new GmailCanal(javaMailSender, almacenArchivos, propiedadesPequenas, REMITENTE);
        when(almacenArchivos.leer("adjuntos/grande.pdf")).thenReturn(CONTENIDO_PDF);
        Mensaje mensaje = mensajeDePrueba("Asunto", "Cuerpo");
        Adjunto grande = adjunto("grande.pdf", "adjuntos/grande.pdf", "application/pdf");

        gmailCanal.enviar(mensaje, List.of(grande));

        MimeMessage enviado = capturarEnvio();
        assertThat(enviado.getContent()).isInstanceOf(String.class);
    }

    @Test
    void rechazaElEnvioSiElClienteDeLaPqrsNoTieneCorreo() {
        Mensaje mensaje = mensajeDePrueba("Asunto", "Cuerpo");
        mensaje.getPqrs().getCliente().setCorreo(null);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> gmailCanal.enviar(mensaje, List.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no tiene correo");
        verify(javaMailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void fijaInReplyToYReferencesCuandoLaPqrsTieneReferenciaDeHilo() throws Exception {
        Mensaje mensaje = mensajeDePrueba("Respuesta a tu solicitud", "Hola, tu caso quedó resuelto.");
        mensaje.getPqrs().setReferenciaHilo("<msg-real@gmail.com>");

        gmailCanal.enviar(mensaje, List.of());

        MimeMessage enviado = capturarEnvio();
        assertThat(enviado.getHeader("In-Reply-To")[0]).isEqualTo("<msg-real@gmail.com>");
        assertThat(enviado.getHeader("References")[0]).isEqualTo("<msg-real@gmail.com>");
    }

    @Test
    void noFijaCabecerasDeHiloCuandoLaPqrsNoTieneReferencia() throws Exception {
        Mensaje mensaje = mensajeDePrueba("Respuesta a tu solicitud", "Hola, tu caso quedó resuelto.");
        // referenciaHilo queda null (camino del simulador): no hay hilo real que continuar.

        gmailCanal.enviar(mensaje, List.of());

        MimeMessage enviado = capturarEnvio();
        assertThat(enviado.getHeader("In-Reply-To")).isNull();
        assertThat(enviado.getHeader("References")).isNull();
    }

    @Test
    void nuncaAbreUnaConexionReal() {
        Mensaje mensaje = mensajeDePrueba("Asunto", "Cuerpo");

        gmailCanal.enviar(mensaje, List.of());

        // Solo interactúa con el mock: crea el MimeMessage y lo envía, sin tocar la red.
        verify(javaMailSender).createMimeMessage();
        verify(javaMailSender).send(any(MimeMessage.class));
    }

    private MimeMessage capturarEnvio() {
        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(javaMailSender).send(captor.capture());
        return captor.getValue();
    }

    private Mensaje mensajeDePrueba(String asunto, String cuerpo) {
        Cliente cliente = new Cliente();
        cliente.setCorreo("ana@correo.com");
        Pqrs pqrs = new Pqrs();
        pqrs.setId(42L);
        pqrs.setCliente(cliente);
        Mensaje mensaje = new Mensaje();
        mensaje.setPqrs(pqrs);
        mensaje.setAsunto(asunto);
        mensaje.setCuerpo(cuerpo);
        return mensaje;
    }

    private Adjunto adjunto(String nombre, String ruta, String tipoMime) {
        Adjunto adjunto = new Adjunto();
        adjunto.setNombreArchivo(nombre);
        adjunto.setRuta(ruta);
        adjunto.setTipoMime(tipoMime);
        return adjunto;
    }
}
