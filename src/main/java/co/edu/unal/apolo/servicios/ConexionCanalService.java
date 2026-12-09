package co.edu.unal.apolo.servicios;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import co.edu.unal.apolo.integracion.ModoCanal;

/**
 * Informa en qué modo corre el canal de mensajería (M14, CU-01-HU-04): {@link ModoCanal#GMAIL} cuando el usuario
 * y la clave de aplicación de Gmail están configurados, {@link ModoCanal#SIMULADO} en cualquier otro caso. La
 * misma regla que usa {@code GmailConfigurado} para elegir los beans, expuesta a la presentación para pintar el
 * indicador de canal y decidir si el simulador está disponible.
 * <p>
 * Nunca expone la clave de aplicación: solo el modo y, en modo Gmail, la cuenta configurada. Lee las propiedades
 * {@code apolo.gmail.usuario} y {@code apolo.gmail.clave-aplicacion} por {@code @Value}, igual que los
 * adaptadores de la capa de integración.
 */
@Service
public class ConexionCanalService {

    private final String usuario;
    private final boolean claveConfigurada;

    public ConexionCanalService(@Value("${apolo.gmail.usuario:}") String usuario,
                                @Value("${apolo.gmail.clave-aplicacion:}") String clave) {
        this.usuario = usuario == null ? "" : usuario.strip();
        this.claveConfigurada = StringUtils.hasText(clave);
    }

    /** Modo activo del canal: Gmail si hay usuario y clave de aplicación con texto; simulado en caso contrario. */
    public ModoCanal modo() {
        return StringUtils.hasText(usuario) && claveConfigurada ? ModoCanal.GMAIL : ModoCanal.SIMULADO;
    }

    /** Cuenta de Gmail configurada (para mostrarla junto al indicador), o vacío en modo simulado. Nunca la clave. */
    public String cuenta() {
        return modo() == ModoCanal.GMAIL ? usuario : "";
    }
}
