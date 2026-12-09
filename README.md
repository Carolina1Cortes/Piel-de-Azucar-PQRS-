# APOLO

Aplicación web para gestionar las PQRS (peticiones, quejas, reclamos y sugerencias) de **Piel de Azúcar**, una PyME colombiana de cuidado facial. Busca reemplazar el manejo manual de solicitudes recibidas por distintos canales con una bandeja única de casos clasificados, priorizados y con control del plazo legal de 15 días hábiles.

- **Curso:** Ingeniería de Software I (SIA 2016701), Grupo 4, 2026-II, Universidad Nacional de Colombia, Sede Bogotá
- **Docente:** Santiago Leonardo Delgado Mejía
- **Equipo Apolo:** Linda Carolina Cortes Bustos, Antonio Garay Pinzón, Angel David Baez Camargo, Jorshua Leandro Coronado Romero, Sebastian David Perez Perez

## Estado actual: entrega final (revisión diciembre 2026)

Un operador autenticado consulta un caso, lo toma y envía una respuesta personalizada; las acciones relevantes quedan en la bitácora. Sobre esa base, la entrega final añadió la clasificación automática en el simulador, la sugerencia de plantillas en tres vías, el módulo de operadores con estadísticas, las acciones de escalar y delegar, el control optimista de concurrencia y el **canal real por Gmail** (envío por SMTP y lector de entrada por IMAP, ambos opcionales).

Por defecto la aplicación funciona **sin Gmail y sin servicios externos**: usa el canal simulado (`CanalSimulado`) y no envía correos reales. Gmail se activa solo si se configura la cuenta mediante variables de entorno (ver [Configuración de Gmail](#configuración-de-gmail)).

### Funcionalidades implementadas

- **Inicio de sesión** con roles Operador y Admin mediante Spring Security. Las contraseñas se almacenan con hash BCrypt. Las rutas de la aplicación requieren autenticación, excepto las rutas públicas necesarias para el inicio de sesión y los recursos estáticos.
- **Entrada simulada de correos** (`/simulador`): permite registrar un correo entrante y crear una PQRS con su persona cliente y mensaje. El tipo de consulta ya **no se elige a mano**: `ClasificacionService` lo deduce por palabras clave y, si nada coincide, el caso queda "Por clasificar manualmente"; el operador puede corregir el tipo después. El simulador y el lector de Gmail comparten el mismo servicio de recepción, que clasifica, calcula el plazo, crea cliente/PQRS/mensaje y envía el acuse de recibo.
- **Bandeja de casos** con filtros Todos / Críticos y visualización de estado, responsable y plazo en días hábiles.
- **Cálculo de plazos:** calcula la fecha límite de 15 días hábiles, excluyendo sábados, domingos y los festivos registrados en la tabla `festivo`.
- **Atención de casos críticos:** cuando un caso crítico no tiene responsable, se muestra el aviso "Automatización pausada" y se bloquea el formulario de respuesta hasta que un operador lo tome.
- **Toma de casos:** asigna el caso al operador, cambia su estado a "En atención", habilita el envío de respuestas y registra la acción en la bitácora.
- **Respuesta manual con adjuntos** (CU-02-HU-02): guarda el mensaje saliente en la conversación y lo entrega a `CanalSimulado`, que registra el envío en el log de la aplicación. El operador puede adjuntar hasta 5 archivos JPG, PNG o PDF; se validan por tipo y por el tamaño máximo configurado para el canal antes de enviarlos (`AdjuntoService`).
- **Respuesta sugerida desde plantilla** (CU-02-HU-02): si el tipo de consulta del caso tiene una plantilla activa, el operador puede precargar el asunto y el cuerpo con las variables ya reemplazadas (`{nombre}`, `{radicado}`, `{fecha_limite}`) y adjuntar los archivos de esa plantilla (por ejemplo, una guía de uso), que viajan con la respuesta y pasan por las mismas validaciones de adjuntos (`RespuestaSugeridaService`).
- **Trazabilidad:** las acciones relevantes de atención quedan asociadas al caso mediante registros de bitácora. Todo cambio de estado de un caso deja un registro con fecha, usuario, acción y el cambio de estado (por ejemplo, "Pendiente → Atención inmediata").
- **Plantillas de respuesta** (`/plantillas`, CU-05-HU-01): el Líder de Servicio (rol Admin) crea, edita y elimina plantillas con título, categoría (Envíos, Devoluciones, ...), un tipo de consulta opcional (el que permite sugerirla en los casos de ese tipo) y variables dinámicas (`{nombre}`, `{radicado}`, `{fecha_limite}`). Una variable mal escrita se rechaza al guardar. Las plantillas se leen siempre de la base de datos, sin caché.
- **Notas internas:** el operador responsable (o un Admin) puede agregar notas al caso. Quedan solo en la bitácora, visibles para el equipo; nunca se envían ni aparecen en la conversación con la persona cliente. La regla de qué acciones exigen una nota está en `TipoAccion.exigeNotaInterna()` (hoy: resolver y la propia nota); esas acciones se rechazan si no traen nota.
- **Sugerencia de plantillas en la pantalla del caso** (CU-05-HU-03): al responder, se sugieren plantillas activas en tres vías y sin repetirlas, indicando su origen: por el tipo de consulta exacto ("Por tipo"), por la misma categoría ("Por categoría", hasta cinco) y por palabras clave del correo ("Por palabras clave"). Las plantillas tienen un campo "Palabras clave" (separadas por coma) que se edita al crearlas o editarlas.
- **Escalar y delegar casos** (CU-03-HU-05, HU-06, HU-08): solo el Admin escala o delega directamente, siempre con nota. Escalar deja el caso en `ESCALADA` y sube su prioridad; delegar reasigna el responsable a otro operador no bloqueado y deja el caso en `DELEGADA`. El Operador no actúa directo: **solicita** el escalamiento o la delegación con un motivo (y, al delegar, un operador sugerido), y el caso solo cambia cuando un Admin acepta la solicitud; si la rechaza, deja una nota y el caso sigue igual. Las solicitudes pendientes se gestionan en `/solicitudes` (solo Admin). Todo queda en la bitácora.
- **Control optimista de concurrencia** (CU-03-HU-07): `Pqrs` lleva una columna `version` (`@Version`). Si dos operadores toman o modifican el mismo caso a la vez, el segundo recibe un mensaje claro en vez de pisar el cambio del primero.
- **Módulo de operadores** (`/operadores`, CU-06-HU-01 y HU-02, solo Admin): lista los usuarios con su rol y estado y permite crear (nombre, correo único, rol y contraseña inicial definida por el Admin y guardada con BCrypt), editar nombre y rol, bloquear y desbloquear. No se borran usuarios porque la bitácora los referencia. No se puede bloquear a sí mismo ni al último Admin activo; el bloqueo queda en la bitácora (`OPERADOR_BLOQUEADO`). Un Operador que entre recibe un error 403.
- **Estadísticas por operador** (`/operadores/estadisticas`, CU-06-HU-03, solo Admin): se abre desde `/operadores` y tiene filtro de fechas (por defecto, los últimos 30 días). Muestra por operador los casos tomados, las respuestas enviadas, los casos resueltos, en curso, vencidos, los casos críticos atendidos y los días promedio entre la llegada y la resolución, con una fila de totales del equipo. No muestra datos personales de las personas cliente.
- **Canal intercambiable simulado ↔ Gmail** (CU-01-HU-04, CU-02-HU-03 y CU-01-HU-03): la salida (`CanalMensajeria`) y la entrada (`LectorCorreo`) son puertos con una implementación simulada y una real; una sola condición (`GmailConfigurado`) activa exactamente una de cada par según haya o no credenciales de Gmail. En modo Gmail, `GmailCanal` responde por SMTP (en el mismo hilo del correo, `In-Reply-To`/`References`) y `LectorCorreoGmail` recibe por IMAP con las mismas credenciales. En modo simulado, el simulador recorre el mismo camino que Gmail a través de una bandeja en memoria. Ver [Configuración de Gmail](#configuración-de-gmail).

## Cómo funciona el flujo de atención

1. Un operador inicia sesión y accede a la bandeja de PQRS.
2. Un correo entra por el simulador o, si Gmail está activo, por el lector IMAP. El servicio de recepción clasifica el tipo de consulta por palabras clave (o lo deja "Por clasificar manualmente") y el caso hereda la prioridad configurada para ese tipo.
3. El sistema calcula la fecha límite de atención y presenta el caso en la bandeja.
4. El operador abre el detalle y consulta la información de la persona cliente, la conversación y la bitácora.
5. Si el caso es crítico y no tiene responsable, la aplicación pausa la automatización y exige que un operador lo tome antes de responder.
6. Al tomarlo, el operador queda como responsable y el caso pasa a estado "En atención".
7. El operador redacta y envía una respuesta. El mensaje queda guardado en la conversación y la acción se registra en la bitácora.

Las reglas de negocio de este flujo se encuentran en la capa de servicios. Los controladores reciben las solicitudes y coordinan la navegación, pero no acceden directamente a los repositorios ni concentran las reglas.

## Arquitectura del sistema

APOLO es un monolito web desarrollado con Spring Boot. Está organizado en capas con responsabilidades separadas:

| Capa | Responsabilidad |
|---|---|
| Presentación (`presentacion`) | Controladores Spring MVC y coordinación de las vistas Thymeleaf. |
| Servicios (`servicios`) | Reglas de negocio para registrar, consultar, tomar y responder PQRS, además del cálculo de días hábiles. |
| Integración (`integracion`) | Abstracción del canal de mensajería y sus implementaciones (`CanalSimulado` y `GmailCanal` por SMTP), más el lector de entrada por IMAP. |
| Persistencia (`persistencia`) | Repositorios Spring Data JPA para consultar y guardar información. |
| Dominio (`dominio`) | Entidades y enumeraciones que representan los conceptos del sistema. |
| Seguridad (`seguridad`) | Autenticación, roles y bloqueo de usuarios mediante Spring Security. |
| Configuración (`configuracion`) | Beans y propiedades compartidas de la aplicación. |

La dirección de dependencias es:

```text
presentacion → servicios → (integracion, persistencia) → dominio
```

La capa de servicios concentra las reglas de negocio. Esta separación permite probarlas sin levantar la interfaz web y facilita cambiar componentes de integración sin modificar los controladores.

### Estructura principal

```text
src/
├── main/
│   ├── java/co/edu/unal/apolo/
│   │   ├── presentacion/
│   │   ├── servicios/
│   │   ├── integracion/
│   │   ├── persistencia/
│   │   ├── dominio/
│   │   ├── seguridad/
│   │   └── configuracion/
│   └── resources/
│       ├── templates/
│       ├── static/
│       ├── schema.sql
│       ├── data.sql
│       └── application.properties
└── test/
```

## Seguridad

La autenticación y el control de acceso se implementan con Spring Security.

- Las contraseñas se verifican mediante BCrypt; no se almacenan en texto plano.
- La aplicación diferencia los roles Admin y Operador.
- Los usuarios bloqueados no pueden iniciar sesión.
- Las operaciones de tomar y responder también comprueban que el operador no esté bloqueado. Por tanto, el bloqueo se vuelve a validar al ejecutar estas acciones, incluso si el usuario ya tenía una sesión iniciada.
- Los formularios que modifican información utilizan protección CSRF.

Los módulos de administración son solo para el rol Admin (Líder de Servicio); un Operador recibe un error 403 al entrar a las plantillas de respuesta (`/plantillas`), al módulo de operadores (`/operadores`) y a las estadísticas (`/operadores/estadisticas`).

La visibilidad de casos por rol está aplicada de extremo a extremo: un Operador solo ve sus propios casos y los que no tienen responsable, tanto en la bandeja como en la búsqueda, los filtros y las notificaciones; si intenta abrir el detalle de un caso ajeno recibe un 404. El Admin ve todos los casos. La regla vive en `PqrsService.buscar` (con `JpaSpecificationExecutor`) y se aplica en la pantalla de inicio.

## Base de datos y persistencia

- **Motor:** H2 embebida en modo archivo.
- **Ubicación:** `./data/apolo` (el archivo de base de datos se encuentra dentro de `data/`, carpeta ignorada por Git).
- **Acceso a datos:** Spring Data JPA.
- **Esquema:** `src/main/resources/schema.sql` define las tablas y sus restricciones. Es la fuente versionada del esquema; Hibernate está configurado con `ddl-auto=none` y no crea ni modifica las tablas.
- **Datos iniciales:** `src/main/resources/data.sql` carga los datos de prueba y se puede ejecutar en cada arranque.
- **Tablas:** `cliente`, `usuario`, `tipo_consulta`, `plantilla_respuesta`, `pqrs`, `mensaje`, `adjunto`, `registro_bitacora` y `festivo`.

Para reiniciar la base de datos local desde cero, detén la aplicación y elimina la carpeta `data/`. Al iniciar de nuevo, se crearán las tablas y se cargarán los datos iniciales.

### Usuarios de prueba

| Rol | Correo | Contraseña |
|---|---|---|
| Admin | `paula@pieldeazucar.co` | `apolo2026` |
| Operador | `operador1@pieldeazucar.co` | `apolo2026` |
| Operador bloqueado | `operador2@pieldeazucar.co` | `apolo2026` |

Estas credenciales son únicamente para el entorno de desarrollo y demostración. No deben utilizarse en producción.

## Requisitos

- **JDK 21**. En local debe instalarse por separado. En GitHub Codespaces lo instala el devcontainer (`.devcontainer/devcontainer.json`); Codespaces no lo trae por defecto.
- No es necesario instalar Maven ni un servidor de base de datos: el proyecto incluye Maven Wrapper y utiliza H2.
- La primera ejecución necesita conexión a internet para descargar Maven y las dependencias. Una vez descargadas, la aplicación puede ejecutarse localmente sin servicios externos.

## Instalación y ejecución

Clona el repositorio y entra en la carpeta del proyecto. Hay dos formas de ejecutar la aplicación.

### Opción A: en local (VS Code con JDK 21)

Instala el JDK 21 por tu cuenta (en local no se usa el devcontainer) y ejecuta:

```bash
./mvnw spring-boot:run          # Linux / macOS
mvnw.cmd spring-boot:run        # Windows
```

Abre <http://localhost:8080> en el navegador.

### Opción B: en GitHub Codespaces

> Codespaces **no trae JDK 21 por defecto**. Este repositorio incluye `.devcontainer/devcontainer.json`, que instala el JDK 21 (Amazon Corretto) al crear el Codespace, así que no hace falta instalarlo a mano.

1. Abre el repositorio en un Codespace nuevo y espera a que termine de construirse el contenedor (el devcontainer instala el JDK 21).
2. En la terminal ejecuta `./mvnw spring-boot:run`. Para comprobar la versión de Java, usa `java -version` (debe ser 21).
3. Cuando arranque, abre la pestaña **Puertos** de VS Code y haz clic en la URL pública del puerto `8080`. Esa URL (del tipo `https://<nombre>-8080.app.github.dev`) es la dirección de la aplicación en Codespaces: **`localhost:8080` no funciona desde tu navegador en Codespaces**.
4. Inicia sesión con uno de los [usuarios de prueba](#usuarios-de-prueba).

### Generar el artefacto ejecutable

```bash
./mvnw package
java -jar target/apolo-0.1.0-SNAPSHOT.jar
```

La aplicación utiliza el puerto `8080` de forma predeterminada. Las fechas y horas (bitácora, mensajes, plazos) se calculan con la hora de Bogotá (`America/Bogota`), sin importar la zona horaria del equipo.

### Canal de mensajería: simulado por defecto, real con Gmail

La aplicación corre en uno de dos **modos** según las credenciales de Gmail, sin que el resto del código sepa cuál está activo (solo habla con los puertos `CanalMensajeria` y `LectorCorreo`):

- **Modo simulado** (por defecto, sin credenciales): no envía correos reales. La salida es `CanalSimulado` (deja cada envío en el log) y la entrada es `LectorCorreoSimulado`, que lee de una bandeja en memoria (`BuzonSimulado`). El simulador (`/simulador`) deposita el correo en esa bandeja y lo procesa por el mismo camino que Gmail. Todo funciona sin conexión.
- **Modo Gmail** (con usuario y clave de aplicación): la salida es `GmailCanal` (SMTP) y la entrada es `LectorCorreoGmail` (IMAP). El lector real se enciende con las **mismas** credenciales del envío; no hay un interruptor aparte. En este modo el simulador no está disponible (redirige a la bandeja con un aviso), porque los correos llegan de verdad por IMAP.

Cambiar de modo es pegar o borrar las dos credenciales y reiniciar; ver [Cambiar entre simulado y Gmail](#cambiar-entre-simulado-y-gmail) y [Configuración de Gmail](#configuración-de-gmail).

### Consola H2

> **Solo disponible si la aplicación se inicia en local** (VS Code con JDK 21). En Codespaces la dirección de la aplicación es otra (la URL de la pestaña Puertos) y la consola H2 no es accesible.

En local, la consola de desarrollo está disponible en <http://localhost:8080/h2-console>.

- **JDBC URL:** `jdbc:h2:file:./data/apolo`
- **Usuario:** `sa`
- **Contraseña:** vacía

La consola debe utilizarse únicamente en el entorno local de desarrollo.

## Pruebas y cobertura

> Las pruebas corren con **JDK 21**. Con una versión más nueva de Java, las pruebas con Mockito y la cobertura de JaCoCo fallan por incompatibilidad del instrumentador, no por la lógica. Comprueba con `java -version`.

Todas las pruebas se ejecutan sin internet ni Gmail (siempre con el canal simulado) y sobre H2 en memoria.

```bash
./mvnw test             # ejecuta toda la suite
./mvnw verify           # suite + regla de cobertura de JaCoCo (80 % en servicios)
./mvnw test -Dtest=FlujoCompletoE2ETest   # solo la prueba de extremo a extremo
```

Si en Linux o macOS aparece `Permission denied`, el script perdió el permiso de ejecución: usa `sh mvnw verify` o `chmod +x mvnw`. El informe de cobertura queda en `target/site/jacoco/index.html`.

### Qué prueba cada nivel

| Nivel | Cómo | Qué comprueba | Qué no comprueba |
|---|---|---|---|
| Servicios | JUnit 5 + Mockito, sin Spring | Reglas de negocio (clasificar, plazo de 15 días hábiles, tomar, responder, escalar/delegar, notificaciones, permisos) | No toca base de datos ni web |
| Repositorios | `@DataJpaTest` sobre H2 | Consultas derivadas, búsqueda por filtros y persistencia | No prueba reglas de negocio ni vistas |
| Controladores | `@WebMvcTest` con `MockMvc` | Rutas, pantallas, validación de formularios y códigos 403/404 | No levanta la base de datos real; los servicios van simulados |
| Integración | `@SpringBootTest` | Autenticación, seguridad por rol y flujos completos | No usa navegador ni servicios externos |
| Aplicación | `@SpringBootTest` | Que el contexto de Spring Boot arranca | — |

La cobertura mínima se exige solo sobre `servicios`, donde vive la lógica de negocio.

### Prueba de extremo a extremo (`FlujoCompletoE2ETest`)

Levanta la aplicación completa (`@SpringBootTest` + `MockMvc`, login real, H2 en memoria propia y canal simulado) y recorre el sistema sin navegador ni internet. Son tres pruebas independientes:

1. **Ciclo de una PQRS:** un correo por `/simulador` crea el caso con propuesta de automatización → se filtra en la bandeja y llega la notificación → confirmar la automatización envía la respuesta y deja el caso en atención → el operador solicita escalar y el Admin acepta → el Admin crea otro operador y delega → cada operador solo ve lo suyo (404 a casos ajenos) → resolver con categoría y nota; un caso resuelto ya no admite respuestas.
2. **Autoprotección del Admin:** no puede cambiarse el rol ni bloquearse y siempre queda un Admin activo.
3. **Seguridad:** sin sesión todo lleva al login; un Operador recibe 403 en los módulos de Admin; una cuenta bloqueada no entra; los recursos estáticos del login (`/css`, `/js`, `/img`) se sirven sin sesión.

No cubre el envío real por Gmail (SMTP/IMAP): eso es la prueba manual M12 con una cuenta real.

### Integración continua

Cada Pull Request a `main` ejecuta `./mvnw verify` con JDK 21 mediante GitHub Actions (`.github/workflows/ci.yml`), así que la verificación y la cobertura se comprueban antes de fusionar.

## Datos de referencia y fuentes

- **Festivos (2026 y 2027):** [Ley 51 de 1983 (Ley Emiliani)](https://www.secretariasenado.gov.co/senado/basedoc/ley_0051_1983.html); [Ley 2578 de 2026 (festivo Virgen de Chiquinquirá)](https://dapre.presidencia.gov.co/normativa/normativa/LEY%20No.%202578%20DEL%2001%20DE%20JUNIO%20DE%202026.pdf); fechas contrastadas con [Hacé Cuentas](https://hacecuentas.com/feriados-colombia-2027) (CC-BY 4.0; el sitio también tiene la página de 2026).
- **Tipos de consulta:** "Tabla de clasificación de PQRS" entregada por Paula Mesa (Piel de Azúcar). Cuando la tabla ofrece dos opciones de automatización, se carga la más conservadora.
- **Fecha de verificación:** 22/11/2026.

## Alcance actual y funcionalidades pendientes

| Funcionalidad | Estado |
|---|---|
| Registro simulado de correos entrantes | Implementada |
| Clasificación automática del tipo de consulta en el simulador | Implementada (M4; cierra E5-08) |
| Corrección manual del tipo tras la clasificación | Implementada |
| Asignación de prioridad según el tipo de consulta | Implementada |
| Cálculo de plazos en días hábiles | Implementado |
| Bandeja con barra de filtros (búsqueda, categoría, prioridad, estado, automatización, responsable y orden) y paginación | Implementada (M16, M18) |
| Toma y autoasignación de casos | Implementada |
| Respuesta mediante canal simulado | Implementada |
| Adjuntos en la respuesta (JPG, PNG o PDF; máximo 5, validados por tipo y tamaño) | Implementada (CU-02-HU-02) |
| Respuesta sugerida desde la plantilla activa del tipo de consulta (texto y adjuntos) | Implementada (CU-02-HU-02) |
| Registro de acciones en bitácora | Implementado |
| Bitácora de cada cambio de estado (fecha, usuario, acción y cambio de estado) | Implementada (tomar, resolver, escalar y delegar) |
| Notas internas (solo equipo, no visibles para la persona cliente) | Implementadas: opcionales en cualquier momento y obligatorias al resolver y al escalar |
| Radicado y confirmación de recepción | Implementada |
| Lista de chequeo del protocolo crítico | Implementada |
| Clasificación automática por palabras clave (`ClasificacionService`) | Implementada y conectada al simulador y al lector de Gmail (M4) |
| Administración de plantillas de respuesta (solo Líder de Servicio) | Implementada (CU-05-HU-01) |
| Sugerencia de plantillas por tipo, categoría y palabras clave del correo | Implementada (M7, M7b) |
| Envío real mediante Gmail (`GmailCanal`, SMTP) | Implementada (M5), opcional por configuración |
| Lector de entrada por Gmail (IMAP, programado) | Implementada (M6, M6b, M14); se activa con las mismas credenciales de Gmail |
| Canal intercambiable por interfaces (simulado ↔ Gmail) | Implementada (M14): un bean por puerto según las credenciales; el simulador recorre el mismo camino que Gmail |
| Respuestas en el mismo hilo del correo del cliente | Implementada (M10c) |
| Escalar y delegar casos (solo Admin decide; el Operador solicita con motivo) | Implementada (M9, M19b) |
| Resolver casos desde la interfaz (categoría y nota interna obligatorias) | Implementada (E5-13) |
| Control optimista de concurrencia al tomar o modificar un caso | Implementada (M10a) |
| Administración de operadores desde la interfaz | Implementada (M8) |
| Estadísticas por operador | Implementada (M8b) |
| Visibilidad por rol en el detalle del caso (404 a casos ajenos) | Implementada (M10b) |
| Bandeja, búsqueda y filtros por rol | Implementada (M16, M18) |
| Notificaciones y automatización supervisada | Implementada (M19, M20, M22) |
| Solicitudes de escalar y delegar (Operador solicita, Admin decide) | Implementada (M19b, M22b) |
| Prueba de extremo a extremo automatizada | Implementada (M26, `FlujoCompletoE2ETest`) |
| Prueba de punta a punta con la cuenta Gmail real | Pendiente (M12, humana) |

### Limitaciones conocidas

- **Palabras clave de clasificación:** `ClasificacionService` clasifica por la columna `tipo_consulta.palabras_clave` (sin tildes ni mayúsculas, coincidencia por inicio de palabra) y deja el caso en "Por clasificar manualmente" si nada coincide. Las palabras clave de `data.sql` son provisionales y deben validarse con la dueña del negocio.
- **Gmail apagado por defecto:** sin credenciales la aplicación corre en modo simulado (`CanalSimulado` y `LectorCorreoSimulado`) y no se conecta a internet; con el usuario y la clave de aplicación pasa a modo Gmail (SMTP e IMAP) y el lector real se activa con esas mismas credenciales. Ver [Configuración de Gmail](#configuración-de-gmail).
- **Plantillas semilla:** `data.sql` ya no revierte las ediciones ni inactivaciones de las plantillas semilla (ids 1 a 4) al reiniciar (M3); una base nueva sigue cargando las cuatro.
- **Prueba con Gmail real:** falta solo la prueba manual de punta a punta con una cuenta Gmail real (M12): correo con adjunto que llega, caso clasificado, notificación y respuesta en el mismo hilo. Todo lo demás está cubierto por la prueba de extremo a extremo automatizada en modo simulado.

El estado de cada elemento comprometido en la Entrega 5 está en [docs/ENTREGA_5.md](docs/ENTREGA_5.md).

Las funcionalidades pendientes se encuentran identificadas en el backlog del proyecto y en [docs/PLAN_KIRO.md](docs/PLAN_KIRO.md).

## Configuración de Gmail

La integración con Gmail es **opcional y está apagada por defecto**. Sin credenciales, la aplicación arranca y funciona con el canal simulado (`CanalSimulado`) y no se conecta a ningún servicio externo. Gmail se activa solo cuando se configura la cuenta.

### Cambiar entre simulado y Gmail

El modo lo deciden **dos** propiedades: `apolo.gmail.usuario` y `apolo.gmail.clave-aplicacion`.

- **Con las dos llenas → modo Gmail:** `GmailCanal` responde por SMTP y `LectorCorreoGmail` recibe por IMAP. El simulador queda deshabilitado (redirige a la bandeja con "El simulador solo está disponible en modo simulado").
- **Con cualquiera vacía → modo simulado:** `CanalSimulado` registra los envíos en el log y el simulador (`/simulador`) alimenta la bandeja en memoria (`BuzonSimulado`), que `LectorCorreoSimulado` procesa por el mismo camino que Gmail.

Para pasar de un modo al otro basta con **pegar o borrar** esas dos propiedades (o las variables de entorno `APOLO_GMAIL_USUARIO` / `APOLO_GMAIL_CLAVE_APLICACION`) y reiniciar. En `application.properties` quedan comentadas para que el valor por defecto sea vacío y nunca se versionen credenciales; descoméntalas (mejor en `application-local.properties`, ignorado por Git) para activar Gmail. El resto del código no cambia: solo habla con los puertos `CanalMensajeria` y `LectorCorreo`.

### Credenciales por variables de entorno

Las credenciales nunca se guardan en el repositorio. Se pasan por dos variables de entorno:

```bash
export APOLO_GMAIL_USUARIO=tu-cuenta@gmail.com
export APOLO_GMAIL_CLAVE_APLICACION=clave-de-aplicacion-de-16-caracteres
```

- `APOLO_GMAIL_CLAVE_APLICACION` es una **contraseña de aplicación** de Gmail, no la contraseña normal de la cuenta. Generarla requiere tener activada la verificación en dos pasos (ver [Pasos humanos previos a Gmail](docs/PLAN_KIRO.md)).
- Spring Boot mapea estas variables a las propiedades `apolo.gmail.usuario` y `apolo.gmail.clave-aplicacion` por *relaxed binding* (`APOLO_GMAIL_USUARIO` → `apolo.gmail.usuario`). En `application.properties`, `spring.mail.username`/`password` se derivan de `apolo.gmail.*` para tener una sola fuente de las credenciales.
- Alternativa para desarrollo local: un archivo `src/main/resources/application-local.properties` (está en `.gitignore`, así que no se sube) con `apolo.gmail.usuario=...` y `apolo.gmail.clave-aplicacion=...`.

Los valores por defecto en `application.properties` quedan **vacíos** y los logs nunca imprimen la clave ni el cuerpo completo de un correo.

### Envío de respuestas (SMTP)

`GmailCanal` se activa cuando `apolo.gmail.usuario` **y** `apolo.gmail.clave-aplicacion` traen texto (modo Gmail); si falta cualquiera de las dos, se usa `CanalSimulado` (modo simulado). Nunca hay dos canales activos a la vez.

- Envía asunto, cuerpo y adjuntos (JPG, PNG o PDF cuya suma no supere `apolo.adjuntos.tamano-maximo.gmail`, 10 MB por defecto; el resto se ignora y se registra).
- Servidor SMTP `smtp.gmail.com:587` con STARTTLS (`spring.mail.host`/`spring.mail.port`).
- Las respuestas se envían con las cabeceras `In-Reply-To` y `References` tomadas del correo entrante, para que lleguen al **mismo hilo** de la persona cliente. En los casos creados por el simulador no hay hilo, así que esas cabeceras se omiten.

### Lector de entrada (IMAP)

En modo Gmail el lector real (`LectorCorreoGmail`) se activa con las **mismas** credenciales del envío; no hay un interruptor aparte. Una tarea programada (`RecepcionProgramadaService`, siempre activa) lee del puerto `LectorCorreo`: en modo Gmail del IMAP real y en modo simulado de la bandeja en memoria, así que el procesamiento es idéntico en los dos modos. En modo Gmail:

- Lee los correos **no leídos** de `imap.gmail.com:993` sobre SSL, carpeta `INBOX` (`apolo.gmail.lector.host`, `...puerto`, `...carpeta`).
- Revisa la bandeja cada `apolo.gmail.lector.intervalo-ms` milisegundos (60000 por defecto; el intervalo aplica también al modo simulado).
- Evita duplicados por el Message-ID del correo, guardado en `pqrs.id_externo` (UNIQUE).
- Recorta los cuerpos de más de 4000 caracteres (límite de `mensaje.cuerpo`) y deja constancia.
- Ignora los remitentes automáticos (acuses, boletines, `no-reply`/`noreply`, `MAILER-DAEMON`, la propia cuenta configurada) y los marca como leídos sin crear PQRS.
- Crea la PQRS con el mismo servicio de recepción que el simulador (clasifica, calcula el plazo y envía el acuse de recibo) y marca el correo como leído solo tras crearla, de modo que un fallo deja el correo sin leer para reintentarlo.

### Nombres de las propiedades

Para referencia (definidas en `src/main/resources/application.properties`):

| Propiedad | Para qué | Por defecto |
|---|---|---|
| `apolo.gmail.usuario` | Cuenta de Gmail; con la clave activa el modo Gmail (SMTP + IMAP) | vacío |
| `apolo.gmail.clave-aplicacion` | Contraseña de aplicación de Gmail; con el usuario activa el modo Gmail | vacío |
| `apolo.gmail.lector.intervalo-ms` | Intervalo entre lecturas de la bandeja (ambos modos) | `60000` |
| `apolo.gmail.lector.host` | Servidor IMAP | `imap.gmail.com` |
| `apolo.gmail.lector.puerto` | Puerto IMAP (SSL) | `993` |
| `apolo.gmail.lector.carpeta` | Carpeta a leer | `INBOX` |
| `apolo.adjuntos.tamano-maximo.gmail` | Tamaño máximo de los adjuntos por correo | `10MB` |

Nunca subas credenciales al repositorio ni las compartas en el chat. Para configuraciones locales, utiliza `application-local.properties` (excluido de Git).

## Qué sigue

Consultar [`docs/PLAN_KIRO.md`](docs/PLAN_KIRO.md) y el tablero del equipo: <https://github.com/users/Carolina1Cortes/projects/1/views/1>.

Lo único pendiente es la prueba manual de punta a punta con la cuenta Gmail real (correo con adjunto que llega, caso clasificado, notificación y respuesta en el mismo hilo), la etiqueta de versión y la entrega final (M12).

## Convenciones del equipo

Consultar [`CONVENCIONES.md`](CONVENCIONES.md).

## Declaración del uso de inteligencia artificial

El equipo usó inteligencia artificial como herramienta de apoyo en todo el proyecto, con dos usos diferenciados:

- **Claude (Anthropic):** andamiaje inicial del Sprint 1 (estructura de paquetes, `pom.xml`, entidades, repositorios, `schema.sql`, `data.sql`, primeras pruebas y borradores de documentación) y, en la entrega final, el **diseño de las pantallas** (CSS y plantillas, tareas M21 y M23).
- **Kiro (Amazon):** comportamiento y reglas de negocio de la entrega final guiado por `docs/PLAN_KIRO.md` (clasificación, canal intercambiable simulado/Gmail, notificaciones y automatización supervisada, solicitudes de escalar y delegar, filtros y bandeja por rol, y la prueba de extremo a extremo), entregando cada tarea en su propio Pull Request.

Todo el código, las pruebas y los datos generados con IA fueron revisados, ejecutados y ajustados por el equipo, que responde por el resultado.
 
