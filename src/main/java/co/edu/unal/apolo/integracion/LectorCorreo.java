package co.edu.unal.apolo.integracion;

import java.util.List;

/**
 * Puerto de entrada de correos (CU-01-HU-03): lee los correos no vistos de la bandeja y los devuelve como
 * {@link CorreoEntrante} inmutables. La implementacion real habla IMAP ({@link LectorCorreoGmail}); al estar
 * detras de este puerto, la capa de servicios no importa tipos de Jakarta Mail.
 */
public interface LectorCorreo {

    /**
     * Lee los correos no vistos de la bandeja, los marca como vistos y los devuelve.
     *
     * @return la lista de correos no vistos; vacia si no hay ninguno
     */
    List<CorreoEntrante> leerNoVistos();
}
