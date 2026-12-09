---
inclusion: fileMatch
fileMatchPattern: "src/test/**"
---
# Cómo se escriben las pruebas

- Nombre de la prueba en español describiendo el comportamiento: `rechazaElEnvioSiElCasoCriticoNoSeHaTomado`.
- **Servicios:** Mockito sin Spring (`@ExtendWith(MockitoExtension.class)`, `@Mock`, constructor en `@BeforeEach`), AssertJ (`assertThat`, `assertThatThrownBy`). Modelo: `PlantillaServiceTest`.
- **Repositorios:** `@DataJpaTest` sobre el esquema de H2 (`RepositoriosTest`).
- **Controladores:** `@WebMvcTest` (`CasoControllerTest`, `PlantillaControllerTest`) con `spring-security-test`.
- **Integración/seguridad:** `SeguridadIntegracionTest`, `FlujoCasoCriticoIntegracionTest`.
- Cada regla de negocio nueva lleva prueba unitaria, incluido el caso de error. Cubrir las ramas, no solo el camino feliz.
- Sin internet, sin Gmail real, sin `Thread.sleep`; el tiempo se controla con el `Clock`.
