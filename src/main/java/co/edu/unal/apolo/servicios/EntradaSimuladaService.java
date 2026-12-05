package co.edu.unal.apolo.servicios;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.TipoConsulta;
import co.edu.unal.apolo.integracion.BuzonSimulado;
import co.edu.unal.apolo.integracion.CorreoEntrante;
import co.edu.unal.apolo.persistencia.PqrsRepository;
import co.edu.unal.apolo.persistencia.TipoConsultaRepository;

/**
 * Entrada simulada de correos (CU-01-HU-02, CU-01-HU-04, sin internet): camino del simulador. Para que el
 * simulador recorra <b>el mismo camino que Gmail</b> (M14), ya no crea la PQRS directamente: deposita un
 * {@link CorreoEntrante} en el {@link BuzonSimulado} con un identificador propio ({@code simulado-<uuid>}) y pide
 * de inmediato a {@link RecepcionProgramadaService} que procese la bandeja, igual que haría la pasada programada
 * al leer de Gmail. Así la clasificación, el plazo, la deduplicación, el filtro de remitentes automáticos y el
 * acuse de recibo son exactamente los mismos en los dos modos.
 */
@Service
public class EntradaSimuladaService {

    private final TipoConsultaRepository tipoConsultaRepository;
    private final BuzonSimulado buzon;
    private final RecepcionProgramadaService recepcionProgramadaService;
    private final PqrsRepository pqrsRepository;

    public EntradaSimuladaService(TipoConsultaRepository tipoConsultaRepository,
                                  BuzonSimulado buzon,
                                  RecepcionProgramadaService recepcionProgramadaService,
                                  PqrsRepository pqrsRepository) {
        this.tipoConsultaRepository = tipoConsultaRepository;
        this.buzon = buzon;
        this.recepcionProgramadaService = recepcionProgramadaService;
        this.pqrsRepository = pqrsRepository;
    }

    /** Tipos de consulta disponibles; el simulador los muestra como referencia del catálogo. */
    @Transactional(readOnly = true)
    public List<TipoConsulta> listarTiposConsulta() {
        return tipoConsultaRepository.findAll(Sort.by("id"));
    }

    /**
     * Registra un correo simulado depositándolo en la bandeja en memoria y procesándolo por el mismo camino que
     * Gmail. Devuelve la PQRS recién creada buscándola por el identificador del correo. El tipo de consulta se
     * clasifica automáticamente, igual que un correo real que llega por IMAP: el correo entrante no trae un tipo
     * elegido a mano, y el operador puede corregirlo luego en el caso.
     */
    @Transactional
    public Pqrs registrarCorreoEntrante(String nombreCliente, String correoCliente, String asunto, String cuerpo) {
        String messageId = "simulado-" + UUID.randomUUID();
        CorreoEntrante correo = new CorreoEntrante(messageId, nombreCliente, correoCliente, asunto, cuerpo,
                null, null);
        buzon.depositar(correo);
        recepcionProgramadaService.procesarCorreosNuevos();
        return pqrsRepository.findByIdExterno(messageId)
                .orElseThrow(() -> new ReglaNegocioException(
                        "No se pudo registrar el correo simulado; revisa que los datos estén completos."));
    }
}
