package co.edu.unal.apolo.integracion;

import java.util.List;

/**
 * Datos crudos de un correo entrante ya extraidos del protocolo IMAP (CU-01-HU-03).
 * Es inmutable y no depende de Jakarta Mail, de modo que la capa de servicios puede orquestar la recepcion
 * (dedup, recorte, filtro de remitentes automaticos y creacion de la PQRS) sin importar tipos de
 * {@code jakarta.mail}. Las cabeceras {@code autoSubmitted} y {@code precedence} viajan como texto crudo para
 * que el servicio aplique la regla de remitente automatico sin conocer el protocolo. Los {@code adjuntos}
 * (CU-01-HU-05) son los archivos que llegaron con el correo, ya filtrados por el lector a JPG, PNG y PDF dentro
 * del maximo del canal; la lista es inmutable y nunca null (vacia si el correo no trae adjuntos).
 *
 * @param messageId      identificador unico del mensaje (header Message-ID); sirve para evitar duplicados
 * @param nombre         nombre de la persona remitente (o su direccion si el nombre no viene)
 * @param correo         direccion de correo de la persona remitente
 * @param asunto         asunto del correo (ya saneado: nunca null ni en blanco)
 * @param cuerpo         cuerpo en texto plano del correo (ya saneado: nunca null ni en blanco)
 * @param autoSubmitted  valor crudo de la cabecera Auto-Submitted, o {@code null} si no viene
 * @param precedence     valor crudo de la cabecera Precedence, o {@code null} si no viene
 * @param adjuntos       archivos adjuntos del correo ya filtrados (lista inmutable, nunca null)
 */
public record CorreoEntrante(String messageId, String nombre, String correo, String asunto, String cuerpo,
        String autoSubmitted, String precedence, List<AdjuntoEntrante> adjuntos) {

    /** Normaliza los adjuntos a una lista inmutable (nunca null) para que el correo sea seguro de compartir. */
    public CorreoEntrante {
        adjuntos = adjuntos == null ? List.of() : List.copyOf(adjuntos);
    }

    /** Correo sin adjuntos; se conserva para no romper a quien ya construía el correo sin esa lista. */
    public CorreoEntrante(String messageId, String nombre, String correo, String asunto, String cuerpo,
            String autoSubmitted, String precedence) {
        this(messageId, nombre, correo, asunto, cuerpo, autoSubmitted, precedence, List.of());
    }
}
