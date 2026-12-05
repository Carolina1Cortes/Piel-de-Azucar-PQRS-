package co.edu.unal.apolo.servicios;

import java.time.LocalDate;

import co.edu.unal.apolo.dominio.Categoria;
import co.edu.unal.apolo.dominio.EstadoPqrs;
import co.edu.unal.apolo.dominio.Prioridad;
import co.edu.unal.apolo.dominio.TipoAutomatizacion;

/**
 * Filtros de la búsqueda de la bandeja (CU-01-HU-03). Todos son opcionales y se combinan con AND. La visibilidad
 * por rol la aplica siempre {@link PqrsService#buscar} y no depende de estos filtros. Ver "Especificación de
 * filtros" en {@code docs/PLAN_KIRO.md}.
 *
 * @param q              texto libre: busca sin tildes ni mayúsculas en radicado, asunto, nombre y correo del cliente
 * @param categoria      categoría del tipo de consulta (incluye "Por clasificar"); null = todas
 * @param prioridad      prioridad del caso; null = todas (reemplaza la antigua pestaña "Críticos")
 * @param estado         estado del caso (incluye Resuelta para el histórico); null = todos
 * @param automatizacion tipo de automatización del tipo de consulta; null = todos
 * @param desde          límite inferior inclusivo del rango sobre la fecha de llegada; null = sin límite
 * @param hasta          límite superior inclusivo del rango sobre la fecha de llegada; null = sin límite
 * @param responsable    a quién pertenece el caso ({@link Responsable}); null se trata como {@link Responsable#TODOS}
 * @param orden          criterio de orden ({@link Orden}); null se trata como {@link Orden#VENCE}
 */
public record FiltroPqrs(
        String q,
        Categoria categoria,
        Prioridad prioridad,
        EstadoPqrs estado,
        TipoAutomatizacion automatizacion,
        LocalDate desde,
        LocalDate hasta,
        Responsable responsable,
        Orden orden) {

    /** Normaliza los valores con valor por defecto para no tener que repetir el null-check en el servicio. */
    public FiltroPqrs {
        responsable = responsable == null ? Responsable.TODOS : responsable;
        orden = orden == null ? Orden.VENCE : orden;
    }

    /** Filtro vacío: sin texto ni facetas, responsable "todos" y orden por vencimiento. */
    public static FiltroPqrs vacio() {
        return new FiltroPqrs(null, null, null, null, null, null, null, Responsable.TODOS, Orden.VENCE);
    }

    /** A quién pertenece el caso. Para un operador "todos" ya significa "los que puede ver". */
    public enum Responsable {
        TODOS, MIOS, SIN_ASIGNAR
    }

    /** Criterio de orden de la bandeja. */
    public enum Orden {
        /** Abiertas primero por fecha límite ascendente; las resueltas al final. */
        VENCE,
        /** Crítica > Alta > Media > Baja. */
        PRIORIDAD,
        /** Las más recientes por fecha de llegada primero. */
        LLEGADA
    }
}
