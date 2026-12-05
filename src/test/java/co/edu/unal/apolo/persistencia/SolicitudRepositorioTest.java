package co.edu.unal.apolo.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import jakarta.persistence.EntityManager;

import co.edu.unal.apolo.dominio.EstadoSolicitud;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.SolicitudCaso;
import co.edu.unal.apolo.dominio.TipoSolicitud;
import co.edu.unal.apolo.dominio.Usuario;

/**
 * Pruebas de la tabla solicitud_caso (M19b) sobre el esquema real (schema.sql + data.sql en H2). Comprueban que
 * la DDL, las FK y las consultas derivadas funcionan. No necesitan internet.
 */
@DataJpaTest
class SolicitudRepositorioTest {

    @Autowired private SolicitudRepository solicitudRepository;
    @Autowired private PqrsRepository pqrsRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private EntityManager entityManager;

    private SolicitudCaso nueva(TipoSolicitud tipo, EstadoSolicitud estado) {
        Pqrs caso = pqrsRepository.findById(1L).orElseThrow();
        Usuario solicitante = usuarioRepository.findByCorreo("operador1@pieldeazucar.co").orElseThrow();
        SolicitudCaso solicitud = new SolicitudCaso();
        solicitud.setPqrs(caso);
        solicitud.setTipo(tipo);
        solicitud.setSolicitante(solicitante);
        solicitud.setMotivo("No puedo resolverlo");
        solicitud.setEstado(estado);
        solicitud.setCreadaEn(LocalDateTime.of(2026, 11, 4, 10, 0));
        return solicitud;
    }

    @Test
    void guardaYRecuperaUnaSolicitud() {
        SolicitudCaso guardada = solicitudRepository.save(nueva(TipoSolicitud.ESCALAR, EstadoSolicitud.PENDIENTE));

        assertThat(guardada.getId()).isNotNull();
        SolicitudCaso recuperada = solicitudRepository.findById(guardada.getId()).orElseThrow();
        assertThat(recuperada.getTipo()).isEqualTo(TipoSolicitud.ESCALAR);
        assertThat(recuperada.getEstado()).isEqualTo(EstadoSolicitud.PENDIENTE);
        assertThat(recuperada.getSolicitante().getCorreo()).isEqualTo("operador1@pieldeazucar.co");
        assertThat(recuperada.getPqrs().getId()).isEqualTo(1L);
    }

    @Test
    void existsByPqrsIdAndTipoAndEstadoSostieneLaReglaDeUnaSolaPendiente() {
        solicitudRepository.save(nueva(TipoSolicitud.ESCALAR, EstadoSolicitud.PENDIENTE));

        assertThat(solicitudRepository.existsByPqrsIdAndTipoAndEstado(1L, TipoSolicitud.ESCALAR,
                EstadoSolicitud.PENDIENTE)).isTrue();
        assertThat(solicitudRepository.existsByPqrsIdAndTipoAndEstado(1L, TipoSolicitud.DELEGAR,
                EstadoSolicitud.PENDIENTE)).isFalse();
    }

    @Test
    void listaLasPendientesYElHistorialOrdenados() {
        solicitudRepository.save(nueva(TipoSolicitud.ESCALAR, EstadoSolicitud.PENDIENTE));
        solicitudRepository.save(nueva(TipoSolicitud.DELEGAR, EstadoSolicitud.RECHAZADA));

        assertThat(solicitudRepository.findByEstadoOrderByCreadaEnDesc(EstadoSolicitud.PENDIENTE)).hasSize(1);
        assertThat(solicitudRepository.findAllByOrderByCreadaEnDesc()).hasSize(2);
        assertThat(solicitudRepository.countByEstado(EstadoSolicitud.PENDIENTE)).isEqualTo(1);
        assertThat(solicitudRepository.findByPqrsIdOrderByCreadaEnDesc(1L)).hasSize(2);
    }

    @Test
    void elChequeoDelEstadoRechazaUnValorNoPermitido() {
        SolicitudCaso solicitud = nueva(TipoSolicitud.ESCALAR, EstadoSolicitud.PENDIENTE);
        solicitudRepository.save(solicitud);

        // Un UPDATE directo con un estado fuera del CHECK debe fallar en la base de datos.
        assertThatThrownBy(() ->
                entityManager
                        .createNativeQuery("UPDATE solicitud_caso SET estado = 'OTRO' WHERE id = " + solicitud.getId())
                        .executeUpdate())
                .isInstanceOf(Exception.class);
    }
}
