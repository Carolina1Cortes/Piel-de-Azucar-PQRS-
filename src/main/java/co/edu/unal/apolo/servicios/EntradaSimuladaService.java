package co.edu.unal.apolo.servicios;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.TipoConsulta;
import co.edu.unal.apolo.persistencia.TipoConsultaRepository;

/**
 * Entrada simulada de correos (CU-01-HU-02, CU-01 sin internet): camino del simulador que delega la recepción en
 * {@link RecepcionCorreoService} y ofrece la lista de tipos de consulta para el formulario.
 */
@Service
public class EntradaSimuladaService {

    private final TipoConsultaRepository tipoConsultaRepository;
    private final RecepcionCorreoService recepcionCorreoService;

    public EntradaSimuladaService(TipoConsultaRepository tipoConsultaRepository,
                                  RecepcionCorreoService recepcionCorreoService) {
        this.tipoConsultaRepository = tipoConsultaRepository;
        this.recepcionCorreoService = recepcionCorreoService;
    }

    /** Tipos de consulta disponibles para clasificar el correo simulado. */
    @Transactional(readOnly = true)
    public List<TipoConsulta> listarTiposConsulta() {
        return tipoConsultaRepository.findAll(Sort.by("id"));
    }

    /**
     * Registra un correo simulado delegando en el servicio de recepción. El tipo de consulta es opcional: si es
     * {@code null}, la recepción lo clasifica automáticamente.
     */
    @Transactional
    public Pqrs registrarCorreoEntrante(String nombreCliente, String correoCliente, String asunto, String cuerpo,
                                        Long tipoConsultaId) {
        return recepcionCorreoService.recibir(nombreCliente, correoCliente, asunto, cuerpo, tipoConsultaId, null);
    }
}
