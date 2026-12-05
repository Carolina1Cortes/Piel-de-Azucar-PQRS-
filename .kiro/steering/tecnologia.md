---
inclusion: always
---
# Stack y comandos

- **Java 21**, **Spring Boot 3.3.5** (Web, Thymeleaf, Data JPA, Validation, Security), **H2 en archivo** (`./data/apolo`), Maven Wrapper (`./mvnw`).
- Pruebas: **JUnit 5 + AssertJ + Mockito**; `spring-security-test` para seguridad. JaCoCo exige **80 % de cobertura de líneas en el paquete `servicios`**.
- Hibernate con `ddl-auto=none`: el esquema solo lo manda `src/main/resources/schema.sql`.
- Vistas Thymeleaf en `src/main/resources/templates`, estilos en `static/css/apolo.css` (reutilizar las clases existentes; no agregar frameworks de CSS ni JS; se permite JavaScript propio y mínimo en `static/js/` y SVG en línea).

## Comandos
- Todo cambio debe terminar con `./mvnw verify` en verde (si falla por permisos: `sh mvnw verify`).
- Ejecutar: `./mvnw spring-boot:run` (puerto 8080).
- Usuarios de prueba: ver README (solo desarrollo).

## Dependencias nuevas
Solo se agrega una dependencia si la tarea del plan la nombra. Usar la versión que administra el parent de Spring Boot (sin fijar versión) y avisar en el PR.

## JDK 21 obligatorio
Antes de compilar o probar ejecuta `java -version`. Si no es 21 (por ejemplo, 25), las pruebas con Mockito fallan por el entorno, no por el código: instala JDK 21 y repite. No modifiques pruebas ni dependencias por ese error.
