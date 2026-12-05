package co.edu.unal.apolo.presentacion;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;

import co.edu.unal.apolo.dominio.Cliente;
import co.edu.unal.apolo.dominio.Notificacion;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.TipoNotificacion;

/** Pruebas de la vista de notificación (M20): hora relativa en español y mapeo del tipo y del caso. */
class NotificacionVistaTest {

    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 11, 4, 15, 0);

    @Test
    void laHoraRelativaUsaPasosSimplesEnEspanol() {
        assertThat(NotificacionVista.horaRelativa(AHORA.minusSeconds(30), AHORA)).isEqualTo("hace un momento");
        assertThat(NotificacionVista.horaRelativa(AHORA.minusMinutes(5), AHORA)).isEqualTo("hace 5 min");
        assertThat(NotificacionVista.horaRelativa(AHORA.minusHours(2), AHORA)).isEqualTo("hace 2 h");
        assertThat(NotificacionVista.horaRelativa(AHORA.minusDays(3), AHORA)).isEqualTo("hace 3 d");
        assertThat(NotificacionVista.horaRelativa(null, AHORA)).isEmpty();
    }

    @Test
    void mapeaElTipoElTextoYElCasoDeLaNotificacion() {
        Pqrs pqrs = new Pqrs();
        pqrs.setId(42L);
        pqrs.setCliente(new Cliente());
        Notificacion notificacion = new Notificacion();
        notificacion.setId(5L);
        notificacion.setTipo(TipoNotificacion.AUTOMATIZACION_PENDIENTE);
        notificacion.setTexto("Nuevo caso automatizable PQRS-2026-000009");
        notificacion.setPqrs(pqrs);
        notificacion.setCreadaEn(AHORA.minusMinutes(10));
        notificacion.setLeida(false);

        NotificacionVista vista = NotificacionVista.de(notificacion, AHORA);

        assertThat(vista.id()).isEqualTo(5L);
        assertThat(vista.tipo()).isEqualTo("AUTOMATIZACION_PENDIENTE");
        assertThat(vista.tipoEtiqueta()).isEqualTo("Automatización pendiente");
        assertThat(vista.texto()).contains("PQRS-2026-000009");
        assertThat(vista.pqrsId()).isEqualTo(42L);
        assertThat(vista.horaRelativa()).isEqualTo("hace 10 min");
        assertThat(vista.leida()).isFalse();
    }

    @Test
    void unaNotificacionSinCasoDejaElPqrsIdNulo() {
        Notificacion notificacion = new Notificacion();
        notificacion.setId(6L);
        notificacion.setTipo(TipoNotificacion.CASO_ESCALADO);
        notificacion.setTexto("Caso escalado");
        notificacion.setCreadaEn(AHORA);
        notificacion.setLeida(true);

        NotificacionVista vista = NotificacionVista.de(notificacion, AHORA);

        assertThat(vista.pqrsId()).isNull();
        assertThat(vista.leida()).isTrue();
    }
}
