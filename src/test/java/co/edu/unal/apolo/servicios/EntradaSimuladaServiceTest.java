package co.edu.unal.apolo.servicios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;

import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.TipoConsulta;
import co.edu.unal.apolo.persistencia.TipoConsultaRepository;

@ExtendWith(MockitoExtension.class)
class EntradaSimuladaServiceTest {

    @Mock private TipoConsultaRepository tipoConsultaRepository;
    @Mock private RecepcionCorreoService recepcionCorreoService;

    private EntradaSimuladaService servicio;

    @BeforeEach
    void preparar() {
        servicio = new EntradaSimuladaService(tipoConsultaRepository, recepcionCorreoService);
    }

    @Test
    void registrarCorreoEntranteDelegaEnElServicioDeRecepcion() {
        Pqrs creada = new Pqrs();
        when(recepcionCorreoService.recibir("Ana Torres", "ana@example.com", "Mi pedido", "Hola", 7L, null))
                .thenReturn(creada);

        Pqrs resultado = servicio.registrarCorreoEntrante("Ana Torres", "ana@example.com", "Mi pedido", "Hola", 7L);

        assertThat(resultado).isSameAs(creada);
        verify(recepcionCorreoService).recibir("Ana Torres", "ana@example.com", "Mi pedido", "Hola", 7L, null);
    }

    @Test
    void registrarCorreoEntranteSinTipoDelegaConNull() {
        Pqrs creada = new Pqrs();
        when(recepcionCorreoService.recibir("Ana", "ana@example.com", "Hola", "Buenas", null, null))
                .thenReturn(creada);

        Pqrs resultado = servicio.registrarCorreoEntrante("Ana", "ana@example.com", "Hola", "Buenas", null);

        assertThat(resultado).isSameAs(creada);
        verify(recepcionCorreoService).recibir("Ana", "ana@example.com", "Hola", "Buenas", null, null);
    }

    @Test
    void listarTiposConsultaOrdenaPorId() {
        List<TipoConsulta> tipos = List.of(new TipoConsulta(), new TipoConsulta());
        when(tipoConsultaRepository.findAll(Sort.by("id"))).thenReturn(tipos);

        assertThat(servicio.listarTiposConsulta()).isSameAs(tipos);
        verify(tipoConsultaRepository).findAll(Sort.by("id"));
    }
}
