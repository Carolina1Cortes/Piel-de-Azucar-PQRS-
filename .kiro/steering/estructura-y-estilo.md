---
inclusion: always
---
# Estructura y estilo del código

Reglas completas del equipo: #[[file:CONVENCIONES.md]]. Resumen que nunca se debe violar:

## Capas (paquete base `co.edu.unal.apolo`)
`presentacion → servicios → (integracion, persistencia) → dominio`. Prohibido saltarse una capa.
- `presentacion`: controladores Spring MVC y formularios. Solo reciben, validan formato, llaman a **un servicio** y eligen la vista. Nunca acceden a repositorios ni tienen reglas de negocio.
- `servicios`: reglas de negocio (clasificación, plazo, bloqueo de críticos, escalamiento, prioridad, estado). Cada regla lleva prueba unitaria.
- `integracion`: puertos y adaptadores hacia afuera (`CanalMensajeria`, `AlmacenArchivos`).
- `persistencia`: repositorios Spring Data. `dominio`: entidades y enumeraciones. `seguridad`: Spring Security. `configuracion`: beans y propiedades.
- Cada paquete tiene `package-info.java`; si se crea un paquete nuevo, se agrega.

## Nombres
- Clases, métodos, variables, tablas y columnas en **español sin tildes ni eñes** (`fechaLimite`, `fecha_limite`, `tomarCaso`). Excepción: métodos de Spring Data (`findByEstado`).
- `PascalCase` clases, `camelCase` métodos/atributos, `MAYUSCULAS_CON_GUION_BAJO` constantes y valores de enum, `snake_case` y singular en tablas (`pqrs`, `cliente`).
- Interfaces sin prefijo `I`; implementaciones con nombre propio (`GmailCanal`, `CanalSimulado`).
- Textos visibles, comentarios y Javadoc en español.

## Patrones que ya usa el proyecto (imitarlos)
- Inyección **por constructor**, sin `@Autowired` en atributos.
- Enums guardados como texto (`@Enumerated(EnumType.STRING)`) con etiqueta legible (`getEtiqueta()`), igual que `TipoAccion` y `Canal`.
- Errores de negocio con `ReglaNegocioException`; recursos inexistentes con `RecursoNoEncontradoException` (la maneja `ManejadorErrores`).
- Servicios `@Service` con `@Transactional` (`readOnly = true` en consultas), Javadoc corto que explica la regla y a qué historia pertenece (por ejemplo `(CU-05-HU-01)`).
- Fechas con el `Clock` inyectado (`RelojConfig`), nunca `LocalDateTime.now()` suelto.
- Controladores devuelven nombres de vista Thymeleaf y usan `RedirectAttributes` para mensajes; formularios con clases `*Formulario` y validación Jakarta.
- Sin código comentado y sin `System.out.println` (usar SLF4J).
- Antes de escribir algo nuevo, **buscar una clase parecida y copiar su forma** (por ejemplo `PlantillaService` + `PlantillaController` + sus pruebas).
