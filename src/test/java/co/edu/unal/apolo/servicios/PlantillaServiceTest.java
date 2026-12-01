package co.edu.unal.apolo.servicios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import co.edu.unal.apolo.dominio.Categoria;
import co.edu.unal.apolo.dominio.PlantillaRespuesta;
import co.edu.unal.apolo.persistencia.AdjuntoRepository;
import co.edu.unal.apolo.persistencia.PlantillaRespuestaRepository;

@ExtendWith(MockitoExtension.class)
class PlantillaServiceTest {

    @Mock private PlantillaRespuestaRepository plantillaRepository;
    @Mock private AdjuntoRepository adjuntoRepository;

    private PlantillaService servicio;

    @BeforeEach
    void preparar() {
        servicio = new PlantillaService(plantillaRepository, adjuntoRepository);
    }

    @Test
    void creaUnaPlantillaActivaConTituloCategoriaYVariablesDinamicas() {
        when(plantillaRepository.save(any(PlantillaRespuesta.class))).thenAnswer(i -> i.getArgument(0));

        PlantillaRespuesta plantilla = servicio.crear("  Devolución aceptada ", Categoria.CAMBIOS_DEVOLUCIONES,
                " Tu devolución {radicado} ",
                " Hola {nombre}, aceptamos tu devolución. Responderemos antes del {fecha_limite}. ");

        assertThat(plantilla.getNombre()).isEqualTo("Devolución aceptada");
        assertThat(plantilla.getCategoria()).isEqualTo(Categoria.CAMBIOS_DEVOLUCIONES);
        assertThat(plantilla.getAsunto()).isEqualTo("Tu devolución {radicado}");
        assertThat(plantilla.getCuerpo()).startsWith("Hola {nombre}").endsWith("{fecha_limite}.");
        assertThat(plantilla.isActiva()).isTrue();
    }

    @Test
    void rechazaUnaVariableQueNoExiste() {
        assertThatThrownBy(() -> servicio.crear("Envío", Categoria.ENVIOS_ENTREGAS, "Asunto",
                "Hola {Nombre}, tu guía es {guia}"))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("{Nombre}, {guia}")
                .hasMessageContaining("{nombre}, {radicado}, {fecha_limite}");

        verify(plantillaRepository, never()).save(any());
    }

    @Test
    void rechazaUnaVariableDesconocidaEnElAsunto() {
        assertThatThrownBy(() -> servicio.crear("Envío", Categoria.ENVIOS_ENTREGAS, "Tu pedido {pedido}",
                "Hola {nombre}"))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageStartingWith("El asunto usa variables que no existen: {pedido}");
    }

    @Test
    void exigeTituloCategoriaAsuntoYCuerpo() {
        assertThatThrownBy(() -> servicio.crear(" ", Categoria.PEDIDOS, "A", "B"))
                .hasMessage("El título de la plantilla es obligatorio");
        assertThatThrownBy(() -> servicio.crear("T", null, "A", "B"))
                .hasMessage("Debe elegir una categoría para la plantilla");
        assertThatThrownBy(() -> servicio.crear("T", Categoria.PEDIDOS, null, "B"))
                .hasMessage("El asunto de la plantilla es obligatorio");
        assertThatThrownBy(() -> servicio.crear("T", Categoria.PEDIDOS, "A", ""))
                .hasMessage("El cuerpo de la plantilla es obligatorio");
    }

    @Test
    void actualizaLaPlantillaExistenteSinTocarSiEstaActiva() {
        PlantillaRespuesta existente = new PlantillaRespuesta();
        existente.setId(3L);
        existente.setActiva(false);
        when(plantillaRepository.findById(3L)).thenReturn(Optional.of(existente));
        when(plantillaRepository.save(existente)).thenReturn(existente);

        PlantillaRespuesta actualizada = servicio.actualizar(3L, "Envío demorado", Categoria.ENVIOS_ENTREGAS,
                "Sobre tu envío", "Hola {nombre}");

        assertThat(actualizada.getId()).isEqualTo(3L);
        assertThat(actualizada.getNombre()).isEqualTo("Envío demorado");
        assertThat(actualizada.getCategoria()).isEqualTo(Categoria.ENVIOS_ENTREGAS);
        assertThat(actualizada.isActiva()).isFalse();
    }
}
