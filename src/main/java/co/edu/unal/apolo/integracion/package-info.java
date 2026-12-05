/**
 * Capa de integración: puertos hacia el exterior y sus adaptadores. El canal de mensajería es intercambiable
 * entre dos modos (M14): salida por {@link co.edu.unal.apolo.integracion.CanalMensajeria}
 * ({@link co.edu.unal.apolo.integracion.CanalSimulado} / {@link co.edu.unal.apolo.integracion.GmailCanal}) y
 * entrada por {@link co.edu.unal.apolo.integracion.LectorCorreo}
 * ({@link co.edu.unal.apolo.integracion.LectorCorreoSimulado} sobre el
 * {@link co.edu.unal.apolo.integracion.BuzonSimulado} / {@link co.edu.unal.apolo.integracion.LectorCorreoGmail}).
 * {@link co.edu.unal.apolo.integracion.GmailConfigurado} elige exactamente un bean de cada puerto según haya o
 * no credenciales de Gmail. También vive aquí el almacén de archivos
 * ({@link co.edu.unal.apolo.integracion.AlmacenArchivos}).
 */
package co.edu.unal.apolo.integracion;
