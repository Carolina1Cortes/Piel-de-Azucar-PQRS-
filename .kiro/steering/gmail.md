---
inclusion: fileMatch
fileMatchPattern: "**/integracion/**"
---
# Reglas para la integración con Gmail

- El puerto es `CanalMensajeria` (`enviar(Mensaje, List<Adjunto>)`). `GmailCanal` lo implementa por SMTP; `CanalSimulado` se conserva. Solo uno está activo: `GmailCanal` con `@ConditionalOnProperty` sobre `apolo.gmail.usuario` (no vacío) y `CanalSimulado` en el caso contrario. Nunca dos beans del mismo puerto a la vez.
- Sin credenciales la aplicación arranca y funciona con el canal simulado.
- Dependencia permitida: `spring-boot-starter-mail` (sin fijar versión).
- La entrada de correos usa IMAP, es programada (`@Scheduled`, intervalo configurable en `application.properties`) y se puede apagar. Evita duplicados con el Message-ID guardado en `pqrs.id_externo` (UNIQUE). Reutiliza el mismo servicio de recepción que el simulador para clasificar, calcular el plazo y enviar el acuse de recibo.
- El cuerpo de `mensaje.cuerpo` admite 4000 caracteres: recortar los más largos y dejar constancia.
- Adjuntos: solo JPG, PNG y PDF dentro del máximo por canal (`apolo.adjuntos.tamano-maximo.gmail`); el resto se ignora y se registra en el log.
- Los logs nunca imprimen la clave ni el cuerpo completo de un correo.
- Las pruebas usan mocks de `JavaMailSender`/`Session`; ninguna abre una conexión real.
