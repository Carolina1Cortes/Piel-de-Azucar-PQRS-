package co.edu.unal.apolo.servicios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.List;

import org.springframework.data.domain.Sort;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import co.edu.unal.apolo.dominio.Categoria;
import co.edu.unal.apolo.dominio.PlantillaRespuesta;
import co.edu.unal.apolo.dominio.TipoConsulta;
import co.edu.unal.apolo.persistencia.AdjuntoRepository;
import co.edu.unal.apolo.persistencia.PlantillaRespuestaRepository;
import co.edu.unal.apolo.persistencia.TipoConsultaRepository;

@ExtendWith(MockitoExtension.class)
class PlantillaServiceTest {

    @Mock private PlantillaRespuestaRepository plantillaRepository;
    @Mock private AdjuntoRepository adjuntoRepository;
    @Mock private TipoConsultaRepository tipoConsultaRepository;

    private PlantillaService servicio;

    @BeforeEach
    void preparar() {
        servicio = new PlantillaService(plantillaRepository, adjuntoRepository, tipoConsultaRepository);
    }

    @Test
    void creaUnaPlantillaActivaConTituloCategoriaYVariablesDinamicas() {
        when(plantillaRepository.save(any(PlantillaRespuesta.class))).thenAnswer(i -> i.getArgument(0));

        PlantillaRespuesta plantilla = servicio.crear("  Devolución aceptada ", Categoria.CAMBIOS_DEVOLUCIONES, null,
                " Tu devolución {radicado} ",
                " Hola {nombre}, aceptamos tu devolución. Responderemos antes del {fecha_limite}. ", null);

        assertThat(plantilla.getNombre()).isEqualTo("Devolución aceptada");
        assertThat(plantilla.getCategoria()).isEqualTo(Categoria.CAMBIOS_DEVOLUCIONES);
        assertThat(plantilla.getAsunto()).isEqualTo("Tu devolución {radicado}");
        assertThat(plantilla.getCuerpo()).startsWith("Hola {nombre}").endsWith("{fecha_limite}.");
        assertThat(plantilla.isActiva()).isTrue();
    }

    @Test
    void rechazaUnaVariableQueNoExiste() {
        assertThatThrownBy(() -> servicio.crear("Envío", Categoria.ENVIOS_ENTREGAS, null, "Asunto",
                "Hola {Nombre}, tu guía es {guia}", null))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("{Nombre}, {guia}")
                .hasMessageContaining("{nombre}, {radicado}, {fecha_limite}");

        verify(plantillaRepository, never()).save(any());
    }

    @Test
    void rechazaUnaVariableDesconocidaEnElAsunto() {
        assertThatThrownBy(() -> servicio.crear("Envío", Categoria.ENVIOS_ENTREGAS, null, "Tu pedido {pedido}",
                "Hola {nombre}", null))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageStartingWith("El asunto usa variables que no existen: {pedido}");
    }

    @Test
    void exigeTituloCategoriaAsuntoYCuerpo() {
        assertThatThrownBy(() -> servicio.crear(" ", Categoria.PEDIDOS, null, "A", "B", null))
                .hasMessage("El título de la plantilla es obligatorio");
        assertThatThrownBy(() -> servicio.crear("T", null, null, "A", "B", null))
                .hasMessage("Debe elegir una categoría para la plantilla");
        assertThatThrownBy(() -> servicio.crear("T", Categoria.PEDIDOS, null, null, "B", null))
                .hasMessage("El asunto de la plantilla es obligatorio");
        assertThatThrownBy(() -> servicio.crear("T", Categoria.PEDIDOS, null, "A", "", null))
                .hasMessage("El cuerpo de la plantilla es obligatorio");
    }

    @Test
    void actualizaLaPlantillaExistenteSinTocarSiEstaActiva() {
        PlantillaRespuesta existente = new PlantillaRespuesta();
        existente.setId(3L);
        existente.setActiva(false);
        when(plantillaRepository.findById(3L)).thenReturn(Optional.of(existente));
        when(plantillaRepository.save(existente)).thenReturn(existente);

        PlantillaRespuesta actualizada = servicio.actualizar(3L, "Envío demorado", Categoria.ENVIOS_ENTREGAS, null,
                "Sobre tu envío", "Hola {nombre}", null);

        assertThat(actualizada.getId()).isEqualTo(3L);
        assertThat(actualizada.getNombre()).isEqualTo("Envío demorado");
        assertThat(actualizada.getCategoria()).isEqualTo(Categoria.ENVIOS_ENTREGAS);
        assertThat(actualizada.isActiva()).isFalse();
    }

    @Test
    void asociaLaPlantillaAlTipoDeConsultaParaQueSeSugieraEnEsosCasos() {
        TipoConsulta tipo = new TipoConsulta();
        tipo.setId(7L);
        when(tipoConsultaRepository.findById(7L)).thenReturn(Optional.of(tipo));
        when(plantillaRepository.save(any(PlantillaRespuesta.class))).thenAnswer(i -> i.getArgument(0));

        PlantillaRespuesta plantilla = servicio.crear("Tiempo de entrega", Categoria.ENVIOS_ENTREGAS, 7L,
                "Tu envío", "Hola {nombre}", null);

        assertThat(plantilla.getTipoConsulta()).isSameAs(tipo);
    }

    @Test
    void guardaLasPalabrasClaveRecortadas() {
        when(plantillaRepository.save(any(PlantillaRespuesta.class))).thenAnswer(i -> i.getArgument(0));

        PlantillaRespuesta plantilla = servicio.crear("Estado de pedido", Categoria.PEDIDOS, null, "Tu pedido",
                "Hola {nombre}", "  pedido, estado, orden  ");

        assertThat(plantilla.getPalabrasClave()).isEqualTo("pedido, estado, orden");
    }

    @Test
    void dejaNullLasPalabrasClaveEnBlanco() {
        when(plantillaRepository.save(any(PlantillaRespuesta.class))).thenAnswer(i -> i.getArgument(0));

        PlantillaRespuesta plantilla = servicio.crear("Estado de pedido", Categoria.PEDIDOS, null, "Tu pedido",
                "Hola {nombre}", "   ");

        assertThat(plantilla.getPalabrasClave()).isNull();
    }

    @Test
    void rechazaUnTipoDeConsultaQueNoExiste() {
        when(tipoConsultaRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.crear("T", Categoria.PEDIDOS, 99L, "A", "B", null))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("El tipo de consulta elegido no existe");
        verify(plantillaRepository, never()).save(any());
    }
    @Test
    void inactivaUnaPlantillaActivaSinBorrarla() {
        PlantillaRespuesta existente = plantillaConEstado(3L, true);
        when(plantillaRepository.findById(3L)).thenReturn(Optional.of(existente));
        when(plantillaRepository.save(existente)).thenReturn(existente);

        PlantillaRespuesta resultado = servicio.inactivar(3L);

        assertThat(resultado.isActiva()).isFalse();
        verify(plantillaRepository, never()).delete(any());
    }

     @Test
     void reactivaUnaPlantillaInactiva() {
         PlantillaRespuesta existente = plantillaConEstado(3L, false);
         when(plantillaRepository.findById(3L)).thenReturn(Optional.of(existente));
         when(plantillaRepository.save(existente)).thenReturn(existente);
     
         PlantillaRespuesta resultado = servicio.reactivar(3L);
     
         assertThat(resultado.isActiva()).isTrue();
     }
     
     @Test
     void rechazaInactivarUnaPlantillaQueYaEstaInactiva() {
         when(plantillaRepository.findById(3L)).thenReturn(Optional.of(plantillaConEstado(3L, false)));
     
         assertThatThrownBy(() -> servicio.inactivar(3L))
                 .isInstanceOf(ReglaNegocioException.class)
                 .hasMessage("La plantilla ya está inactiva");
         verify(plantillaRepository, never()).save(any());
     }
     
     @Test
     void rechazaReactivarUnaPlantillaQueYaEstaActiva() {
         when(plantillaRepository.findById(3L)).thenReturn(Optional.of(plantillaConEstado(3L, true)));
     
         assertThatThrownBy(() -> servicio.reactivar(3L))
                 .isInstanceOf(ReglaNegocioException.class)
                 .hasMessage("La plantilla ya está activa");
     }
     
     @Test
     void noPuedeInactivarUnaPlantillaQueNoExiste() {
         when(plantillaRepository.findById(99L)).thenReturn(Optional.empty());
     
         assertThatThrownBy(() -> servicio.inactivar(99L))
                 .isInstanceOf(RecursoNoEncontradoException.class);
     }
     
     @Test
     void filtraElListadoSegunElEstado() {
         PlantillaRespuesta activa = plantillaConEstado(1L, true);
         PlantillaRespuesta inactiva = plantillaConEstado(2L, false);
         when(plantillaRepository.findAll(any(Sort.class))).thenReturn(List.of(activa, inactiva));
     
         assertThat(servicio.listar(true)).containsExactly(activa);
         assertThat(servicio.listar(false)).containsExactly(inactiva);
         assertThat(servicio.listar(null)).containsExactly(activa, inactiva);
     }
     
     private static PlantillaRespuesta plantillaConEstado(Long id, boolean activa) {
         PlantillaRespuesta plantilla = new PlantillaRespuesta();
         plantilla.setId(id);
         plantilla.setNombre("Plantilla " + id);
         plantilla.setActiva(activa);
         return plantilla;
     }
}
