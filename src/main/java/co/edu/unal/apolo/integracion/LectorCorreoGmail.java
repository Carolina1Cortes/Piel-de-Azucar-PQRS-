package co.edu.unal.apolo.integracion;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import jakarta.mail.Address;
import jakarta.mail.Flags;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.Store;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.search.FlagTerm;

/**
 * Adaptador que lee correos no vistos de Gmail por IMAP (CU-01-HU-03) y los entrega como
 * {@link CorreoEntrante}. Es el unico tipo de la capa de integracion que importa Jakarta Mail; no tiene reglas
 * de negocio (ni dedup ni recorte): eso lo decide el servicio de la capa de servicios.
 * Solo existe como bean cuando {@code apolo.gmail.lector.activo=true}; apagado por defecto, de modo que la
 * aplicacion arranca sin conectarse a Gmail. Los logs nunca imprimen la clave ni el cuerpo completo del correo.
 */
@Component
@ConditionalOnProperty(prefix = "apolo.gmail.lector", name = "activo", havingValue = "true")
public class LectorCorreoGmail implements LectorCorreo {

    private static final Logger LOG = LoggerFactory.getLogger(LectorCorreoGmail.class);

    private final String usuario;
    private final String clave;
    private final String host;
    private final int puerto;
    private final String carpeta;

    public LectorCorreoGmail(@Value("${apolo.gmail.usuario:}") String usuario,
            @Value("${apolo.gmail.clave-aplicacion:}") String clave,
            @Value("${apolo.gmail.lector.host:imap.gmail.com}") String host,
            @Value("${apolo.gmail.lector.puerto:993}") int puerto,
            @Value("${apolo.gmail.lector.carpeta:INBOX}") String carpeta) {
        this.usuario = usuario;
        this.clave = clave;
        this.host = host;
        this.puerto = puerto;
        this.carpeta = carpeta;
    }

    @Override
    public List<CorreoEntrante> leerNoVistos() {
        if (!StringUtils.hasText(usuario)) {
            LOG.warn("[IMAP] Lector activo pero sin usuario de Gmail configurado; no se leen correos");
            return List.of();
        }
        List<CorreoEntrante> correos = new ArrayList<>();
        Store store = null;
        Folder bandeja = null;
        try {
            store = abrirStore();
            bandeja = store.getFolder(carpeta);
            bandeja.open(Folder.READ_WRITE);
            Message[] mensajes = bandeja.search(new FlagTerm(new Flags(Flags.Flag.SEEN), false));
            LOG.info("[IMAP] {} correo(s) no visto(s) en la carpeta {}", mensajes.length, carpeta);
            for (Message mensaje : mensajes) {
                CorreoEntrante correo = extraerCorreo(mensaje);
                if (correo != null) {
                    correos.add(correo);
                    mensaje.setFlag(Flags.Flag.SEEN, true);
                }
            }
        } catch (MessagingException e) {
            LOG.error("[IMAP] No se pudieron leer los correos de la carpeta {}: {}", carpeta, e.getMessage());
        } finally {
            cerrar(bandeja, store);
        }
        return correos;
    }

    /** Abre y conecta el Store IMAP seguro (imaps). Protegido para poder inyectar un Store mock en las pruebas. */
    protected Store abrirStore() throws MessagingException {
        Properties propiedades = new Properties();
        propiedades.put("mail.store.protocol", "imaps");
        Session sesion = Session.getInstance(propiedades);
        Store nuevo = sesion.getStore("imaps");
        nuevo.connect(host, puerto, usuario, clave);
        return nuevo;
    }

    /**
     * Extrae los datos crudos de un {@link Message}. Protegido para probarlo con un {@code MimeMessage} real o
     * un mock. Devuelve {@code null} si el correo no trae Message-ID, remitente o asunto utilizables.
     */
    protected CorreoEntrante extraerCorreo(Message mensaje) throws MessagingException {
        String messageId = primerValor(mensaje.getHeader("Message-ID"));
        if (!StringUtils.hasText(messageId)) {
            LOG.warn("[IMAP] Correo sin Message-ID; se ignora");
            return null;
        }
        Address[] remitentes = mensaje.getFrom();
        if (remitentes == null || remitentes.length == 0) {
            LOG.warn("[IMAP] Correo {} sin remitente; se ignora", messageId);
            return null;
        }
        String correo;
        String nombre;
        if (remitentes[0] instanceof InternetAddress direccion) {
            correo = direccion.getAddress();
            nombre = StringUtils.hasText(direccion.getPersonal()) ? direccion.getPersonal() : correo;
        } else {
            correo = remitentes[0].toString();
            nombre = correo;
        }
        String asunto = mensaje.getSubject();
        String cuerpo = extraerCuerpo(mensaje);
        LOG.info("[IMAP] Correo {} de {} leido (asunto '{}')", messageId, correo, asunto);
        return new CorreoEntrante(messageId, nombre, correo, asunto, cuerpo);
    }

    /** Devuelve el texto plano del correo; si es multipart, toma la primera parte text/plain. */
    private String extraerCuerpo(Part parte) throws MessagingException {
        try {
            Object contenido = parte.getContent();
            if (contenido instanceof String texto) {
                return texto;
            }
            if (contenido instanceof Multipart multipart) {
                for (int i = 0; i < multipart.getCount(); i++) {
                    Part subParte = multipart.getBodyPart(i);
                    if (subParte.isMimeType("text/plain")) {
                        Object subContenido = subParte.getContent();
                        if (subContenido instanceof String texto) {
                            return texto;
                        }
                    }
                }
            }
        } catch (java.io.IOException e) {
            LOG.warn("[IMAP] No se pudo leer el cuerpo del correo: {}", e.getMessage());
        }
        return "";
    }

    private static String primerValor(String[] valores) {
        return valores != null && valores.length > 0 ? valores[0] : null;
    }

    private void cerrar(Folder bandeja, Store store) {
        if (bandeja != null && bandeja.isOpen()) {
            try {
                bandeja.close(false);
            } catch (MessagingException e) {
                LOG.warn("[IMAP] No se pudo cerrar la carpeta {}: {}", carpeta, e.getMessage());
            }
        }
        if (store != null && store.isConnected()) {
            try {
                store.close();
            } catch (MessagingException e) {
                LOG.warn("[IMAP] No se pudo cerrar la conexion IMAP: {}", e.getMessage());
            }
        }
    }
}
