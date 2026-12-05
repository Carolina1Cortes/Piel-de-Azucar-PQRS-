package co.edu.unal.apolo.integracion;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;
import org.springframework.util.StringUtils;

import co.edu.unal.apolo.configuracion.AdjuntosPropiedades;
import co.edu.unal.apolo.dominio.Canal;
import co.edu.unal.apolo.dominio.TipoAdjunto;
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
import jakarta.mail.search.MessageIDTerm;

/**
 * Adaptador que lee correos no vistos de Gmail por IMAP (CU-01-HU-03) y los entrega como
 * {@link CorreoEntrante}. Es el unico tipo de la capa de integracion que importa Jakarta Mail; no tiene reglas
 * de negocio (ni dedup, ni recorte, ni filtro de remitentes automaticos): eso lo decide la capa de servicios.
 * Es el único bean de {@link LectorCorreo} activo en el modo Gmail, es decir cuando el usuario y la clave de
 * aplicación están configurados ({@link GmailConfigurado}); sin esas credenciales se activa
 * {@link LectorCorreoSimulado} en su lugar (M14), de modo que nunca hay dos beans del puerto a la vez. El lector
 * real ya no necesita una propiedad aparte para encenderse: se activa con las mismas credenciales que el envío.
 * <p>
 * La lectura es en dos fases: {@link #leerNoVistos()} solo lee (no marca SEEN) y
 * {@link #confirmarProcesado(CorreoEntrante)} marca SEEN por Message-ID despues de que el servicio proceso el
 * correo con exito, para no perder correos si el proceso falla. Los logs nunca imprimen la clave ni el cuerpo
 * completo del correo.
 */
@Component
@Conditional(GmailConfigurado.class)
public class LectorCorreoGmail implements LectorCorreo {

    private static final Logger LOG = LoggerFactory.getLogger(LectorCorreoGmail.class);
    private static final String ASUNTO_VACIO = "(Sin asunto)";
    private static final String CUERPO_VACIO = "(Mensaje sin texto)";

    private final String usuario;
    private final String clave;
    private final String host;
    private final int puerto;
    private final String carpeta;
    private final AdjuntosPropiedades adjuntosPropiedades;

    public LectorCorreoGmail(@Value("${apolo.gmail.usuario:}") String usuario,
            @Value("${apolo.gmail.clave-aplicacion:}") String clave,
            @Value("${apolo.gmail.lector.host:imap.gmail.com}") String host,
            @Value("${apolo.gmail.lector.puerto:993}") int puerto,
            @Value("${apolo.gmail.lector.carpeta:INBOX}") String carpeta,
            AdjuntosPropiedades adjuntosPropiedades) {
        this.usuario = usuario;
        this.clave = clave;
        this.host = host;
        this.puerto = puerto;
        this.carpeta = carpeta;
        this.adjuntosPropiedades = adjuntosPropiedades;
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
            bandeja.open(Folder.READ_ONLY);
            Message[] mensajes = bandeja.search(new FlagTerm(new Flags(Flags.Flag.SEEN), false));
            LOG.info("[IMAP] {} correo(s) no visto(s) en la carpeta {}", mensajes.length, carpeta);
            for (Message mensaje : mensajes) {
                CorreoEntrante correo = extraerCorreo(mensaje);
                if (correo != null) {
                    correos.add(correo);
                }
            }
        } catch (MessagingException e) {
            LOG.error("[IMAP] No se pudieron leer los correos de la carpeta {}: {}", carpeta, e.getMessage());
        } finally {
            cerrar(bandeja, store);
        }
        return correos;
    }

    @Override
    public void confirmarProcesado(CorreoEntrante correo) {
        if (correo == null || !StringUtils.hasText(correo.messageId())) {
            LOG.warn("[IMAP] No se puede confirmar la lectura de un correo sin Message-ID");
            return;
        }
        marcarLeido(correo.messageId());
    }

    /**
     * Reabre la bandeja en modo lectura/escritura, busca el correo por su Message-ID
     * ({@link MessageIDTerm}) y lo marca como visto (SEEN). Protegido para probarlo con mocks. Si el correo no
     * aparece, deja un aviso en el log. Cierra siempre carpeta y conexion.
     */
    protected void marcarLeido(String messageId) {
        if (!StringUtils.hasText(usuario)) {
            LOG.warn("[IMAP] Lector activo pero sin usuario de Gmail configurado; no se confirma lectura");
            return;
        }
        Store store = null;
        Folder bandeja = null;
        try {
            store = abrirStore();
            bandeja = store.getFolder(carpeta);
            bandeja.open(Folder.READ_WRITE);
            Message[] encontrados = bandeja.search(new MessageIDTerm(messageId));
            if (encontrados.length == 0) {
                LOG.warn("[IMAP] No se encontro el correo {} para marcarlo como leido", messageId);
                return;
            }
            for (Message mensaje : encontrados) {
                mensaje.setFlag(Flags.Flag.SEEN, true);
            }
            LOG.info("[IMAP] Correo {} marcado como leido", messageId);
        } catch (MessagingException e) {
            LOG.error("[IMAP] No se pudo marcar el correo {} como leido: {}", messageId, e.getMessage());
        } finally {
            cerrar(bandeja, store);
        }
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
     * un mock. Devuelve {@code null} si el correo no trae Message-ID o remitente utilizables. Sanea el asunto y
     * el cuerpo vacios a sus textos por defecto y copia las cabeceras Auto-Submitted y Precedence tal cual.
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
        String asunto = sanear(mensaje.getSubject(), ASUNTO_VACIO);
        String cuerpo = sanear(extraerCuerpo(mensaje), CUERPO_VACIO);
        String autoSubmitted = primerValor(mensaje.getHeader("Auto-Submitted"));
        String precedence = primerValor(mensaje.getHeader("Precedence"));
        List<AdjuntoEntrante> adjuntos = new ArrayList<>();
        recolectarAdjuntos(mensaje, adjuntos, messageId);
        LOG.info("[IMAP] Correo {} de {} leido (asunto '{}', {} adjunto(s) valido(s))",
                messageId, correo, asunto, adjuntos.size());
        return new CorreoEntrante(messageId, nombre, correo, asunto, cuerpo, autoSubmitted, precedence, adjuntos);
    }

    /**
     * Recorre recursivamente el arbol de partes del correo y recoge en {@code destino} los adjuntos validos
     * (CU-01-HU-05): una parte se trata como adjunto si viene marcada como {@code ATTACHMENT} o trae nombre de
     * archivo. De esas, solo se conservan las que son JPG, PNG o PDF (por nombre y firma) y cuyo tamano no supere
     * el maximo del canal Gmail; las demas se ignoran y se registran en el log, sin tumbar la lectura del correo.
     */
    private void recolectarAdjuntos(Part parte, List<AdjuntoEntrante> destino, String messageId)
            throws MessagingException {
        try {
            if (esAdjunto(parte)) {
                agregarSiEsValido(parte, destino, messageId);
                return;
            }
            Object contenido = parte.getContent();
            if (contenido instanceof Multipart multipart) {
                for (int i = 0; i < multipart.getCount(); i++) {
                    recolectarAdjuntos(multipart.getBodyPart(i), destino, messageId);
                }
            }
        } catch (java.io.IOException e) {
            LOG.warn("[IMAP] No se pudieron leer los adjuntos del correo {}: {}", messageId, e.getMessage());
        }
    }

    /** Una parte es un adjunto si su disposicion es ATTACHMENT o si trae un nombre de archivo. */
    private static boolean esAdjunto(Part parte) throws MessagingException {
        String disposicion = parte.getDisposition();
        if (Part.ATTACHMENT.equalsIgnoreCase(disposicion)) {
            return true;
        }
        return StringUtils.hasText(parte.getFileName());
    }

    /**
     * Agrega el adjunto a {@code destino} solo si pasa el filtro de tipo (JPG, PNG o PDF por nombre y firma) y de
     * tamano (no supera el maximo del canal Gmail). El resto se ignora y se registra en el log.
     */
    private void agregarSiEsValido(Part parte, List<AdjuntoEntrante> destino, String messageId)
            throws MessagingException, java.io.IOException {
        String nombre = parte.getFileName();
        if (!StringUtils.hasText(nombre)) {
            LOG.info("[IMAP] Correo {}: se ignora un adjunto sin nombre de archivo", messageId);
            return;
        }
        byte[] contenido;
        try (InputStream entrada = parte.getInputStream()) {
            contenido = StreamUtils.copyToByteArray(entrada);
        }
        if (TipoAdjunto.detectar(nombre, contenido).isEmpty()) {
            LOG.info("[IMAP] Correo {}: se ignora el adjunto {} porque no es JPG, PNG ni PDF", messageId, nombre);
            return;
        }
        long maximo = adjuntosPropiedades.tamanoMaximoPara(Canal.GMAIL).toBytes();
        if (contenido.length > maximo) {
            LOG.info("[IMAP] Correo {}: se ignora el adjunto {} porque supera el maximo del canal", messageId, nombre);
            return;
        }
        destino.add(new AdjuntoEntrante(nombre, contenido));
    }

    /**
     * Devuelve el texto del correo recorriendo el multipart de forma recursiva (multipart dentro de multipart).
     * Prefiere la primera parte {@code text/plain} en cualquier nivel; si no hay ninguna, toma la primera
     * {@code text/html} y le quita las etiquetas con una limpieza simple.
     */
    private String extraerCuerpo(Part parte) throws MessagingException {
        String[] primerHtml = new String[1];
        String textoPlano = buscarPrimerTextoPlano(parte, primerHtml);
        if (textoPlano != null) {
            return textoPlano;
        }
        return primerHtml[0] != null ? primerHtml[0] : "";
    }

    /**
     * Busca recursivamente la primera parte {@code text/plain} del arbol de partes (multipart dentro de
     * multipart) y la devuelve. Mientras recorre, recuerda en {@code primerHtml[0]} la primera parte
     * {@code text/html} ya limpia de etiquetas, para usarla de respaldo si no hay ningun texto plano.
     * Devuelve {@code null} si no encuentra texto plano en ningun nivel.
     */
    private String buscarPrimerTextoPlano(Part parte, String[] primerHtml) throws MessagingException {
        try {
            Object contenido = parte.getContent();
            if (contenido instanceof String texto) {
                if (parte.isMimeType("text/plain")) {
                    return texto;
                }
                if (parte.isMimeType("text/html") && primerHtml[0] == null) {
                    primerHtml[0] = quitarEtiquetasHtml(texto);
                }
                return null;
            }
            if (contenido instanceof Multipart multipart) {
                for (int i = 0; i < multipart.getCount(); i++) {
                    String textoPlano = buscarPrimerTextoPlano(multipart.getBodyPart(i), primerHtml);
                    if (textoPlano != null) {
                        return textoPlano;
                    }
                }
            }
        } catch (java.io.IOException e) {
            LOG.warn("[IMAP] No se pudo leer el cuerpo del correo: {}", e.getMessage());
        }
        return null;
    }

    /**
     * Limpieza simple de HTML en Java: elimina las etiquetas {@code <...>} y desescapa las entidades basicas.
     * No es un parser de HTML completo; es solo un respaldo cuando el correo no trae texto plano, asi que puede
     * dejar texto de scripts o estilos y no interpreta entidades menos comunes.
     */
    private static String quitarEtiquetasHtml(String html) {
        String sinEtiquetas = html.replaceAll("(?s)<[^>]*>", " ");
        sinEtiquetas = sinEtiquetas.replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'");
        return sinEtiquetas.replaceAll("\\s+", " ").strip();
    }

    private static String sanear(String valor, String porDefecto) {
        return StringUtils.hasText(valor) ? valor : porDefecto;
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
