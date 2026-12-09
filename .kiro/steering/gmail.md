---
inclusion: fileMatch
fileMatchPattern: "**/integracion/**"
---
# Reglas para la integración con Gmail

- Hay dos puertos de mensajería y cada uno tiene una implementación real (Gmail) y una simulada:
  - Salida: `CanalMensajeria` (`enviar(Mensaje, List<Adjunto>)`), implementado por `GmailCanal` (SMTP) y `CanalSimulado`.
  - Entrada: `LectorCorreo`, implementado por el lector real (IMAP) y el lector simulado.
- Siempre hay **exactamente uno activo de cada par** (o ambos reales o ambos simulados). Los beans reales de Gmail se activan únicamente cuando `apolo.gmail.usuario` y `apolo.gmail.clave` están configurados juntos; en caso contrario se activan las implementaciones simuladas. Nunca coexisten dos beans del mismo puerto.
- Sin credenciales la aplicación arranca y funciona con los canales simulados.
- Dependencia permitida: `spring-boot-starter-mail` (sin fijar versión).
- La entrada de correos por IMAP es programada (`@Scheduled`, intervalo configurable en `application.properties`). Evita duplicados con el Message-ID guardado en `pqrs.id_externo` (UNIQUE). Reutiliza el mismo servicio de recepción que el simulador para clasificar, calcular el plazo y enviar el acuse de recibo.
- El cuerpo de `mensaje.cuerpo` admite 4000 caracteres: recortar los más largos y dejar constancia.
- Adjuntos: solo JPG, PNG y PDF dentro del máximo por canal (`apolo.adjuntos.tamano-maximo.gmail`); el resto se ignora y se registra en el log.
- Los logs nunca imprimen la clave ni el cuerpo completo de un correo.
- Las pruebas usan mocks de `JavaMailSender`/`Session`; ninguna abre una conexión real.
