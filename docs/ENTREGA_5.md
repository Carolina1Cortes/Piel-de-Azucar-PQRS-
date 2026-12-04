# Estado de la Entrega 5

Estado de los 15 elementos comprometidos en la planeación de la Entrega 5, tal como están en `main`.

> **Actualización (entrega final, diciembre 2026).** Esta tabla describe el estado al cierre de la Entrega 5. Después se completaron las tareas M4 a M10 del plan ([docs/PLAN_KIRO.md](PLAN_KIRO.md)). Dos afirmaciones de esta sección quedaron **desactualizadas** y se corrigen abajo: (1) el canal ya no es solo un mock, existe un canal real por Gmail (`GmailCanal`) que se activa cuando se configura la cuenta; por defecto, sin credenciales, se sigue usando `CanalSimulado` y no se envían correos reales; (2) E5-08 (clasificación integrada al simulador) quedó **Hecho**. El estado final consolidado está en el [README.md](../README.md).

| ID | Elemento | Estado | Dónde |
|---|---|---|---|
| E5-01 | Lenguaje neutro en las pantallas | Hecho | PR #16 |
| E5-02 | Lenguaje neutro en el código | Hecho | PR #16 |
| E5-03 | README: ejecución local, Codespaces y canal mock | Hecho | PR #16 |
| E5-04 | Ajustes de arranque en la rama principal | Hecho según el PR #16; falta comprobarlo en un Codespace nuevo | PR #16 |
| E5-05 | Canal como columna en la bandeja | Hecho | PR #21 |
| E5-06 | Radicado y confirmación de recepción | Hecho | PR #14 |
| E5-07 | Clasificación automática por palabras clave | Hecho como servicio (`ClasificacionService`) | PR #17 |
| E5-08 | Clasificación integrada al simulador | **Hecho tras la Entrega 5 (M4).** El simulador ya no exige elegir el tipo: `ClasificacionService` clasifica por palabras clave desde un servicio de recepción reutilizable y deja el caso "Por clasificar manualmente" si nada coincide. Al cierre de la Entrega 5 figuraba como "No hecho" | M4 |
| E5-09 | Estado Atención inmediata | Hecho: al tomar un caso crítico, visible en bandeja y detalle | PR #13 y #15 |
| E5-10 | Lista de chequeo del protocolo crítico | Hecho | PR #14 |
| E5-11 | Notas internas obligatorias | Hecho | PR #25 |
| E5-12 | Bitácora de todos los cambios de estado | Hecho | PR #25 |
| E5-13 | Resolver caso con resolución categorizada | Hecho | commit `253fdbb` |
| E5-14 | Datos de referencia verificados | Hecho: tipos de consulta y festivos 2026 y 2027 | PR #20 |
| E5-15 | Cobertura y verificación | Hecho: `./mvnw verify` exige 80 % de cobertura en `servicios` (JaCoCo) | PR #18 |

## Integrado después de la Entrega 5 (rama atenea)

Tras fusionar la rama `integra-atenea` en `main`, quedaron integradas en `servicios` dos capacidades de CU-02-HU-02 que antes figuraban como pendientes:

- **Adjuntos en la respuesta** (`AdjuntoService`): el operador puede adjuntar hasta 5 archivos JPG, PNG o PDF a la respuesta; se validan por tipo y por el tamaño máximo del canal antes de enviarlos.
- **Respuesta sugerida desde plantilla** (`RespuestaSugeridaService`): si el tipo de consulta del caso tiene una plantilla activa, el operador precarga el asunto y el cuerpo con las variables reemplazadas (`{nombre}`, `{radicado}`, `{fecha_limite}`) y adjunta los archivos de esa plantilla.

Al cierre de la Entrega 5, el canal seguía siendo el mock `CanalSimulado` y estas respuestas (texto y adjuntos) se registraban en el log sin enviarse por correo real. La sugerencia de plantillas por palabras clave del correo (CU-05-HU-03) y la integración real con Gmail figuraban como pendientes; ambas se completaron después (ver la sección siguiente).

## Completado después de la Entrega 5 (plan M4-M10)

Estas capacidades se construyeron en las tareas posteriores del plan ([docs/PLAN_KIRO.md](PLAN_KIRO.md)) y están integradas en `main`. El detalle de uso y de activación está en el [README.md](../README.md).

| Tarea | Capacidad | Estado |
|---|---|---|
| M4 (CU-01-HU-02) | Clasificación automática conectada al simulador y servicio de recepción reutilizable (clasifica, calcula plazo, crea cliente/PQRS/mensaje y envía el acuse). Cierra E5-08 | Hecho |
| M5 (CU-02-HU-03) | Canal real por Gmail (`GmailCanal`, SMTP) que envía asunto, cuerpo y adjuntos. Se activa solo con `apolo.gmail.usuario` no vacío; si está vacío se usa `CanalSimulado` | Hecho |
| M6 / M6b (CU-01-HU-03) | Lector IMAP programado (apagado por defecto), con dedup por Message-ID, recorte de cuerpos largos y filtrado de remitentes automáticos | Hecho |
| M7 / M7b (CU-05-HU-03) | Sugerencia de plantillas en la pantalla del caso por tipo exacto, por categoría y por palabras clave (con su origen); campo "Palabras clave" en las plantillas | Hecho |
| M8 (CU-06-HU-01, HU-02) | Módulo de operadores (`/operadores`, solo Admin): listar, crear, editar, bloquear y desbloquear usuarios | Hecho |
| M8b (CU-06-HU-03) | Estadísticas por operador (`/operadores/estadisticas`, solo Admin) con filtro de fechas | Hecho |
| M9 (CU-03-HU-05, HU-06) | Escalar (estado `ESCALADA`, nota obligatoria) y delegar (reasigna responsable, estado `DELEGADA`) desde la pantalla del caso | Hecho |
| M10a (CU-03-HU-07) | Control optimista de concurrencia (`@Version`) al tomar o modificar un caso | Hecho |
| M10c (CU-02-HU-03) | Hilos de Gmail: las respuestas llevan `In-Reply-To`/`References` para caer en el mismo hilo | Hecho |
| M10b (CU-03-HU-08) | Visibilidad por rol: un Operador no entra al detalle de un caso ajeno (404) y el Admin ve todo. El filtro de la bandeja por rol quedó implementado en el servicio pero aún **sin conectar** a la pantalla de inicio | Parcial |

## Decisiones de negocio tomadas
- **Atención inmediata:** un caso crítico pasa a ese estado al tomarlo.
- **Notas internas obligatorias:** al resolver y al escalar. Nunca se muestran en la conversación con la persona cliente.
- **Resolver un caso crítico:** exige completar los cuatro pasos del protocolo.
- **Bloqueo de operadores:** no se borran usuarios (la bitácora los referencia); no se puede bloquear a sí mismo ni al último Admin activo; el bloqueo queda en la bitácora (`OPERADOR_BLOQUEADO`).
- **Delegar:** reasigna el responsable a otro operador no bloqueado y sirve para sacar los casos de un operador bloqueado.

## Pendiente
- E5-08 quedó **Hecho** (M4); ya no es un pendiente.
- Conectar el filtro de la bandeja por rol a la pantalla de inicio (la regla ya existe en el servicio; ver M10b arriba).
- Prueba de punta a punta con la cuenta Gmail real (M12, humana) y etiqueta de versión de entrega.
- Festivo del 13 de julio de 2026 (Ley 2578 de 2026): hay una demanda ante la Corte Constitucional; revisar si cambia.
