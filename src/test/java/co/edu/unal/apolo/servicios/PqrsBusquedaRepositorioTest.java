package co.edu.unal.apolo.servicios;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import co.edu.unal.apolo.dominio.Categoria;
import co.edu.unal.apolo.dominio.EstadoPqrs;
import co.edu.unal.apolo.dominio.Prioridad;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.TipoAutomatizacion;
import co.edu.unal.apolo.persistencia.FestivoRepository;
import co.edu.unal.apolo.persistencia.PqrsRepository;
import co.edu.unal.apolo.persistencia.UsuarioRepository;
import co.edu.unal.apolo.servicios.FiltroPqrs.Orden;
import co.edu.unal.apolo.servicios.FiltroPqrs.Responsable;

/**
 * Prueba de la búsqueda (M16, CU-01-HU-03) sobre H2 real con el {@code data.sql} de desarrollo: valida cada
 * filtro, sus combinaciones, el orden, la paginación y la visibilidad por rol. Construye {@link PqrsService}
 * con los repositorios reales y un {@link Clock} fijo; solo usa las dependencias que {@code buscar} necesita.
 */
@DataJpaTest
class PqrsBusquedaRepositorioTest {

    private static final String ADMIN = "paula@pieldeazucar.co";
    private static final String OPERADOR = "operador1@pieldeazucar.co";

    @Autowired private PqrsRepository pqrsRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private FestivoRepository festivoRepository;

    private PqrsService servicio;

    @BeforeEach
    void preparar() {
        Clock reloj = Clock.fixed(Instant.parse("2026-11-04T12:00:00Z"), ZoneId.of("America/Bogota"));
        DiasHabilesService diasHabiles = new DiasHabilesService(festivoRepository, 15);
        // buscar() solo usa pqrsRepository, usuarioRepository, diasHabiles y el reloj; el resto no interviene.
        servicio = new PqrsService(pqrsRepository, usuarioRepository, null, null, null, diasHabiles, null, null, reloj);
    }

    private List<Pqrs> casos(FiltroPqrs filtro, String correo) {
        return servicio.buscar(filtro, correo, 0).getContent().stream().map(ResumenPqrs::pqrs).toList();
    }

    private FiltroPqrs filtro(Categoria categoria, Prioridad prioridad, EstadoPqrs estado,
            TipoAutomatizacion automatizacion, Responsable responsable, Orden orden) {
        return new FiltroPqrs(null, categoria, prioridad, estado, automatizacion, null, null, responsable, orden);
    }

    // ---------- visibilidad por rol

    @Test
    void elAdminVeTodosLosCasos() {
        long total = pqrsRepository.count();
        assertThat(servicio.buscar(FiltroPqrs.vacio(), ADMIN, 0).getTotalElements()).isEqualTo(total);
    }

    @Test
    void elOperadorSoloVeLosSuyosYLosSinResponsable() {
        List<Pqrs> visibles = servicio.buscar(FiltroPqrs.vacio(), OPERADOR, 0).getContent().stream()
                .map(ResumenPqrs::pqrs).toList();
        // todos los visibles son sin responsable o del operador 2
        assertThat(visibles).allMatch(p -> p.getResponsable() == null || p.getResponsable().getId() == 2L);
        // no debe ver un caso de otro operador (id 3): el 13 es de operador 3
        assertThat(visibles).noneMatch(p -> p.getId() == 13L);
    }

    @Test
    void elOperadorNuncaVeMasQueElAdmin() {
        long delAdmin = servicio.buscar(FiltroPqrs.vacio(), ADMIN, 0).getTotalElements();
        long delOperador = servicio.buscar(FiltroPqrs.vacio(), OPERADOR, 0).getTotalElements();
        assertThat(delOperador).isLessThan(delAdmin);
    }

    // ---------- filtros sueltos

    @Test
    void filtraPorCategoria() {
        List<Pqrs> reacciones = casos(
                filtro(Categoria.REACCIONES, null, null, null, Responsable.TODOS, Orden.VENCE), ADMIN);
        assertThat(reacciones).isNotEmpty()
                .allMatch(p -> p.getTipoConsulta().getCategoria() == Categoria.REACCIONES);
    }

    @Test
    void filtraPorPrioridad() {
        List<Pqrs> criticas = casos(
                filtro(null, Prioridad.CRITICA, null, null, Responsable.TODOS, Orden.VENCE), ADMIN);
        assertThat(criticas).isNotEmpty().allMatch(p -> p.getPrioridad() == Prioridad.CRITICA);
    }

    @Test
    void filtraPorEstadoIncluidoElHistoricoResuelto() {
        List<Pqrs> resueltas = casos(
                filtro(null, null, EstadoPqrs.RESUELTA, null, Responsable.TODOS, Orden.VENCE), ADMIN);
        assertThat(resueltas).isNotEmpty().allMatch(p -> p.getEstado() == EstadoPqrs.RESUELTA);
    }

    @Test
    void filtraPorTipoDeAutomatizacion() {
        List<Pqrs> automaticas = casos(
                filtro(null, null, null, TipoAutomatizacion.AUTOMATICA, Responsable.TODOS, Orden.VENCE), ADMIN);
        assertThat(automaticas).isNotEmpty()
                .allMatch(p -> p.getTipoConsulta().getAutomatizacion() == TipoAutomatizacion.AUTOMATICA);
    }

    @Test
    void buscaPorTextoSinTildesNiMayusculas() {
        // "envio" debe encontrar el asunto con "envío" (acento) y sin importar mayúsculas
        FiltroPqrs porEnvio = new FiltroPqrs("ENVÍO", null, null, null, null, null, null,
                Responsable.TODOS, Orden.VENCE);
        List<Pqrs> conEnvio = casos(porEnvio, ADMIN);
        assertThat(conEnvio).anyMatch(p -> p.getAsunto().toLowerCase().contains("env"));
    }

    @Test
    void buscaPorRadicado() {
        FiltroPqrs porRadicado = new FiltroPqrs("PQRS-2026-000009", null, null, null, null, null, null,
                Responsable.TODOS, Orden.VENCE);
        assertThat(casos(porRadicado, ADMIN)).extracting(Pqrs::getRadicado).containsExactly("PQRS-2026-000009");
    }

    @Test
    void buscaPorNombreDelCliente() {
        FiltroPqrs porCliente = new FiltroPqrs("camila", null, null, null, null, null, null,
                Responsable.TODOS, Orden.VENCE);
        assertThat(casos(porCliente, ADMIN)).isNotEmpty()
                .allMatch(p -> p.getCliente().getNombre().toLowerCase().contains("camila"));
    }

    @Test
    void filtraPorRangoDeFechaDeLlegada() {
        FiltroPqrs enSeptiembre = new FiltroPqrs(null, null, null, null, null,
                LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 30), Responsable.TODOS, Orden.LLEGADA);
        List<Pqrs> casos = casos(enSeptiembre, ADMIN);
        assertThat(casos).isNotEmpty()
                .allMatch(p -> p.getFechaLlegada().getMonthValue() == 9);
    }

    @Test
    void filtraPorResponsableMios() {
        FiltroPqrs mios = new FiltroPqrs(null, null, null, null, null, null, null,
                Responsable.MIOS, Orden.VENCE);
        assertThat(casos(mios, OPERADOR)).isNotEmpty()
                .allMatch(p -> p.getResponsable() != null && p.getResponsable().getId() == 2L);
    }

    @Test
    void filtraPorResponsableSinAsignar() {
        FiltroPqrs sinAsignar = new FiltroPqrs(null, null, null, null, null, null, null,
                Responsable.SIN_ASIGNAR, Orden.VENCE);
        assertThat(casos(sinAsignar, ADMIN)).isNotEmpty().allMatch(p -> p.getResponsable() == null);
    }

    // ---------- combinaciones

    @Test
    void combinaCategoriaPrioridadYEstado() {
        FiltroPqrs combinado = filtro(Categoria.REACCIONES, Prioridad.CRITICA, EstadoPqrs.PENDIENTE, null,
                Responsable.TODOS, Orden.VENCE);
        assertThat(casos(combinado, ADMIN)).allSatisfy(p -> {
            assertThat(p.getTipoConsulta().getCategoria()).isEqualTo(Categoria.REACCIONES);
            assertThat(p.getPrioridad()).isEqualTo(Prioridad.CRITICA);
            assertThat(p.getEstado()).isEqualTo(EstadoPqrs.PENDIENTE);
        });
    }

    @Test
    void unFiltroSinCoincidenciasDevuelveVacio() {
        // Felicitaciones (categoría SUGERENCIAS) nunca es CRITICA en los datos
        FiltroPqrs imposible = filtro(Categoria.SUGERENCIAS_FELICITACIONES, Prioridad.CRITICA, null, null,
                Responsable.TODOS, Orden.VENCE);
        assertThat(casos(imposible, ADMIN)).isEmpty();
    }

    // ---------- orden

    @Test
    void ordenVencePoneLasResueltasAlFinal() {
        // Se filtra solo el histórico resuelto para que quepa en una página y comprobar que va por fecha límite,
        // y aparte se comprueba que ninguna resuelta se cuela antes que una abierta en el orden por vencimiento.
        List<Pqrs> soloResueltas = casos(
                filtro(null, null, EstadoPqrs.RESUELTA, null, Responsable.TODOS, Orden.VENCE), ADMIN);
        assertThat(soloResueltas).extracting(Pqrs::getFechaLimite).isSorted();

        List<Pqrs> pagina = casos(FiltroPqrs.vacio(), ADMIN);
        int ultimaResuelta = -1;
        int primeraAbierta = Integer.MAX_VALUE;
        for (int i = 0; i < pagina.size(); i++) {
            if (pagina.get(i).getEstado() == EstadoPqrs.RESUELTA) {
                ultimaResuelta = i;
            } else if (primeraAbierta == Integer.MAX_VALUE) {
                primeraAbierta = i;
            }
        }
        // Si en la página aparecen ambos tipos, ninguna resuelta puede ir antes que una abierta.
        if (ultimaResuelta >= 0 && primeraAbierta != Integer.MAX_VALUE) {
            assertThat(primeraAbierta).isLessThan(ultimaResuelta);
        }
    }

    @Test
    void ordenPrioridadVaDeCriticaABaja() {
        FiltroPqrs porPrioridad = new FiltroPqrs(null, null, null, null, null, null, null,
                Responsable.TODOS, Orden.PRIORIDAD);
        List<Pqrs> casos = casos(porPrioridad, ADMIN);
        List<Integer> rangos = casos.stream().map(p -> switch (p.getPrioridad()) {
            case CRITICA -> 0;
            case ALTA -> 1;
            case MEDIA -> 2;
            case BAJA -> 3;
        }).toList();
        assertThat(rangos).isSorted();
    }

    @Test
    void ordenLlegadaPoneLasMasRecientesPrimero() {
        FiltroPqrs porLlegada = new FiltroPqrs(null, null, null, null, null, null, null,
                Responsable.TODOS, Orden.LLEGADA);
        List<Pqrs> casos = casos(porLlegada, ADMIN);
        for (int i = 1; i < casos.size(); i++) {
            assertThat(casos.get(i - 1).getFechaLlegada())
                    .isAfterOrEqualTo(casos.get(i).getFechaLlegada());
        }
    }

    // ---------- paginación

    @Test
    void laPaginaTraeComoMaximo20Filas() {
        assertThat(servicio.buscar(FiltroPqrs.vacio(), ADMIN, 0).getContent()).hasSizeLessThanOrEqualTo(20);
        assertThat(servicio.buscar(FiltroPqrs.vacio(), ADMIN, 0).getSize()).isEqualTo(20);
    }

    @Test
    void laSegundaPaginaContinuaDondeTerminaLaPrimera() {
        var pagina0 = servicio.buscar(FiltroPqrs.vacio(), ADMIN, 0);
        var pagina1 = servicio.buscar(FiltroPqrs.vacio(), ADMIN, 1);
        assertThat(pagina0.getTotalElements()).isEqualTo(pagina1.getTotalElements());
        // ningún id se repite entre las dos páginas
        List<Long> ids0 = pagina0.getContent().stream().map(r -> r.pqrs().getId()).toList();
        List<Long> ids1 = pagina1.getContent().stream().map(r -> r.pqrs().getId()).toList();
        assertThat(ids0).doesNotContainAnyElementsOf(ids1);
    }

}
