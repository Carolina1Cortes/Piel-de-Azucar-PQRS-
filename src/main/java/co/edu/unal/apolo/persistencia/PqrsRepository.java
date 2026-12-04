package co.edu.unal.apolo.persistencia;

import co.edu.unal.apolo.dominio.EstadoPqrs;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.Prioridad;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Acceso a datos de Pqrs. Spring Data genera la implementación. */
public interface PqrsRepository extends JpaRepository<Pqrs, Long> {

    Optional<Pqrs> findByIdExterno(String idExterno);

    boolean existsByIdExterno(String idExterno);

    List<Pqrs> findByEstado(EstadoPqrs estado);

    List<Pqrs> findByPrioridad(Prioridad prioridad);

    List<Pqrs> findByResponsableId(Long usuarioId);

    /** PQRS sin resolver cuya fecha límite ya pasó respecto de la fecha dada (estado distinto de RESUELTA). */
    List<Pqrs> findByEstadoNotAndFechaLimiteBefore(EstadoPqrs estado, LocalDate fecha);

    /** Todas las PQRS con cliente, tipo de consulta y responsable cargados, ordenadas por fecha límite. */
    @Query("""
            select p from Pqrs p
            join fetch p.cliente
            join fetch p.tipoConsulta
            left join fetch p.responsable
            order by p.fechaLimite asc, p.id asc
            """)
    List<Pqrs> findAllConDetalle();

    /** Una PQRS con cliente, tipo de consulta y responsable cargados (se usa fuera de la transacción en las vistas). */
    @Query("""
            select p from Pqrs p
            join fetch p.cliente
            join fetch p.tipoConsulta
            left join fetch p.responsable
            where p.id = :id
            """)
    Optional<Pqrs> findByIdConDetalle(@Param("id") Long id);

    /** Las PQRS de una prioridad con el mismo detalle de findAllConDetalle, ordenadas por fecha límite. */
    @Query("""
            select p from Pqrs p
            join fetch p.cliente
            join fetch p.tipoConsulta
            left join fetch p.responsable
            where p.prioridad = :prioridad
            order by p.fechaLimite asc, p.id asc
            """)
    List<Pqrs> findByPrioridadConDetalle(@Param("prioridad") Prioridad prioridad);

    /**
     * Las PQRS que le corresponden a un operador con el mismo detalle y orden que findAllConDetalle:
     * las que no tienen responsable (sin asignar) más las que él atiende (CU-03-HU-08).
     */
    @Query("""
            select p from Pqrs p
            join fetch p.cliente
            join fetch p.tipoConsulta
            left join fetch p.responsable
            where p.responsable is null or p.responsable.id = :usuarioId
            order by p.fechaLimite asc, p.id asc
            """)
    List<Pqrs> findVisiblesParaOperadorConDetalle(@Param("usuarioId") Long usuarioId);

    /**
     * Igual que findVisiblesParaOperadorConDetalle pero solo para una prioridad (las críticas en la bandeja),
     * con el mismo detalle y orden (CU-03-HU-08). La prioridad llega por parámetro para no acoplar el enum en la JPQL.
     */
    @Query("""
            select p from Pqrs p
            join fetch p.cliente
            join fetch p.tipoConsulta
            left join fetch p.responsable
            where (p.responsable is null or p.responsable.id = :usuarioId)
              and p.prioridad = :prioridad
            order by p.fechaLimite asc, p.id asc
            """)
    List<Pqrs> findVisiblesParaOperadorPorPrioridadConDetalle(@Param("usuarioId") Long usuarioId,
            @Param("prioridad") Prioridad prioridad);

    // ---------- CU-06-HU-03: agregaciones para las estadísticas por operador

    /**
     * PQRS resueltas por un operador dentro de un rango de fechas de resolución, ambos extremos incluidos
     * (CU-06-HU-03). El servicio las usa para contar los "casos resueltos", para los "críticos atendidos"
     * (filtrando por Prioridad.CRITICA) y para calcular los "días promedio" entre llegada y resolución en Java
     * (evitando funciones de fecha no portables a H2). El filtro combina estado RESUELTA, resueltaPor y el rango
     * de fechaResolucion (LocalDateTime), por eso el rango llega como inicio y fin de día.
     */
    List<Pqrs> findByResueltaPorIdAndEstadoAndFechaResolucionBetween(
            Long usuarioId, EstadoPqrs estado, LocalDateTime desde, LocalDateTime hasta);

    /**
     * Cuenta los casos "en curso" de un operador como instantánea del estado ACTUAL (no se filtra por rango):
     * PQRS de las que es responsable y cuyo estado es distinto del dado (RESUELTA) (CU-06-HU-03).
     */
    long countByResponsableIdAndEstadoNot(Long usuarioId, EstadoPqrs estado);

    /**
     * Cuenta los casos "vencidos" de un operador como instantánea del estado ACTUAL (no se filtra por rango):
     * PQRS de las que es responsable, con estado distinto del dado (RESUELTA) y cuya fecha límite ya pasó
     * respecto de la fecha indicada (hoy según el Clock) (CU-06-HU-03).
     */
    long countByResponsableIdAndEstadoNotAndFechaLimiteBefore(
            Long usuarioId, EstadoPqrs estado, LocalDate fecha);
}
