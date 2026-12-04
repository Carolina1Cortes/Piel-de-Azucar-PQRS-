package co.edu.unal.apolo.integracion;

/**
 * Datos crudos de un correo entrante ya extraidos del protocolo IMAP (CU-01-HU-03).
 * Es inmutable y no depende de Jakarta Mail, de modo que la capa de servicios puede orquestar la recepcion
 * (dedup, recorte, filtro de remitentes automaticos y creacion de la PQRS) sin importar tipos de
 * {@code jakarta.mail}. Las cabeceras {@code autoSubmitted} y {@code precedence} viajan como texto crudo para
 * que el servicio aplique la regla de remitente automatico sin conocer el protocolo.
 *
 * @param messageId      identificador unico del mensaje (header Message-ID); sirve para evitar duplicados
 * @param nombre         nombre de la persona remitente (o su direccion si el nombre no viene)
 * @param correo         direccion de correo de la persona remitente
 * @param asunto         asunto del correo (ya saneado: nunca null ni en blanco)
 * @param cuerpo         cuerpo en texto plano del correo (ya saneado: nunca null ni en blanco)
 * @param autoSubmitted  valor crudo de la cabecera Auto-Submitted, o {@code null} si no viene
 * @param precedence     valor crudo de la cabecera Precedence, o {@code null} si no viene
 */
public record CorreoEntrante(String messageId, String nombre, String correo, String asunto, String cuerpo,
        String autoSubmitted, String precedence) {
}
