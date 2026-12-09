---
inclusion: always
---
# Git y Pull Requests

- Rama principal `main`: siempre compila y pasa pruebas. **Nunca** se hace push directo ni se fusiona uno mismo.
- Una rama por tarea, desde `main` actualizado: `feature/<id>-<resumen-corto>` (por ejemplo `feature/M4-clasificacion-simulador`); `docs/...` o `fix/...` si aplica. Si existe un issue, usar su número.
- Commits pequeños, en español, presente e imperativo: `Agrega repositorio de festivos`, `Corrige cálculo de fecha límite`.
- Un PR por tarea del plan. Título: `[M4] CU-01-HU-02 Clasifica automáticamente al recibir el correo`.
- Cuerpo del PR (siempre): qué hace y por qué; historia y tarea (`docs/PLAN_KIRO.md`); archivos con candado que toca (ver `limites-y-seguridad.md`); **cambios de `schema.sql`** (sí/no y cuáles); resultado de `./mvnw verify`; decisiones y supuestos; preguntas abiertas para el equipo.
- Todo PR necesita una revisión de una persona del equipo. Kiro no aprueba ni fusiona PRs.
