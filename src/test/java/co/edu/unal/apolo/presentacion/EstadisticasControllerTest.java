package co.edu.unal.apolo.presentacion;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import co.edu.unal.apolo.seguridad.SeguridadConfig;
import co.edu.unal.apolo.servicios.EstadisticasEquipo;
import co.edu.unal.apolo.servicios.EstadisticasOperador;
import co.edu.unal.apolo.servicios.EstadisticasService;
import co.edu.unal.apolo.servicios.ReglaNegocioException;

/**
 * Pruebas de la pantalla de estadísticas (CU-06-HU-03): el Admin la ve (200), el Operador recibe 403 porque la
 * ruta cuelga de /operadores/** en SeguridadConfig, y un rango inválido muestra el mensaje en la misma vista.
 * Se importa SeguridadConfig para que la regla antMatcher aplique dentro del @WebMvcTest.
 */
@WebMvcTest(EstadisticasController.class)
@Import(SeguridadConfig.class)
class EstadisticasControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private EstadisticasService estadisticasService;

    @Test
    @WithMockUser(username = "paula@pieldeazucar.co", roles = "ADMIN")
    void elAdminVeLaPantallaDeEstadisticas() throws Exception {
        when(estadisticasService.calcular(any(), any())).thenReturn(equipo());

        mockMvc.perform(get("/operadores/estadisticas"))
                .andExpect(status().isOk())
                .andExpect(view().name("estadisticas"))
                .andExpect(model().attributeExists("estadisticas"));

        verify(estadisticasService).calcular(isNull(), isNull());
    }

    @Test
    @WithMockUser(username = "paula@pieldeazucar.co", roles = "ADMIN")
    void elRangoDeFechasSePasaAlServicio() throws Exception {
        when(estadisticasService.calcular(any(), any())).thenReturn(equipo());

        mockMvc.perform(get("/operadores/estadisticas")
                        .param("desde", "2026-10-01")
                        .param("hasta", "2026-10-31"))
                .andExpect(status().isOk())
                .andExpect(view().name("estadisticas"))
                .andExpect(model().attributeExists("estadisticas"));

        verify(estadisticasService).calcular(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31));
    }

    @Test
    @WithMockUser(username = "operador1@pieldeazucar.co", roles = "OPERADOR")
    void unOperadorNoPuedeVerLasEstadisticas() throws Exception {
        mockMvc.perform(get("/operadores/estadisticas"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "paula@pieldeazucar.co", roles = "ADMIN")
    void unRangoInvalidoMuestraElErrorYRecalculaPorDefecto() throws Exception {
        when(estadisticasService.calcular(
                eq(LocalDate.of(2026, 10, 31)), eq(LocalDate.of(2026, 10, 1))))
                .thenThrow(new ReglaNegocioException("La fecha inicial no puede ser posterior a la fecha final"));
        when(estadisticasService.calcular(isNull(), isNull())).thenReturn(equipo());

        mockMvc.perform(get("/operadores/estadisticas")
                        .param("desde", "2026-10-31")
                        .param("hasta", "2026-10-01"))
                .andExpect(status().isOk())
                .andExpect(view().name("estadisticas"))
                .andExpect(model().attributeExists("estadisticas"))
                .andExpect(model().attribute("mensajeError",
                        "La fecha inicial no puede ser posterior a la fecha final"));

        verify(estadisticasService).calcular(isNull(), isNull());
    }

    private static EstadisticasEquipo equipo() {
        EstadisticasOperador paula = new EstadisticasOperador("Paula", 5, 4, 3, 2, 1, 1, 2.5);
        EstadisticasOperador totales = new EstadisticasOperador("Totales del equipo", 5, 4, 3, 2, 1, 1, 2.5);
        return new EstadisticasEquipo(List.of(paula), totales,
                LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31));
    }
}
