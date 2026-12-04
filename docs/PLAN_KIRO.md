# Plan de trabajo para Kiro (tablero versionado)

Este archivo es la **fuente de verdad** de qué falta. Kiro lo lee en cada ejecución, toma **una sola tarea** y la entrega en un PR. El estado pasa a `Hecho` dentro del mismo PR, así que solo cambia en `main` cuando una persona lo fusiona.

## Reglas de elección (las aplica Kiro en cada ejecución)
1. Recorrer la tabla **en orden**. Elegir la primera fila con Estado `Pendiente` y Responsable `Kiro` cuyas dependencias estén todas en `Hecho`.
2. Si la primera fila pendiente es `Humano` y bloquea a las siguientes, **detenerse** y reportar qué falta.
3. No empezar si ya existe una rama `feature/M*` o `docs/M*` abierta, o un PR abierto de Kiro: una tarea a la vez.
4. Estados: `Pendiente` → `En PR` (mientras el PR está abierto) → `Hecho` (lo marca el PR al fusionarse). Una tarea que Kiro no puede terminar sin preguntar queda `Bloqueada` con la pregunta escrita en el PR.

## Tareas

| ID | Historia | Qué debe hacer (criterios de aceptación) | Archivos permitidos | Depende de | Responsable | Estado |
|---|---|---|---|---|---|---|
| M1 | CU-05-HU-01, HU-02, CU-02-HU-02 | Ejecutar `./mvnw verify` sobre `main-atenea`, revisar y fusionar el PR #33 con merge commit; borrar ramas viejas ya integradas. | — | — | Humano | Hecho |
| M2 | CU-00-HU-01 | Actualizar `README.md` y `docs/ENTREGA_5.md` con lo ya integrado (plantillas con adjuntos y respuesta sugerida, límites que ya no aplican). Agregar `.github/workflows/ci.yml` que ejecute `./mvnw verify` con JDK 21 en cada PR a `main`. Si GitHub rechaza el workflow por permisos, dejarlo en `docs/kiro/ci.yml.propuesto` y avisar. Corregir el README: Codespaces no trae JDK 21 por defecto; agregar .devcontainer/devcontainer.json que lo instale. | `.devcontainer/`,`README.md`, `docs/`, `.github/` | M1 | Kiro | Pendiente |
| M3 | CU-05-HU-04 | Que `data.sql` no revierta lo que se edite o inactive en las plantillas semilla (ids 1 a 4) al reiniciar. Una base nueva sigue cargando las 4 plantillas. Prueba que lo demuestre. Documentar el cambio de patrón en el PR. | `data.sql`, pruebas | M1 | Kiro | Pendiente |
| M4 | CU-01-HU-02 | Conectar `ClasificacionService` al simulador (E5-08): el formulario ya no exige elegir el tipo; si nada coincide, queda "Por clasificar manualmente". Extraer un servicio de recepción reutilizable (lo usará Gmail) que clasifique, calcule el plazo, cree cliente/PQRS/mensaje y envíe el acuse. Mantener la opción de corregir el tipo a mano. Pruebas unitarias y de controlador. | `EntradaSimuladaService` y nuevo servicio de recepción, `SimuladorController`, `CorreoSimuladoFormulario`, `simulador.html`, pruebas | M1 | Kiro | Pendiente |
| M5 | CU-02-HU-03 | `GmailCanal` (SMTP) según `gmail.md`: se activa solo con `apolo.gmail.usuario` no vacío; `CanalSimulado` se mantiene cuando está vacío. Envía asunto, cuerpo y adjuntos de `AlmacenArchivos`. Agregar `spring-boot-starter-mail` y las propiedades SMTP con valores vacíos. Pruebas con mocks, sin red. | `pom.xml`, `integracion/`, `application.properties`, pruebas | M4 | Kiro | Pendiente |
| M6 | CU-01-HU-03 | Lector IMAP programado (apagado por defecto): lee correos no leídos, evita duplicados por Message-ID en `pqrs.id_externo`, recorta cuerpos de más de 4000 caracteres, guarda lo necesario para responder en el mismo hilo (columna nueva en `schema.sql` con `IF NOT EXISTS`) y crea la PQRS con el servicio de recepción de M4. Intervalo y activación en `application.properties`. Pruebas con mocks. | `schema.sql`, `integracion/`, nuevo servicio en `servicios/`, `ApoloApplication` (solo `@EnableScheduling`), `application.properties`, pruebas | M4, M5 | Kiro | Pendiente |
| M7 | CU-05-HU-03 | Sugerir al operador las plantillas cuyas palabras clave coincidan con el correo, en la pantalla de respuesta. Antes, revisar qué ya hace `RespuestaSugeridaService` y completar solo lo que falta. | `RespuestaSugeridaService`, `PqrsService` (solo lo imprescindible), `CasoController`, `caso.html`, pruebas | M4 | Kiro | Pendiente |
| M8 | CU-06-HU-01, HU-02 | Pantalla `/operadores` solo Admin: listar, crear (contraseña BCrypt), editar y bloquear/desbloquear. Registrar `OPERADOR_BLOQUEADO` en la bitácora. Un Operador recibe 403. Módulo nuevo, imitando `Plantilla*`. | archivos nuevos en `presentacion/`, `servicios/`, `templates/`; una línea en `SeguridadConfig`; `inicio.html` (solo el enlace); pruebas | M1 | Kiro | Pendiente |
| M9 | CU-03-HU-05, HU-06 | Escalar y delegar casos desde la pantalla del caso. Escalar: estado `ESCALADA` con nota interna obligatoria (`exigeNotaInterna`). Delegar: cambia el responsable a otro operador no bloqueado. Ambas dejan bitácora. Pruebas de reglas y de controlador. | `PqrsService`, `CasoController`, `caso.html`, `DetalleCaso`, pruebas | M7, M8 | Kiro | Pendiente |
| M10a | CU-03-HU-07 | Control optimista (`@Version`) en `Pqrs` con columna `version` en `schema.sql`: si dos operadores toman el mismo caso, el segundo recibe un mensaje claro. | `Pqrs.java`, `schema.sql`, `ManejadorErrores`, `PqrsService` (solo el manejo del choque), pruebas | M6, M9 | Kiro | Pendiente |
| M10b | CU-03-HU-08 | Visibilidad por rol: el Operador ve solo los casos que le corresponden (sin responsable o suyos); el Admin ve todos. Documentar la regla en el PR para validarla con el equipo antes de fusionar. | `PqrsService`, `CasoController`, `PqrsRepository`, pruebas | M9, M10a | Kiro | Pendiente |
| M11 | CU-00-HU-02 | Actualizar `README.md` y `docs/ENTREGA_5.md` con el estado final y el procedimiento para activar Gmail con variables de entorno. | `README.md`, `docs/` | M10b | Kiro | Pendiente |
| M12 | CU-00-HU-02 | Prueba de punta a punta con la cuenta Gmail real (correo que llega, caso clasificado, respuesta recibida), etiqueta de versión y entrega. | — | M11 | Humano | Pendiente |

## Pasos humanos previos a Gmail (no los hace Kiro)
- Crear una cuenta Gmail de prueba, activar verificación en dos pasos y generar la contraseña de aplicación.
- Guardarla como secreto del entorno donde se pruebe (Codespaces o archivo local ignorado). **Nunca** en el repositorio ni en el chat con Kiro.
