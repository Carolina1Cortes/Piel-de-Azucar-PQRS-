package co.edu.unal.apolo.persistencia;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import co.edu.unal.apolo.dominio.EstadoSolicitud;
import co.edu.unal.apolo.dominio.SolicitudCaso;
import co.edu.unal.apolo.dominio.TipoSolicitud;

/** Acceso a datos de las solicitudes de escalar y delegar (CU-04-HU-03 y HU-04). Spring Data genera la implementación. */
public interface SolicitudRepository extends JpaRepository<SolicitudCaso, Long> {

    /** Sostiene la regla "una sola solicitud pendiente por caso y tipo". */
    boolean existsByPqrsIdAndTipoAndEstado(Long pqrsId, TipoSolicitud tipo, EstadoSolicitud estado);

    /** Solicitudes de un estado (por ejemplo, las PENDIENTE para el tablero del Admin), de la más reciente a la más antigua. */
    List<SolicitudCaso> findByEstadoOrderByCreadaEnDesc(EstadoSolicitud estado);

    /** Todas las solicitudes, de la más reciente a la más antigua (historial del Admin). */
    List<SolicitudCaso> findAllByOrderByCreadaEnDesc();

    /** Solicitudes de un caso, de la más reciente a la más antigua (para mostrarlas en el detalle). */
    List<SolicitudCaso> findByPqrsIdOrderByCreadaEnDesc(Long pqrsId);

    /** Cantidad de solicitudes en un estado (contador de pendientes para la barra superior). */
    long countByEstado(EstadoSolicitud estado);
}
