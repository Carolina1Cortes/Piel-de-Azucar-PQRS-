package co.edu.unal.apolo.presentacion;

import java.security.Principal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.beans.factory.ObjectProvider;

import co.edu.unal.apolo.dominio.Rol;
import co.edu.unal.apolo.dominio.Usuario;
import co.edu.unal.apolo.integracion.ModoCanal;
import co.edu.unal.apolo.persistencia.UsuarioRepository;
import co.edu.unal.apolo.servicios.ConexionCanalService;

/** Pruebas del @ControllerAdvice que llena la barra superior (M17): nombre, rol, iniciales e indicador de canal. */
@ExtendWith(MockitoExtension.class)
class ContextoBarraSuperiorTest {

    @Mock private UsuarioRepository usuarioRepository;
    @Mock private ConexionCanalService conexionCanalService;

    @Mock private co.edu.unal.apolo.servicios.NotificacionService notificacionService;
    @Mock private co.edu.unal.apolo.servicios.SolicitudService solicitudService;

    private ContextoBarraSuperior contexto;

    @BeforeEach
    void preparar() {
        java.time.Clock reloj = java.time.Clock.fixed(
                java.time.Instant.parse("2026-11-04T15:00:00Z"), java.time.ZoneId.of("UTC"));
        contexto = new ContextoBarraSuperior(proveedor(usuarioRepository), proveedor(conexionCanalService),
                proveedor(notificacionService), proveedor(solicitudService), proveedor(reloj));
    }

    /** Envuelve un valor fijo en un ObjectProvider que siempre lo devuelve (solo se usa getIfAvailable). */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> proveedor(T valor) {
        ObjectProvider<T> provider = org.mockito.Mockito.mock(ObjectProvider.class);
        org.mockito.Mockito.lenient().when(provider.getIfAvailable()).thenReturn(valor);
        return provider;
    }

    private Principal principal(String correo) {
        return () -> correo;
    }

    private Usuario usuario(String nombre, Rol rol) {
        Usuario usuario = new Usuario();
        usuario.setNombre(nombre);
        usuario.setCorreo("x@pieldeazucar.co");
        usuario.setRol(rol);
        return usuario;
    }

    @Test
    void aportaNombreRolEInicialesDeQuienInicioSesion() {
        when(usuarioRepository.findByCorreo("paula@pieldeazucar.co"))
                .thenReturn(Optional.of(usuario("Paula Andrea Mesa", Rol.ADMIN)));
        Principal paula = principal("paula@pieldeazucar.co");

        assertThat(contexto.nombreUsuario(paula)).isEqualTo("Paula Andrea Mesa");
        assertThat(contexto.rolUsuario(paula)).isEqualTo("Admin");
        assertThat(contexto.esAdmin(paula)).isTrue();
        assertThat(contexto.inicialesUsuario(paula)).isEqualTo("PA");
    }

    @Test
    void unOperadorNoEsAdmin() {
        when(usuarioRepository.findByCorreo("operador1@pieldeazucar.co"))
                .thenReturn(Optional.of(usuario("Operador Uno", Rol.OPERADOR)));
        Principal operador = principal("operador1@pieldeazucar.co");

        assertThat(contexto.esAdmin(operador)).isFalse();
        assertThat(contexto.rolUsuario(operador)).isEqualTo("Operador");
    }

    @Test
    void sinSesionDejaLosDatosEnValoresNeutros() {
        assertThat(contexto.nombreUsuario(null)).isEmpty();
        assertThat(contexto.rolUsuario(null)).isEmpty();
        assertThat(contexto.esAdmin(null)).isFalse();
        assertThat(contexto.inicialesUsuario(null)).isEqualTo("A");
    }

    @Test
    void siNoEncuentraAlUsuarioCaeEnElCorreo() {
        when(usuarioRepository.findByCorreo("fantasma@pieldeazucar.co")).thenReturn(Optional.empty());
        Principal fantasma = principal("fantasma@pieldeazucar.co");

        assertThat(contexto.nombreUsuario(fantasma)).isEqualTo("fantasma@pieldeazucar.co");
        assertThat(contexto.rolUsuario(fantasma)).isEmpty();
    }

    @Test
    void elIndicadorDeCanalReflejaElModoActivo() {
        when(conexionCanalService.modo()).thenReturn(ModoCanal.GMAIL);
        when(conexionCanalService.cuenta()).thenReturn("buzon@gmail.com");

        assertThat(contexto.canalModo()).isEqualTo("Gmail conectado");
        assertThat(contexto.canalCuenta()).isEqualTo("buzon@gmail.com");
        assertThat(contexto.canalConectado()).isTrue();
    }

    @Test
    void enModoSimuladoElIndicadorNoEstaConectadoNiMuestraCuenta() {
        when(conexionCanalService.modo()).thenReturn(ModoCanal.SIMULADO);
        when(conexionCanalService.cuenta()).thenReturn("");

        assertThat(contexto.canalModo()).isEqualTo("Modo simulado");
        assertThat(contexto.canalConectado()).isFalse();
        assertThat(contexto.canalCuenta()).isEmpty();
    }

    @Test
    void aportaElContadorDeNotificacionesNoLeidasDeQuienInicioSesion() {
        when(usuarioRepository.findByCorreo("operador1@pieldeazucar.co"))
                .thenReturn(Optional.of(usuario("Operador Uno", Rol.OPERADOR)));
        when(notificacionService.contarNoLeidas(org.mockito.ArgumentMatchers.any())).thenReturn(3L);

        assertThat(contexto.notificacionesNoLeidas(principal("operador1@pieldeazucar.co"))).isEqualTo(3L);
    }

    @Test
    void sinSesionElContadorEsCeroYNoHayNotificacionesRecientes() {
        assertThat(contexto.notificacionesNoLeidas(null)).isZero();
        assertThat(contexto.notificacionesRecientes(null)).isEmpty();
    }

    @Test
    void lasNotificacionesRecientesSeLimitanA10() {
        when(usuarioRepository.findByCorreo("operador1@pieldeazucar.co"))
                .thenReturn(Optional.of(usuario("Operador Uno", Rol.OPERADOR)));
        java.util.List<co.edu.unal.apolo.dominio.Notificacion> muchas = new java.util.ArrayList<>();
        for (int i = 0; i < 15; i++) {
            co.edu.unal.apolo.dominio.Notificacion n = new co.edu.unal.apolo.dominio.Notificacion();
            n.setId((long) i);
            n.setTipo(co.edu.unal.apolo.dominio.TipoNotificacion.CASO_CRITICO);
            n.setTexto("Caso " + i);
            n.setCreadaEn(java.time.LocalDateTime.of(2026, 11, 4, 14, 0));
            n.setLeida(false);
            muchas.add(n);
        }
        when(notificacionService.listar(org.mockito.ArgumentMatchers.any())).thenReturn(muchas);

        assertThat(contexto.notificacionesRecientes(principal("operador1@pieldeazucar.co"))).hasSize(10);
    }

    @Test
    void elContadorDeSolicitudesPendientesSoloCuentaParaElAdmin() {
        when(usuarioRepository.findByCorreo("paula@pieldeazucar.co"))
                .thenReturn(Optional.of(usuario("Paula", Rol.ADMIN)));
        when(solicitudService.contarPendientes()).thenReturn(2L);

        assertThat(contexto.solicitudesPendientes(principal("paula@pieldeazucar.co"))).isEqualTo(2L);
    }

    @Test
    void unOperadorNoVeElContadorDeSolicitudesPendientes() {
        when(usuarioRepository.findByCorreo("operador1@pieldeazucar.co"))
                .thenReturn(Optional.of(usuario("Operador Uno", Rol.OPERADOR)));

        assertThat(contexto.solicitudesPendientes(principal("operador1@pieldeazucar.co"))).isZero();
    }

    @Test
    void sinSesionElContadorDeSolicitudesEsCero() {
        assertThat(contexto.solicitudesPendientes(null)).isZero();
    }

    @Test
    void lasInicialesTomanHastaDosLetras() {
        assertThat(ContextoBarraSuperior.iniciales("Camila Rojas Pérez")).isEqualTo("CR");
        assertThat(ContextoBarraSuperior.iniciales("Paula")).isEqualTo("P");
        assertThat(ContextoBarraSuperior.iniciales("   ")).isEqualTo("A");
        assertThat(ContextoBarraSuperior.iniciales(null)).isEqualTo("A");
    }
}
