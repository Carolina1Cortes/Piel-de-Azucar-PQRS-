package co.edu.unal.apolo.persistencia;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import co.edu.unal.apolo.dominio.Notificacion;

/** Acceso a datos de Notificacion (CU-00-HU-04). Spring Data genera la implementación. */
public interface NotificacionRepository extends JpaRepository<Notificacion, Long> {

    /** Notificaciones de un usuario, de la más reciente a la más antigua (para el panel y el historial). */
    List<Notificacion> findByUsuarioIdOrderByCreadaEnDesc(Long usuarioId);

    /** Cantidad de notificaciones sin leer de un usuario (para el contador de la campana). */
    long countByUsuarioIdAndLeidaFalse(Long usuarioId);

    /** Notificaciones sin leer de un caso (para marcarlas leídas para todos al decidir la automatización). */
    List<Notificacion> findByPqrsIdAndLeidaFalse(Long pqrsId);
}
