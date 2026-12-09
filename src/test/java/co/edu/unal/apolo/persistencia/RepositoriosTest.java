package co.edu.unal.apolo.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import co.edu.unal.apolo.dominio.Adjunto;
import co.edu.unal.apolo.dominio.Canal;
import co.edu.unal.apolo.dominio.Categoria;
import co.edu.unal.apolo.dominio.EstadoPqrs;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.Prioridad;
import co.edu.unal.apolo.dominio.RegistroBitacora;
import co.edu.unal.apolo.dominio.Rol;
import co.edu.unal.apolo.dominio.TipoAccion;
import co.edu.unal.apolo.dominio.TipoAutomatizacion;

/**
 * Pruebas de la capa de acceso a datos sobre el esquema real (schema.sql + data.sql en H2 en memoria).
 * No necesitan internet.
 */
@DataJpaTest
class RepositoriosTest {

    @Autowired private PqrsRepository pqrsRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private TipoConsultaRepository tipoConsultaRepository;
    @Autowired private PlantillaRespuestaRepository plantillaRepository;
    @Autowired private MensajeRepository mensajeRepository;
    @Autowired private AdjuntoRepository adjuntoRepository;
    @Autowired private BitacoraRepository bitacoraRepository;
    @Autowired private FestivoRepository festivoRepository;

    // ---------- datos de prueba cargados

    @Test
    void losDatosDePruebaSeCargan() {
        assertThat(clienteRepository.count()).isGreaterThanOrEqualTo(5);
        assertThat(usuarioRepository.count()).isEqualTo(3);
        assertThat(tipoConsultaRepository.count()).isGreaterThanOrEqualTo(8);
        assertThat(pqrsRepository.count()).isGreaterThanOrEqualTo(8);
    }

    @Test
    void hayUnAdminYDosOperadores() {
        assertThat(usuarioRepository.findByRol(Rol.ADMIN)).hasSize(1);
        assertThat(usuarioRepository.findByRol(Rol.OPERADOR)).hasSize(2);
        assertThat(usuarioRepository.findByCorreo("paula@pieldeazucar.co")).isPresent();
    }

    @Test
    void unOperadorDePruebaEstaBloqueadoYElOtroNo() {
        assertThat(usuarioRepository.findByCorreo("operador1@pieldeazucar.co").orElseThrow().isBloqueado()).isFalse();
        assertThat(usuarioRepository.findByCorreo("operador2@pieldeazucar.co").orElseThrow().isBloqueado()).isTrue();
    }

    @Test
    void elCatalogoCubreLasOchoCategorias() {
        for (Categoria categoria : Categoria.values()) {
            assertThat(tipoConsultaRepository.findByCategoria(categoria))
                    .as("tipos de consulta de %s", categoria).isNotEmpty();
        }
    }

    @Test
    void elCatalogoTieneLos36TiposDeLaTablaOficialYElDePorClasificar() {
        assertThat(tipoConsultaRepository.count()).isEqualTo(37);
        assertThat(tipoConsultaRepository.findAll())
                .filteredOn(tipo -> tipo.getCategoria() != Categoria.POR_CLASIFICAR)
                .hasSize(36);
        tipoConsultaRepository.findAll().forEach(tipo -> {
            assertThat(tipo.getCategoria()).isNotNull();
            assertThat(tipo.getPrioridadPorDefecto()).isNotNull();
            assertThat(tipo.getAutomatizacion()).isNotNull();
        });
    }

    @Test
    void soloLasReaccionesSonCriticas() {
        assertThat(tipoConsultaRepository.findAll())
                .filteredOn(tipo -> tipo.getPrioridadPorDefecto() == Prioridad.CRITICA)
                .allMatch(tipo -> tipo.getCategoria() == Categoria.REACCIONES)
                .extracting(tipo -> tipo.getId())
                .containsExactlyInAnyOrder(16L, 17L, 18L, 19L);
    }

    @Test
    void lasReaccionesSonCriticasYDeAtencionHumana() {
        tipoConsultaRepository.findByCategoria(Categoria.REACCIONES).forEach(tipo -> {
            assertThat(tipo.getPrioridadPorDefecto()).isEqualTo(Prioridad.CRITICA);
            assertThat(tipo.getAutomatizacion()).isEqualTo(TipoAutomatizacion.ATENCION_HUMANA);
        });
    }

    // ---------- consultas de PQRS

    @Test
    void buscaPqrsPorIdExterno() {
        assertThat(pqrsRepository.findByIdExterno("gmail-msg-002")).isPresent();
        assertThat(pqrsRepository.existsByIdExterno("gmail-msg-002")).isTrue();
        assertThat(pqrsRepository.existsByIdExterno("no-existe")).isFalse();
    }

    @Test
    void losCasosDePruebaTienenRadicadoUnico() {
        List<String> radicados = pqrsRepository.findAllById(List.of(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L)).stream()
                .map(Pqrs::getRadicado)
                .toList();
        assertThat(radicados).hasSize(8).doesNotContainNull().doesNotHaveDuplicates();
    }

    @Test
    void filtraPorEstadoYPrioridad() {
        // Resueltas: 3 y 6 (iniciales) más el histórico 25..30 que agregó M16.
        assertThat(pqrsRepository.findByEstado(EstadoPqrs.RESUELTA)).hasSize(8);
        assertThat(pqrsRepository.findByPrioridad(Prioridad.CRITICA))
                .extracting(Pqrs::getIdExterno)
                .containsExactlyInAnyOrder("gmail-msg-002", "gmail-msg-014", "gmail-msg-015");
    }

    @Test
    void encuentraLasPqrsVencidasSinContarLasResueltas() {
        List<Pqrs> vencidas = pqrsRepository
                .findByEstadoNotAndFechaLimiteBefore(EstadoPqrs.RESUELTA, LocalDate.of(2026, 10, 26));

        assertThat(vencidas).extracting(Pqrs::getIdExterno).containsExactly("gmail-msg-007");
    }

    @Test
    void listaConDetalleOrdenadaPorFechaLimite() {
        List<Pqrs> todas = pqrsRepository.findAllConDetalle();

        assertThat(todas).hasSizeGreaterThanOrEqualTo(8);
        // La fecha límite más temprana es la del histórico gmail-msg-025 (2026-10-09) que agregó M16.
        assertThat(todas.get(0).getIdExterno()).isEqualTo("gmail-msg-025");
        assertThat(todas).extracting(Pqrs::getFechaLimite).isSorted();
        assertThat(todas.get(0).getCliente().getNombre()).isNotBlank();
    }

    @Test
    void cargaUnaPqrsConSuDetalleParaLaVista() {
        Pqrs critica = pqrsRepository.findByIdConDetalle(2L).orElseThrow();
        assertThat(critica.getCliente().getNombre()).isEqualTo("Valentina Ortiz");
        assertThat(critica.getTipoConsulta().getCategoria()).isEqualTo(Categoria.REACCIONES);
        assertThat(critica.getResponsable()).isNull();
        assertThat(pqrsRepository.findByIdConDetalle(999L)).isEmpty();
    }

    @Test
    void listaSoloLasCriticasConDetalle() {
        List<Pqrs> criticas = pqrsRepository.findByPrioridadConDetalle(Prioridad.CRITICA);
        // Ordenadas por fecha límite: 002 (2026-11-09), luego 014 y 015 (ambas 2026-11-16, desempate por id).
        assertThat(criticas).extracting(Pqrs::getIdExterno)
                .containsExactly("gmail-msg-002", "gmail-msg-014", "gmail-msg-015");
        assertThat(criticas.get(0).getCliente().getNombre()).isNotBlank();
    }

    @Test
    void filtraPorResponsable() {
        Long operadorId = usuarioRepository.findByCorreo("operador1@pieldeazucar.co").orElseThrow().getId();

        // operador1 (id 2) atiende: 4,5,7,8 (iniciales) más 11,14,19,20,27,29,30 (M16) = 11.
        assertThat(pqrsRepository.findByResponsableId(operadorId)).hasSize(11);
    }

    @Test
    void unOperadorConCasosSoloVeLosSuyosMasLosSinResponsable() {
        Long operador1 = usuarioRepository.findByCorreo("operador1@pieldeazucar.co").orElseThrow().getId();

        List<Pqrs> visibles = pqrsRepository.findVisiblesParaOperadorConDetalle(operador1);

        // 15 sin responsable + 11 de operador1 = 26 (ver reparto de responsables en data.sql tras M16).
        assertThat(visibles).hasSize(26);
        assertThat(visibles).allMatch(p -> p.getResponsable() == null || p.getResponsable().getId().equals(operador1));
        assertThat(visibles).extracting(Pqrs::getFechaLimite).isSorted();
        assertThat(visibles.get(0).getCliente().getNombre()).isNotBlank();
        assertThat(visibles.get(0).getTipoConsulta().getCategoria()).isNotNull();
    }

    @Test
    void unSegundoOperadorVeLosSuyosMasLosSinResponsable() {
        Long operador2 = usuarioRepository.findByCorreo("operador2@pieldeazucar.co").orElseThrow().getId();

        List<Pqrs> visibles = pqrsRepository.findVisiblesParaOperadorConDetalle(operador2);

        // operador2 (id 3) atiende 13,16,21,28 (M16) y ve además los 15 sin responsable = 19.
        assertThat(visibles).hasSize(19);
        assertThat(visibles).allMatch(p -> p.getResponsable() == null || p.getResponsable().getId().equals(operador2));
        assertThat(visibles).extracting(Pqrs::getFechaLimite).isSorted();
    }

    @Test
    void laBandejaCriticaDeUnOperadorSoloTraeLaCriticaSinAsignar() {
        Long operador1 = usuarioRepository.findByCorreo("operador1@pieldeazucar.co").orElseThrow().getId();
        Long operador2 = usuarioRepository.findByCorreo("operador2@pieldeazucar.co").orElseThrow().getId();

        // Críticas: 002 (sin asignar), 014 (de operador1), 015 (sin asignar). Ordenadas por fecha límite.
        assertThat(pqrsRepository.findVisiblesParaOperadorPorPrioridadConDetalle(operador1, Prioridad.CRITICA))
                .extracting(Pqrs::getIdExterno).containsExactly("gmail-msg-002", "gmail-msg-014", "gmail-msg-015");
        // operador2 no atiende la 014, así que solo ve las dos críticas sin asignar.
        assertThat(pqrsRepository.findVisiblesParaOperadorPorPrioridadConDetalle(operador2, Prioridad.CRITICA))
                .extracting(Pqrs::getIdExterno).containsExactly("gmail-msg-002", "gmail-msg-015");
    }

    // ---------- mensajes, adjuntos, bitácora, festivos, plantillas

    @Test
    void recuperaLaConversacionEnOrden() {
        Long pqrsId = pqrsRepository.findByIdExterno("gmail-msg-003").orElseThrow().getId();

        assertThat(mensajeRepository.findByPqrsIdOrderByFechaAsc(pqrsId))
                .extracting(m -> m.getDireccion().name()).containsExactly("ENTRANTE", "SALIENTE");
    }

    @Test
    void recuperaLaBitacoraDeUnCaso() {
        Long pqrsId = pqrsRepository.findByIdExterno("gmail-msg-005").orElseThrow().getId();

        assertThat(bitacoraRepository.findByPqrsIdOrderByFechaAsc(pqrsId))
                .extracting(r -> r.getAccion().name()).containsExactly("CASO_TOMADO", "ESCALADA");
    }

    @Test
    void guardaUnaNotaInternaEnLaBitacoraConLaAccionNotaInterna() {
        Pqrs pqrs = pqrsRepository.findByIdExterno("gmail-msg-005").orElseThrow();
        RegistroBitacora registro = new RegistroBitacora();
        registro.setFecha(LocalDateTime.of(2026, 11, 23, 10, 0));
        registro.setAccion(TipoAccion.NOTA_INTERNA);
        registro.setNotasInternas("Confirmar el lote con bodega.");
        registro.setPqrs(pqrs);
        registro.setUsuario(usuarioRepository.findByCorreo("operador1@pieldeazucar.co").orElseThrow());

        bitacoraRepository.saveAndFlush(registro);

        assertThat(bitacoraRepository.findByPqrsIdAndAccionOrderByFechaAsc(pqrs.getId(), TipoAccion.NOTA_INTERNA))
                .extracting(RegistroBitacora::getNotasInternas).containsExactly("Confirmar el lote con bodega.");
    }

    @Test
    void recuperaAdjuntosDeMensajesYDePlantillas() {
        Long pqrsId = pqrsRepository.findByIdExterno("gmail-msg-002").orElseThrow().getId();
        Long mensajeId = mensajeRepository.findByPqrsIdOrderByFechaAsc(pqrsId).get(0).getId();

        assertThat(adjuntoRepository.findByMensajeId(mensajeId)).hasSize(1);
        assertThat(adjuntoRepository.findByPlantillaId(2L)).hasSize(1);
    }

    @Test
    void recuperaLosAdjuntosDeTodosLosMensajesDeUnCaso() {
        Long pqrsId = pqrsRepository.findByIdExterno("gmail-msg-002").orElseThrow().getId();

        assertThat(adjuntoRepository.findByMensajePqrsId(pqrsId))
                .extracting(Adjunto::getNombreArchivo)
                .containsExactly("foto_enrojecimiento.jpg");
    }

    @Test
    void conoceLosFestivosDeColombia() {
        assertThat(festivoRepository.existsById(LocalDate.of(2026, 12, 25))).isTrue();
        assertThat(festivoRepository.findByFechaBetweenOrderByFecha(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 11, 30)))
                .extracting(f -> f.getFecha().toString())
                .containsExactly("2026-10-12", "2026-11-02", "2026-11-16");
        assertThat(festivoRepository.findByFechaBetweenOrderByFecha(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)))
                .hasSize(19);
        assertThat(festivoRepository.findByFechaBetweenOrderByFecha(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 12, 31)))
                .hasSize(19);
        assertThat(festivoRepository.existsById(LocalDate.of(2026, 7, 13))).isTrue();
        assertThat(festivoRepository.existsById(LocalDate.of(2027, 7, 12))).isTrue();
    }

    @Test
    void listaSoloPlantillasActivas() {
        assertThat(plantillaRepository.findByActivaTrue()).hasSize(4);
        assertThat(plantillaRepository.findByTipoConsultaId(11L)).hasSize(1);
    }

    // ---------- restricciones del esquema

    @Test
    void noPermiteDosPqrsConElMismoIdExterno() {
        pqrsRepository.saveAndFlush(nuevaPqrs("correo-unico-1"));

        assertThatThrownBy(() -> pqrsRepository.saveAndFlush(nuevaPqrs("correo-unico-1")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void unAdjuntoDebeTenerUnDuenio() {
        Adjunto huerfano = new Adjunto();
        huerfano.setNombreArchivo("huerfano.txt");
        huerfano.setRuta("adjuntos/huerfano.txt");

        assertThatThrownBy(() -> adjuntoRepository.saveAndFlush(huerfano))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void losIdentificadoresNuevosNoChocanConLosDatosDePrueba() {
        Pqrs guardada = pqrsRepository.saveAndFlush(nuevaPqrs("correo-nuevo"));

        assertThat(guardada.getId()).isGreaterThanOrEqualTo(1000L);
    }

    private Pqrs nuevaPqrs(String idExterno) {
        Pqrs pqrs = new Pqrs();
        pqrs.setIdExterno(idExterno);
        pqrs.setCanal(Canal.GMAIL);
        pqrs.setFechaLlegada(LocalDateTime.of(2026, 10, 21, 9, 0));
        pqrs.setAsunto("Prueba");
        pqrs.setEstado(EstadoPqrs.PENDIENTE);
        pqrs.setPrioridad(Prioridad.BAJA);
        pqrs.setFechaLimite(LocalDate.of(2026, 11, 11));
        pqrs.setCliente(clienteRepository.findAll().get(0));
        pqrs.setTipoConsulta(tipoConsultaRepository.findAll().get(0));
        return pqrs;
    }
}
