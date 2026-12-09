package co.edu.unal.apolo.integracion;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Conditional;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import co.edu.unal.apolo.configuracion.AdjuntosPropiedades;
import co.edu.unal.apolo.dominio.Adjunto;
import co.edu.unal.apolo.dominio.Canal;
import co.edu.unal.apolo.dominio.Mensaje;
import co.edu.unal.apolo.dominio.TipoAdjunto;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

/**
 * Canal real que responde a la persona cliente por SMTP de Gmail (CU-02-HU-03).
 * Es el único bean de {@link CanalMensajeria} activo en el modo Gmail, es decir cuando el usuario y la clave de
 * aplicación están configurados (lo decide {@link GmailConfigurado}); si falta cualquiera de las dos
 * credenciales se activa {@link CanalSimulado} en su lugar, de modo que nunca hay dos beans del puerto a la vez.
 * Solo anexa adjuntos JPG, PNG o PDF cuya suma no supere el máximo del canal; el resto se ignora y se registra.
 * Los logs nunca imprimen la clave de aplicación ni el cuerpo completo del correo.
 */
@Component
@Conditional(GmailConfigurado.class)
public class GmailCanal implements CanalMensajeria {

    private static final Logger LOG = LoggerFactory.getLogger(GmailCanal.class);

    private final JavaMailSender javaMailSender;
    private final AlmacenArchivos almacenArchivos;
    private final AdjuntosPropiedades adjuntosPropiedades;
    private final String remitente;

    public GmailCanal(JavaMailSender javaMailSender, AlmacenArchivos almacenArchivos,
            AdjuntosPropiedades adjuntosPropiedades, @Value("${apolo.gmail.usuario:}") String remitente) {
        this.javaMailSender = javaMailSender;
        this.almacenArchivos = almacenArchivos;
        this.adjuntosPropiedades = adjuntosPropiedades;
        this.remitente = remitente;
    }

    @Override
    public void enviar(Mensaje mensaje, List<Adjunto> adjuntos) {
        String destinatario = mensaje.getPqrs().getCliente().getCorreo();
        if (!StringUtils.hasText(destinatario)) {
            throw new IllegalStateException("La PQRS " + mensaje.getPqrs().getId()
                    + " no tiene correo de la persona cliente; no se puede responder por Gmail");
        }
        List<AdjuntoListo> anexos = seleccionarAdjuntos(adjuntos);

        MimeMessage mime = javaMailSender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(mime, !anexos.isEmpty(), "UTF-8");
            helper.setFrom(remitente);
            helper.setTo(destinatario);
            helper.setSubject(mensaje.getAsunto());
            helper.setText(mensaje.getCuerpo());
            for (AdjuntoListo anexo : anexos) {
                helper.addAttachment(anexo.nombreArchivo(),
                        new ByteArrayResource(anexo.contenido()), anexo.tipoMime());
            }
            // CU-02-HU-03: si la PQRS guarda el Message-ID del correo entrante (solo el flujo IMAP lo tiene),
            // se fija como In-Reply-To y References tal cual (con sus angulos) para que la respuesta caiga en el
            // mismo hilo de la persona cliente. Si no hay referencia (simulador), se envia sin esas cabeceras.
            String referenciaHilo = mensaje.getPqrs().getReferenciaHilo();
            if (StringUtils.hasText(referenciaHilo)) {
                mime.setHeader("In-Reply-To", referenciaHilo);
                mime.setHeader("References", referenciaHilo);
            }
        } catch (MessagingException e) {
            throw new IllegalStateException("No se pudo preparar el correo de respuesta de la PQRS "
                    + mensaje.getPqrs().getId() + " por SMTP de Gmail", e);
        }

        javaMailSender.send(mime);
        LOG.info("[GMAIL] Mensaje '{}' enviado a la persona cliente de la PQRS {} con {} adjunto(s) anexado(s)",
                mensaje.getAsunto(), mensaje.getPqrs().getId(), anexos.size());
    }

    /**
     * Deja solo los adjuntos JPG, PNG o PDF cuyo contenido, sumado, no supere el máximo del canal.
     * Los de tipo no permitido o que harían exceder el límite se ignoran y se registran con su motivo.
     * El filtro de tipo usa {@code adjunto.getTipoMime()} (MIME declarado) y no vuelve a leer la firma de bytes:
     * el MIME almacenado es confiable porque {@code AdjuntoService.guardar} lo fija a partir de
     * {@code TipoAdjunto.detectar(nombre, contenido)} (detección por firma al guardar), así que aquí basta
     * comparar contra los MIME de {@link TipoAdjunto} sin re-detectar el contenido.
     */
    private List<AdjuntoListo> seleccionarAdjuntos(List<Adjunto> adjuntos) {
        long maximoBytes = adjuntosPropiedades.tamanoMaximoPara(Canal.GMAIL).toBytes();
        List<AdjuntoListo> anexos = new ArrayList<>();
        long acumulado = 0;
        for (Adjunto adjunto : adjuntos) {
            if (!esTipoPermitido(adjunto.getTipoMime())) {
                LOG.warn("[GMAIL] Adjunto '{}' ignorado: tipo no permitido ({})",
                        adjunto.getNombreArchivo(), adjunto.getTipoMime());
                continue;
            }
            byte[] contenido = almacenArchivos.leer(adjunto.getRuta());
            if (acumulado + contenido.length > maximoBytes) {
                LOG.warn("[GMAIL] Adjunto '{}' ignorado: supera el tamaño máximo del canal ({} bytes)",
                        adjunto.getNombreArchivo(), maximoBytes);
                continue;
            }
            acumulado += contenido.length;
            anexos.add(new AdjuntoListo(adjunto.getNombreArchivo(), adjunto.getTipoMime(), contenido));
        }
        return anexos;
    }

    private static boolean esTipoPermitido(String tipoMime) {
        return Arrays.stream(TipoAdjunto.values())
                .anyMatch(tipo -> tipo.getTipoMime().equals(tipoMime));
    }

    /** Adjunto ya leído y validado, listo para anexarse al correo. */
    private record AdjuntoListo(String nombreArchivo, String tipoMime, byte[] contenido) {
    }
}
