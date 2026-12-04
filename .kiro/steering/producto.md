---
inclusion: always
---
# APOLO: qué es y qué se quiere

APOLO es una aplicación web para gestionar las PQRS (peticiones, quejas, reclamos y sugerencias) de **Piel de Azúcar**, una PyME colombiana de cuidado facial. Reemplaza el manejo manual de solicitudes por una bandeja única de casos clasificados, priorizados y con control del plazo legal de **15 días hábiles**. Es el proyecto del curso Ingeniería de Software I (UNAL Bogotá, Grupo 4, equipo Apolo).

## Roles
- **Operador:** atiende casos (toma, responde, nota interna, resuelve).
- **Admin = Líder de Servicio:** además administra plantillas (`/plantillas`, un Operador recibe 403) y, a futuro, operadores.
- **Persona cliente:** nunca entra al sistema; solo recibe correos.

## Decisiones de negocio ya tomadas (no cambiarlas sin que una persona lo pida)
- Un caso **crítico sin responsable** muestra "Automatización pausada" y bloquea la respuesta hasta que un operador lo toma. Al tomarlo pasa a "Atención inmediata".
- Resolver un caso exige **categoría de resolución y nota interna**; en un caso crítico, además, los **cuatro pasos del protocolo**.
- Las **notas internas** nunca se envían ni se muestran en la conversación con la persona cliente. Qué acciones exigen nota vive solo en `TipoAccion.exigeNotaInterna()`.
- Todo cambio de estado deja un registro en la bitácora (fecha, usuario, acción, estado anterior → nuevo).
- La prioridad de un caso sale de `tipo_consulta.prioridad_por_defecto`. Ante la duda en la clasificación, el caso se trata como crítico.
- Plazo: 15 días hábiles sin sábados, domingos ni festivos de la tabla `festivo`. Horas con `America/Bogota`.
- Los **tipos de consulta** vienen de la tabla oficial de Paula Mesa; las palabras clave de `data.sql` son provisionales.
- Canal único hoy: Gmail (`Canal.GMAIL`). Sin credenciales, la app usa `CanalSimulado` y debe seguir funcionando.

## Idioma
Todo texto visible, comentario y mensaje de commit va en **español** (tuteo neutro, lenguaje no sexista como en las pantallas actuales).
