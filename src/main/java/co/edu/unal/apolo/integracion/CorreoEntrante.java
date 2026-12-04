package co.edu.unal.apolo.integracion;

/**
 * Datos crudos de un correo entrante ya extraidos del protocolo IMAP (CU-01-HU-03).
 * Es inmutable y no depende de Jakarta Mail, de modo que la capa de servicios puede orquestar la recepcion
 * (dedup, recorte y creacion de la PQRS) sin importar tipos de {@code jakarta.mail}.
 *
 * @param messageId identificador unico del mensaje (header Message-ID); sirve para evitar duplicados
 * @param nombre    nombre de la persona remitente (o su direccion si el nombre no viene)
 * @param correo    direccion de correo de la persona remitente
 * @param asunto    asunto del correo
 * @param cuerpo    cuerpo en texto plano del correo
 */
public record CorreoEntrante(String messageId, String nombre, String correo, String asunto, String cuerpo) {
}
