package co.edu.unal.apolo.presentacion;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import co.edu.unal.apolo.dominio.Canal;
import co.edu.unal.apolo.dominio.Categoria;
import co.edu.unal.apolo.dominio.Cliente;
import co.edu.unal.apolo.dominio.EstadoPqrs;
import co.edu.unal.apolo.dominio.Prioridad;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.TipoAutomatizacion;
import co.edu.unal.apolo.dominio.TipoConsulta;
import co.edu.unal.apolo.servicios.FiltroPqrs;
import co.edu.unal.apolo.servicios.PqrsService;
import co.edu.unal.apolo.servicios.ResumenPqrs;

@WebMvcTest(InicioController.class)
@WithMockUser(username = "operador1@pieldeazucar.co")
class InicioControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private PqrsService pqrsService;

    private Page<ResumenPqrs> pagina(List<ResumenPqrs> contenido) {
        return new PageImpl<>(contenido, PageRequest.of(0, 20), contenido.size());
    }

    @Test
    void laBandejaUsaBuscarConUnFiltroVacioPorDefecto() throws Exception {
        when(pqrsService.buscar(any(FiltroPqrs.class), anyString(), anyInt())).thenReturn(pagina(List.of()));

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(view().name("inicio"))
                .andExpect(model().attributeExists("pagina", "filtro"))
                .andExpect(model().attribute("usuario", "operador1@pieldeazucar.co"))
                .andExpect(model().attribute("hayFiltros", false));

        org.mockito.ArgumentCaptor<FiltroPqrs> captor = org.mockito.ArgumentCaptor.forClass(FiltroPqrs.class);
        verify(pqrsService).buscar(captor.capture(), eq("operador1@pieldeazucar.co"), eq(0));
        FiltroPqrs filtro = captor.getValue();
        org.assertj.core.api.Assertions.assertThat(filtro.q()).isNull();
        org.assertj.core.api.Assertions.assertThat(filtro.responsable()).isEqualTo(FiltroPqrs.Responsable.TODOS);
        org.assertj.core.api.Assertions.assertThat(filtro.orden()).isEqualTo(FiltroPqrs.Orden.VENCE);
    }

    @Test
    void pasaLosParametrosDeFiltroAlServicio() throws Exception {
        when(pqrsService.buscar(any(FiltroPqrs.class), anyString(), anyInt())).thenReturn(pagina(List.of()));

        mockMvc.perform(get("/")
                        .param("q", "  envío  ")
                        .param("categoria", "REACCIONES")
                        .param("prioridad", "CRITICA")
                        .param("estado", "PENDIENTE")
                        .param("automatizacion", "ATENCION_HUMANA")
                        .param("desde", "2026-10-01")
                        .param("hasta", "2026-10-31")
                        .param("responsable", "mios")
                        .param("orden", "prioridad")
                        .param("pagina", "2"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("hayFiltros", true));

        org.mockito.ArgumentCaptor<FiltroPqrs> captor = org.mockito.ArgumentCaptor.forClass(FiltroPqrs.class);
        verify(pqrsService).buscar(captor.capture(), eq("operador1@pieldeazucar.co"), eq(2));
        FiltroPqrs filtro = captor.getValue();
        org.assertj.core.api.Assertions.assertThat(filtro.q()).isEqualTo("envío");
        org.assertj.core.api.Assertions.assertThat(filtro.categoria()).isEqualTo(Categoria.REACCIONES);
        org.assertj.core.api.Assertions.assertThat(filtro.prioridad()).isEqualTo(Prioridad.CRITICA);
        org.assertj.core.api.Assertions.assertThat(filtro.estado()).isEqualTo(EstadoPqrs.PENDIENTE);
        org.assertj.core.api.Assertions.assertThat(filtro.automatizacion()).isEqualTo(TipoAutomatizacion.ATENCION_HUMANA);
        org.assertj.core.api.Assertions.assertThat(filtro.desde()).isEqualTo(LocalDate.of(2026, 10, 1));
        org.assertj.core.api.Assertions.assertThat(filtro.hasta()).isEqualTo(LocalDate.of(2026, 10, 31));
        org.assertj.core.api.Assertions.assertThat(filtro.responsable()).isEqualTo(FiltroPqrs.Responsable.MIOS);
        org.assertj.core.api.Assertions.assertThat(filtro.orden()).isEqualTo(FiltroPqrs.Orden.PRIORIDAD);
    }

    @Test
    void muestraClienteAsuntoCategoriaAutomatizacionPrioridadEstadoYPlazo() throws Exception {
        when(pqrsService.buscar(any(FiltroPqrs.class), anyString(), anyInt())).thenReturn(pagina(List.of(
                new ResumenPqrs(pqrs(2L, "Valentina Ortiz", Prioridad.CRITICA, EstadoPqrs.PENDIENTE), 4),
                new ResumenPqrs(pqrs(7L, "Camila Rojas", Prioridad.ALTA, EstadoPqrs.EN_ATENCION), -3))));

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Valentina Ortiz")))
                .andExpect(content().string(containsString("Reacciones o molestias con productos")))
                .andExpect(content().string(containsString("Atención humana")))
                .andExpect(content().string(containsString("Crítica")))
                .andExpect(content().string(containsString("Pendiente")))
                .andExpect(content().string(containsString("4 día(s) hábil(es)")))
                .andExpect(content().string(containsString("Vencida hace 3 día(s) hábil(es)")))
                .andExpect(content().string(containsString("/pqrs/2")));
    }

    @Test
    void siNoHayResultadosMuestraElMensajeYElBotonParaLimpiar() throws Exception {
        when(pqrsService.buscar(any(FiltroPqrs.class), anyString(), anyInt())).thenReturn(pagina(List.of()));

        mockMvc.perform(get("/").param("prioridad", "CRITICA"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No se encontraron casos con estos filtros")))
                .andExpect(content().string(containsString("Limpiar filtros")));
    }

    // M22c: la barra de filtros arranca abierta (atributo open) para que no quede oculta en pantallas anchas.
    @Test
    void laBarraDeFiltrosSeRenderizaAbierta() throws Exception {
        when(pqrsService.buscar(any(FiltroPqrs.class), anyString(), anyInt())).thenReturn(pagina(List.of()));

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<details class=\"filtros-plegable\" open")));
    }

    @Test
    void laColumnaAutomatizacionApareceComoEtiquetaYNoHayPestanas() throws Exception {
        when(pqrsService.buscar(any(FiltroPqrs.class), anyString(), anyInt())).thenReturn(pagina(List.of(
                new ResumenPqrs(pqrs(2L, "Valentina Ortiz", Prioridad.CRITICA, EstadoPqrs.PENDIENTE), 4))));

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<th>Automatización</th>")))
                .andExpect(content().string(containsString("etiqueta-sm")));
    }

    private Pqrs pqrs(Long id, String nombreCliente, Prioridad prioridad, EstadoPqrs estado) {
        Cliente cliente = new Cliente();
        cliente.setNombre(nombreCliente);
        TipoConsulta tipo = new TipoConsulta();
        tipo.setCategoria(Categoria.REACCIONES);
        tipo.setAutomatizacion(TipoAutomatizacion.ATENCION_HUMANA);
        Pqrs pqrs = new Pqrs();
        pqrs.setId(id);
        pqrs.setRadicado("PQRS-2026-00000" + id);
        pqrs.setAsunto("Asunto " + id);
        pqrs.setCanal(Canal.GMAIL);
        pqrs.setCliente(cliente);
        pqrs.setTipoConsulta(tipo);
        pqrs.setPrioridad(prioridad);
        pqrs.setEstado(estado);
        pqrs.setFechaLimite(LocalDate.of(2026, 11, 9));
        return pqrs;
    }
}
