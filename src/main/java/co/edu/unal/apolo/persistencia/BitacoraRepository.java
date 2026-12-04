package co.edu.unal.apolo.persistencia;

import co.edu.unal.apolo.dominio.RegistroBitacora;
import co.edu.unal.apolo.dominio.TipoAccion;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Acceso a datos de RegistroBitacora. Spring Data genera la implementación. */
public interface BitacoraRepository extends JpaRepository<RegistroBitacora, Long> {

    List<RegistroBitacora> findByPqrsIdOrderByFechaAsc(Long pqrsId);

    List<RegistroBitacora> findByUsuarioId(Long usuarioId);

    List<RegistroBitacora> findByPqrsIdAndAccionOrderByFechaAsc(Long pqrsId, TipoAccion accion);

    /**
     * Cuenta las acciones de un tipo registradas por un usuario dentro de un rango de fechas, ambos extremos
     * incluidos (CU-06-HU-03). Alimenta las métricas de "casos tomados" (TipoAccion.CASO_TOMADO) y "respuestas
     * enviadas" (TipoAccion.RESPUESTA_ENVIADA) de las estadísticas por operador. El campo de fecha es
     * RegistroBitacora.fecha (LocalDateTime), por eso el rango se recibe como inicio y fin de día.
     */
    long countByUsuarioIdAndAccionAndFechaBetween(
            Long usuarioId, TipoAccion accion, LocalDateTime desde, LocalDateTime hasta);
}
