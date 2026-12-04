---
inclusion: always
---
# Límites: lo que Kiro NO debe hacer

## Seguridad
- Nunca escribir, pedir ni subir contraseñas, claves de aplicación de Gmail, correos reales de clientes ni la carpeta `data/`. Las credenciales llegan por variables de entorno (`APOLO_GMAIL_USUARIO`, `APOLO_GMAIL_CLAVE_APLICACION`) o `application-local.properties` (ignorado por Git). Los valores por defecto en `application.properties` quedan **vacíos**.
- Ninguna prueba puede depender de internet ni de Gmail: se usa `CanalSimulado` o mocks.
- No agregar usuarios con contraseñas reales ni cambiar las credenciales de desarrollo del README.
- Los formularios que modifican datos mantienen la protección CSRF; no se abren rutas públicas nuevas.

## Archivos con candado (solo una tarea los toca a la vez; el plan ya garantiza el orden)
`schema.sql`, `data.sql`, `pom.xml`, `application.properties`, `PqrsService`, `CasoController`, `caso.html`, `README.md`.
- Tocarlos solo si la tarea del plan lo permite en su columna "Archivos".
- `schema.sql`: solo agregar (`CREATE ... IF NOT EXISTS`, `ALTER ... ADD COLUMN IF NOT EXISTS`); no borrar ni renombrar columnas; avisar en el PR.

## Alcance
- Hacer **solo** la tarea asignada. No refactorizar por gusto, no renombrar clases, no cambiar decisiones de negocio, no "mejorar" lo que no se pidió.
- No bajar la cobertura de `servicios` por debajo del 80 %: no borrar ni debilitar pruebas para que pasen.
- Si algo es ambiguo, contradice una decisión de negocio o requiere un dato que no está en el repositorio: **no inventar**. Abrir el PR como borrador (draft) con la sección "Preguntas abiertas" y detenerse.
