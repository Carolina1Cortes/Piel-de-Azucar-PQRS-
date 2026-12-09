package co.edu.unal.apolo.persistencia;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import co.edu.unal.apolo.dominio.Notificacion;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.TipoNotificacion;
import co.edu.unal.apolo.dominio.Usuario;

/**
 * Prueba de {@link NotificacionRepository} sobre H2 real (schema.sql + data.sql): valida la nueva tabla
 * {@code notificacion} y sus finders (listado por usuario, conteo de no leídas y pendientes por caso).
 */
@DataJpaTest
class NotificacionRepositorioTest {

    @Autowired private NotificacionRepository notificacionRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PqrsRepository pqrsRepository;

    private Usuario operador;
    private Pqrs caso;

    @BeforeEach
    void preparar() {
        operador = usuarioRepository.findByCorreo("operador1@pieldeazucar.co").orElseThrow();
        caso = pqrsRepository.findByIdExterno("gmail-msg-009").orElseThrow();
    }

    private Notificacion notificacion(Usuario usuario, boolean leida, LocalDateTime creada) {
        Notificacion n = new Notificacion();
        n.setUsuario(usuario);
        n.setTipo(TipoNotificacion.AUTOMATIZACION_PENDIENTE);
        n.setPqrs(caso);
        n.setTexto("Nuevo caso automatizable " + caso.getRadicado());
        n.setCreadaEn(creada);
        n.setLeida(leida);
        return n;
    }

    @Test
    void guardaYListaLasNotificacionesDeUnUsuarioDeLaMasRecienteALaMasAntigua() {
        notificacionRepository.save(notificacion(operador, false, LocalDateTime.of(2026, 11, 1, 9, 0)));
        notificacionRepository.save(notificacion(operador, true, LocalDateTime.of(2026, 11, 3, 9, 0)));

        List<Notificacion> notificaciones = notificacionRepository
                .findByUsuarioIdOrderByCreadaEnDesc(operador.getId());

        assertThat(notificaciones).hasSize(2);
        assertThat(notificaciones.get(0).getCreadaEn()).isAfter(notificaciones.get(1).getCreadaEn());
    }

    @Test
    void cuentaSoloLasNoLeidasDelUsuario() {
        notificacionRepository.save(notificacion(operador, false, LocalDateTime.of(2026, 11, 1, 9, 0)));
        notificacionRepository.save(notificacion(operador, false, LocalDateTime.of(2026, 11, 2, 9, 0)));
        notificacionRepository.save(notificacion(operador, true, LocalDateTime.of(2026, 11, 3, 9, 0)));

        assertThat(notificacionRepository.countByUsuarioIdAndLeidaFalse(operador.getId())).isEqualTo(2);
    }

    @Test
    void recuperaLasPendientesDeUnCasoParaMarcarlasLeidasParaTodos() {
        notificacionRepository.save(notificacion(operador, false, LocalDateTime.of(2026, 11, 1, 9, 0)));
        notificacionRepository.save(notificacion(operador, true, LocalDateTime.of(2026, 11, 2, 9, 0)));

        assertThat(notificacionRepository.findByPqrsIdAndLeidaFalse(caso.getId())).hasSize(1);
    }

    @Test
    void sabeSiYaExisteUnaNotificacionDeUnTipoParaUnCaso() {
        assertThat(notificacionRepository.existsByPqrsIdAndTipo(caso.getId(), TipoNotificacion.PLAZO_PROXIMO))
                .isFalse();

        Notificacion plazo = notificacion(operador, false, LocalDateTime.of(2026, 11, 1, 9, 0));
        plazo.setTipo(TipoNotificacion.PLAZO_PROXIMO);
        notificacionRepository.save(plazo);

        assertThat(notificacionRepository.existsByPqrsIdAndTipo(caso.getId(), TipoNotificacion.PLAZO_PROXIMO))
                .isTrue();
        assertThat(notificacionRepository.existsByPqrsIdAndTipo(caso.getId(), TipoNotificacion.CASO_VENCIDO))
                .isFalse();
    }
}
