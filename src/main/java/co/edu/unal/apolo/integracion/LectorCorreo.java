package co.edu.unal.apolo.integracion;

import java.util.List;

/**
 * Puerto de entrada de correos (CU-01-HU-03): lee los correos no vistos de la bandeja y los devuelve como
 * {@link CorreoEntrante} inmutables. La implementacion real habla IMAP ({@link LectorCorreoGmail}); al estar
 * detras de este puerto, la capa de servicios no importa tipos de Jakarta Mail.
 */
public interface LectorCorreo {

    /**
     * Lee los correos no vistos de la bandeja y los devuelve. NO los marca como vistos: la lectura solo se
     * confirma con {@link #confirmarProcesado(CorreoEntrante)} despues de que el servicio los procesa con exito,
     * de modo que un fallo intermedio deja el correo sin leer para reintentarlo.
     *
     * @return la lista de correos no vistos; vacia si no hay ninguno
     */
    List<CorreoEntrante> leerNoVistos();

    /**
     * Marca el correo como leido (SEEN) por su Message-ID, DESPUES de que el servicio lo proceso con exito.
     * Si el proceso falla antes de llamar a este metodo, el correo queda sin leer y se reintenta en la
     * siguiente pasada. Si el correo ya no se encuentra en la bandeja, no hace nada mas que dejarlo en el log.
     *
     * @param correo el correo ya procesado cuya lectura se confirma
     */
    void confirmarProcesado(CorreoEntrante correo);
}
