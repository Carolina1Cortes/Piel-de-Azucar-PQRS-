package co.edu.unal.apolo.servicios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import co.edu.unal.apolo.dominio.RegistroBitacora;
import co.edu.unal.apolo.dominio.Rol;
import co.edu.unal.apolo.dominio.TipoAccion;
import co.edu.unal.apolo.dominio.Usuario;
import co.edu.unal.apolo.persistencia.BitacoraRepository;
import co.edu.unal.apolo.persistencia.UsuarioRepository;

@ExtendWith(MockitoExtension.class)
class OperadorServiceTest {

    @Mock private UsuarioRepository usuarioRepository;
    @Mock private BitacoraRepository bitacoraRepository;
    @Mock private PasswordEncoder codificadorDeClaves;

    private final Clock reloj = Clock.fixed(Instant.parse("2026-01-15T10:00:00Z"), ZoneId.of("America/Bogota"));

    private OperadorService servicio;

    @BeforeEach
    void preparar() {
        servicio = new OperadorService(usuarioRepository, bitacoraRepository, codificadorDeClaves, reloj);
    }

    @Test
    void creaUnUsuarioActivoConLaContrasenaGuardadaComoHashYElCorreoEnMinusculas() {
        when(usuarioRepository.findByCorreo("ana@pieldeazucar.co")).thenReturn(Optional.empty());
        when(codificadorDeClaves.encode("clave1234")).thenReturn("$2a$hash");
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(i -> i.getArgument(0));

        Usuario usuario = servicio.crear("  Ana López  ", "  Ana@PielDeAzucar.co ", Rol.OPERADOR, "clave1234");

        assertThat(usuario.getNombre()).isEqualTo("Ana López");
        assertThat(usuario.getCorreo()).isEqualTo("ana@pieldeazucar.co");
        assertThat(usuario.getRol()).isEqualTo(Rol.OPERADOR);
        assertThat(usuario.isBloqueado()).isFalse();
        assertThat(usuario.getContrasenaHash()).isEqualTo("$2a$hash");
        verify(codificadorDeClaves).encode("clave1234");
    }

    @Test
    void rechazaCrearSiYaExisteUnUsuarioConEseCorreo() {
        when(usuarioRepository.findByCorreo("ana@pieldeazucar.co")).thenReturn(Optional.of(new Usuario()));

        assertThatThrownBy(() -> servicio.crear("Ana", "Ana@pieldeazucar.co", Rol.OPERADOR, "clave1234"))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("Ya existe un usuario con ese correo");
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void exigeNombreCorreoContrasenaYRolAlCrear() {
        assertThatThrownBy(() -> servicio.crear(" ", "ana@pieldeazucar.co", Rol.OPERADOR, "clave1234"))
                .hasMessage("El nombre del usuario es obligatorio");
        assertThatThrownBy(() -> servicio.crear("Ana", "  ", Rol.OPERADOR, "clave1234"))
                .hasMessage("El correo del usuario es obligatorio");
        assertThatThrownBy(() -> servicio.crear("Ana", "ana@pieldeazucar.co", Rol.OPERADOR, " "))
                .hasMessage("La contraseña inicial es obligatoria");
        assertThatThrownBy(() -> servicio.crear("Ana", "ana@pieldeazucar.co", null, "clave1234"))
                .hasMessage("Debe elegir un rol para el usuario");
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void actualizaSoloElNombreYElRol() {
        Usuario existente = usuario(5L, "Ana", "ana@pieldeazucar.co", Rol.OPERADOR, false);
        Usuario admin = usuario(1L, "Paula", "paula@pieldeazucar.co", Rol.ADMIN, false);
        when(usuarioRepository.findById(5L)).thenReturn(Optional.of(existente));
        when(usuarioRepository.findByCorreo("paula@pieldeazucar.co")).thenReturn(Optional.of(admin));
        when(usuarioRepository.save(existente)).thenReturn(existente);

        Usuario actualizado = servicio.actualizar(5L, "  Ana María  ", Rol.ADMIN, "paula@pieldeazucar.co");

        assertThat(actualizado.getNombre()).isEqualTo("Ana María");
        assertThat(actualizado.getRol()).isEqualTo(Rol.ADMIN);
        assertThat(actualizado.getCorreo()).isEqualTo("ana@pieldeazucar.co");
    }

    @Test
    void rechazaActualizarConNombreVacioORolNulo() {
        assertThatThrownBy(() -> servicio.actualizar(5L, " ", Rol.ADMIN, "paula@pieldeazucar.co"))
                .hasMessage("El nombre del usuario es obligatorio");
        assertThatThrownBy(() -> servicio.actualizar(5L, "Ana", null, "paula@pieldeazucar.co"))
                .hasMessage("Debe elegir un rol para el usuario");
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void unAdminNoPuedeCambiarseSuPropioRol() {
        Usuario yo = usuario(1L, "Paula", "paula@pieldeazucar.co", Rol.ADMIN, false);
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(yo));
        when(usuarioRepository.findByCorreo("paula@pieldeazucar.co")).thenReturn(Optional.of(yo));

        assertThatThrownBy(() -> servicio.actualizar(1L, "Paula", Rol.OPERADOR, "paula@pieldeazucar.co"))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("No puedes cambiar tu propio rol");
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void sePuedeEditarElPropioNombreSiElRolNoCambia() {
        Usuario yo = usuario(1L, "Paula", "paula@pieldeazucar.co", Rol.ADMIN, false);
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(yo));
        when(usuarioRepository.findByCorreo("paula@pieldeazucar.co")).thenReturn(Optional.of(yo));
        when(usuarioRepository.save(yo)).thenReturn(yo);

        Usuario actualizado = servicio.actualizar(1L, "Paula Mesa", Rol.ADMIN, "paula@pieldeazucar.co");

        assertThat(actualizado.getNombre()).isEqualTo("Paula Mesa");
        assertThat(actualizado.getRol()).isEqualTo(Rol.ADMIN);
    }

    @Test
    void noSePuedeBajarAOperadorAlUltimoAdminActivo() {
        Usuario objetivo = usuario(3L, "Otro Admin", "admin2@pieldeazucar.co", Rol.ADMIN, false);
        Usuario ejecutor = usuario(1L, "Paula", "paula@pieldeazucar.co", Rol.ADMIN, false);
        when(usuarioRepository.findById(3L)).thenReturn(Optional.of(objetivo));
        when(usuarioRepository.findByCorreo("paula@pieldeazucar.co")).thenReturn(Optional.of(ejecutor));
        when(usuarioRepository.countByRolAndBloqueadoFalse(Rol.ADMIN)).thenReturn(1L);

        assertThatThrownBy(() -> servicio.actualizar(3L, "Otro Admin", Rol.OPERADOR, "paula@pieldeazucar.co"))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("No puedes dejar al sistema sin un Admin activo");
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void sePuedeBajarAOperadorUnAdminSiQuedanOtrosAdminsActivos() {
        Usuario objetivo = usuario(3L, "Otro Admin", "admin2@pieldeazucar.co", Rol.ADMIN, false);
        Usuario ejecutor = usuario(1L, "Paula", "paula@pieldeazucar.co", Rol.ADMIN, false);
        when(usuarioRepository.findById(3L)).thenReturn(Optional.of(objetivo));
        when(usuarioRepository.findByCorreo("paula@pieldeazucar.co")).thenReturn(Optional.of(ejecutor));
        when(usuarioRepository.countByRolAndBloqueadoFalse(Rol.ADMIN)).thenReturn(2L);
        when(usuarioRepository.save(objetivo)).thenReturn(objetivo);

        Usuario actualizado = servicio.actualizar(3L, "Otro Admin", Rol.OPERADOR, "paula@pieldeazucar.co");

        assertThat(actualizado.getRol()).isEqualTo(Rol.OPERADOR);
    }

    @Test
    void obtenerUnUsuarioQueNoExisteLanzaRecursoNoEncontrado() {
        when(usuarioRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.obtener(99L))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void bloquearMarcaElUsuarioYRegistraLaAccionOperadorBloqueado() {
        Usuario objetivo = usuario(2L, "Operador1", "operador1@pieldeazucar.co", Rol.OPERADOR, false);
        Usuario ejecutor = usuario(1L, "Paula", "paula@pieldeazucar.co", Rol.ADMIN, false);
        when(usuarioRepository.findById(2L)).thenReturn(Optional.of(objetivo));
        when(usuarioRepository.findByCorreo("paula@pieldeazucar.co")).thenReturn(Optional.of(ejecutor));

        servicio.bloquear(2L, "paula@pieldeazucar.co");

        assertThat(objetivo.isBloqueado()).isTrue();
        verify(usuarioRepository).save(objetivo);
        ArgumentCaptor<RegistroBitacora> captor = ArgumentCaptor.forClass(RegistroBitacora.class);
        verify(bitacoraRepository).save(captor.capture());
        RegistroBitacora registro = captor.getValue();
        assertThat(registro.getAccion()).isEqualTo(TipoAccion.OPERADOR_BLOQUEADO);
        assertThat(registro.getPqrs()).isNull();
        assertThat(registro.getUsuario()).isSameAs(ejecutor);
        assertThat(registro.getFecha()).isEqualTo(java.time.LocalDateTime.now(reloj));
        assertThat(registro.getMotivo()).contains("Operador1").contains("operador1@pieldeazucar.co");
    }

    @Test
    void noSePuedeBloquearElPropioUsuario() {
        Usuario yo = usuario(1L, "Paula", "paula@pieldeazucar.co", Rol.ADMIN, false);
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(yo));
        when(usuarioRepository.findByCorreo("paula@pieldeazucar.co")).thenReturn(Optional.of(yo));

        assertThatThrownBy(() -> servicio.bloquear(1L, "paula@pieldeazucar.co"))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("No puedes bloquear tu propio usuario");
        verify(bitacoraRepository, never()).save(any());
    }

    @Test
    void noSePuedeBloquearAlUltimoAdminActivo() {
        Usuario objetivo = usuario(3L, "Otro Admin", "admin2@pieldeazucar.co", Rol.ADMIN, false);
        Usuario ejecutor = usuario(1L, "Paula", "paula@pieldeazucar.co", Rol.ADMIN, false);
        when(usuarioRepository.findById(3L)).thenReturn(Optional.of(objetivo));
        when(usuarioRepository.findByCorreo("paula@pieldeazucar.co")).thenReturn(Optional.of(ejecutor));
        when(usuarioRepository.countByRolAndBloqueadoFalse(Rol.ADMIN)).thenReturn(1L);

        assertThatThrownBy(() -> servicio.bloquear(3L, "paula@pieldeazucar.co"))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("No puedes bloquear al último Admin activo");
        verify(bitacoraRepository, never()).save(any());
    }

    @Test
    void sePuedeBloquearUnAdminSiQuedanOtrosAdminsActivos() {
        Usuario objetivo = usuario(3L, "Otro Admin", "admin2@pieldeazucar.co", Rol.ADMIN, false);
        Usuario ejecutor = usuario(1L, "Paula", "paula@pieldeazucar.co", Rol.ADMIN, false);
        when(usuarioRepository.findById(3L)).thenReturn(Optional.of(objetivo));
        when(usuarioRepository.findByCorreo("paula@pieldeazucar.co")).thenReturn(Optional.of(ejecutor));
        when(usuarioRepository.countByRolAndBloqueadoFalse(Rol.ADMIN)).thenReturn(2L);

        servicio.bloquear(3L, "paula@pieldeazucar.co");

        assertThat(objetivo.isBloqueado()).isTrue();
        verify(bitacoraRepository).save(any(RegistroBitacora.class));
    }

    @Test
    void noSePuedeBloquearUnUsuarioQueYaEstaBloqueado() {
        Usuario objetivo = usuario(2L, "Operador2", "operador2@pieldeazucar.co", Rol.OPERADOR, true);
        when(usuarioRepository.findById(2L)).thenReturn(Optional.of(objetivo));

        assertThatThrownBy(() -> servicio.bloquear(2L, "paula@pieldeazucar.co"))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("El usuario ya está bloqueado");
        verify(bitacoraRepository, never()).save(any());
    }

    @Test
    void bloquearConUnEjecutorQueNoExisteLanzaRecursoNoEncontrado() {
        Usuario objetivo = usuario(2L, "Operador1", "operador1@pieldeazucar.co", Rol.OPERADOR, false);
        when(usuarioRepository.findById(2L)).thenReturn(Optional.of(objetivo));
        when(usuarioRepository.findByCorreo("nadie@pieldeazucar.co")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.bloquear(2L, "nadie@pieldeazucar.co"))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void desbloquearMarcaElUsuarioComoActivo() {
        Usuario objetivo = usuario(2L, "Operador2", "operador2@pieldeazucar.co", Rol.OPERADOR, true);
        when(usuarioRepository.findById(2L)).thenReturn(Optional.of(objetivo));
        when(usuarioRepository.save(objetivo)).thenReturn(objetivo);

        Usuario resultado = servicio.desbloquear(2L);

        assertThat(resultado.isBloqueado()).isFalse();
        verify(bitacoraRepository, never()).save(any());
    }

    @Test
    void noSePuedeDesbloquearUnUsuarioQueNoEstaBloqueado() {
        Usuario objetivo = usuario(2L, "Operador1", "operador1@pieldeazucar.co", Rol.OPERADOR, false);
        when(usuarioRepository.findById(2L)).thenReturn(Optional.of(objetivo));

        assertThatThrownBy(() -> servicio.desbloquear(2L))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("El usuario no está bloqueado");
        verify(usuarioRepository, never()).save(any());
    }

    private static Usuario usuario(Long id, String nombre, String correo, Rol rol, boolean bloqueado) {
        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setNombre(nombre);
        usuario.setCorreo(correo);
        usuario.setRol(rol);
        usuario.setBloqueado(bloqueado);
        usuario.setContrasenaHash("$2a$hash");
        return usuario;
    }
}
