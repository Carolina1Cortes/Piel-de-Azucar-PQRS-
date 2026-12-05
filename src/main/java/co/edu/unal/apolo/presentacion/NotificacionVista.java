package co.edu.unal.apolo.presentacion;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import co.edu.unal.apolo.dominio.Notificacion;

/**
 * Una notificación lista para pintar en el panel de la campana o en el historial (M20, CU-00-HU-04): su texto,
 * el tipo (nombre para elegir el ícono y etiqueta legible), el caso al que lleva, la hora relativa ("hace 5 min")
 * y si está sin leer. No expone la entidad para que la vista no toque relaciones perezosas.
 *
 * @param id           id de la notificación (para marcarla leída)
 * @param tipo         nombre del tipo ({@code AUTOMATIZACION_PENDIENTE}, …) para elegir el ícono
 * @param tipoEtiqueta etiqueta legible del tipo
 * @param texto        texto corto de la notificación
 * @param pqrsId       id del caso al que lleva (nulo si la notificación no tiene caso)
 * @param horaRelativa hora relativa ya formateada ("hace un momento", "hace 5 min", "hace 2 h", "hace 3 d")
 * @param leida        si ya fue leída
 */
public record NotificacionVista(Long id, String tipo, String tipoEtiqueta, String texto, Long pqrsId,
        String horaRelativa, boolean leida) {

    /** Construye la vista de una notificación calculando la hora relativa contra {@code ahora}. */
    public static NotificacionVista de(Notificacion notificacion, LocalDateTime ahora) {
        Long pqrsId = notificacion.getPqrs() == null ? null : notificacion.getPqrs().getId();
        return new NotificacionVista(
                notificacion.getId(),
                notificacion.getTipo().name(),
                notificacion.getTipo().getEtiqueta(),
                notificacion.getTexto(),
                pqrsId,
                horaRelativa(notificacion.getCreadaEn(), ahora),
                notificacion.isLeida());
    }

    /** Diferencia legible entre {@code creada} y {@code ahora}, en español y en pasos simples. */
    static String horaRelativa(LocalDateTime creada, LocalDateTime ahora) {
        if (creada == null || ahora == null) {
            return "";
        }
        long minutos = ChronoUnit.MINUTES.between(creada, ahora);
        if (minutos < 1) {
            return "hace un momento";
        }
        if (minutos < 60) {
            return "hace " + minutos + " min";
        }
        long horas = minutos / 60;
        if (horas < 24) {
            return "hace " + horas + " h";
        }
        long dias = horas / 24;
        return "hace " + dias + " d";
    }
}
