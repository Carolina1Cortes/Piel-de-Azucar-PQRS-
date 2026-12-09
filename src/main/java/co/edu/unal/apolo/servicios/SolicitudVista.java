package co.edu.unal.apolo.servicios;

import java.time.LocalDateTime;

import co.edu.unal.apolo.dominio.EstadoSolicitud;
import co.edu.unal.apolo.dominio.SolicitudCaso;
import co.edu.unal.apolo.dominio.TipoSolicitud;

/**
 * Una solicitud de escalar o delegar lista para mostrar (M22b): se arma dentro de la transacción para no tocar
 * relaciones perezosas en la vista. {@code operadorSugerido}, {@code resueltaPor} y {@code notaDecision} pueden
 * ser nulos mientras la solicitud sigue pendiente o si no se sugirió a nadie.
 */
public record SolicitudVista(
        Long id,
        TipoSolicitud tipo,
        EstadoSolicitud estado,
        Long pqrsId,
        String radicado,
        String asunto,
        String solicitante,
        String motivo,
        String operadorSugerido,
        String resueltaPor,
        String notaDecision,
        LocalDateTime creadaEn,
        LocalDateTime resueltaEn) {

    /** Arma la vista a partir de la entidad, leyendo sus relaciones dentro de la transacción. */
    static SolicitudVista de(SolicitudCaso solicitud) {
        return new SolicitudVista(
                solicitud.getId(),
                solicitud.getTipo(),
                solicitud.getEstado(),
                solicitud.getPqrs() == null ? null : solicitud.getPqrs().getId(),
                solicitud.getPqrs() == null ? null : solicitud.getPqrs().getRadicado(),
                solicitud.getPqrs() == null ? null : solicitud.getPqrs().getAsunto(),
                solicitud.getSolicitante() == null ? null : solicitud.getSolicitante().getNombre(),
                solicitud.getMotivo(),
                solicitud.getOperadorSugerido() == null ? null : solicitud.getOperadorSugerido().getNombre(),
                solicitud.getResueltaPor() == null ? null : solicitud.getResueltaPor().getNombre(),
                solicitud.getNotaDecision(),
                solicitud.getCreadaEn(),
                solicitud.getResueltaEn());
    }
}
