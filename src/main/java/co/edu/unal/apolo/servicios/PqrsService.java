package co.edu.unal.apolo.servicios;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import co.edu.unal.apolo.dominio.Adjunto;
import co.edu.unal.apolo.dominio.CategoriaResolucion;
import co.edu.unal.apolo.dominio.DireccionMensaje;
import co.edu.unal.apolo.dominio.EstadoAutomatizacion;
import co.edu.unal.apolo.dominio.EstadoPqrs;
import co.edu.unal.apolo.dominio.Mensaje;
import co.edu.unal.apolo.dominio.PasoProtocolo;
import co.edu.unal.apolo.dominio.PlantillaRespuesta;
import co.edu.unal.apolo.dominio.Pqrs;
import co.edu.unal.apolo.dominio.Prioridad;
import co.edu.unal.apolo.dominio.RegistroBitacora;
import co.edu.unal.apolo.dominio.Rol;
import co.edu.unal.apolo.dominio.TipoAccion;
import co.edu.unal.apolo.dominio.Usuario;
import co.edu.unal.apolo.integracion.CanalMensajeria;
import co.edu.unal.apolo.persistencia.BitacoraRepository;
import co.edu.unal.apolo.persistencia.MensajeRepository;
import co.edu.unal.apolo.persistencia.PqrsRepository;
import co.edu.unal.apolo.persistencia.UsuarioRepository;
import co.edu.unal.apolo.servicios.DetalleCaso.MensajeVista;
import co.edu.unal.apolo.servicios.DetalleCaso.OperadorDestino;
import co.edu.unal.apolo.servicios.DetalleCaso.PasoVista;
import co.edu.unal.apolo.servicios.DetalleCaso.ResolucionVista;
import co.edu.unal.apolo.servicios.DetalleCaso.RegistroVista;

/**
 * Casos de uso sobre PQRS: bandeja, detalle de un caso, tomar un caso (CU-03), enviar una respuesta manual (CU-03),
 * completar los pasos del protocolo crítico (CU-03), resolver un caso (CU-03) y agregar notas internas (CU-03).
 * Todas las acciones del operador quedan en la bitácora y todo cambio de estado deja su registro (E5-12).
 * Las notas internas viven solo en la bitácora: nunca forman parte de la conversación con la persona cliente (E5-11).
 */
@Service
public class PqrsService {

    private static final int LARGO_MAXIMO_ASUNTO = 300;
    /** Tamaño de página de la bandeja (CU-01-HU-03). */
    static final int TAMANO_PAGINA = 20;
    /** Igual al largo de {@code registro_bitacora.notas_internas}. */
    static final int LARGO_MAXIMO_NOTA = 2000;
    /** Igual al largo de {@code registro_bitacora.motivo}. */
    private static final int LARGO_MAXIMO_MOTIVO = 1000;

    private final PqrsRepository pqrsRepository;
    private final UsuarioRepository usuarioRepository;
    private final MensajeRepository mensajeRepository;
    private final BitacoraRepository bitacoraRepository;
    private final CanalMensajeria canal;
    private final DiasHabilesService diasHabiles;
    private final AdjuntoService adjuntoService;
    private final NotificacionService notificacionService;
    private final Clock reloj;

    public PqrsService(PqrsRepository pqrsRepository,
                       UsuarioRepository usuarioRepository,
                       MensajeRepository mensajeRepository,
                       BitacoraRepository bitacoraRepository,
                       CanalMensajeria canal,
                       DiasHabilesService diasHabiles,
                       AdjuntoService adjuntoService,
                       NotificacionService notificacionService,
                       Clock reloj) {
        this.pqrsRepository = pqrsRepository;
        this.usuarioRepository = usuarioRepository;
        this.mensajeRepository = mensajeRepository;
        this.bitacoraRepository = bitacoraRepository;
        this.canal = canal;
        this.diasHabiles = diasHabiles;
        this.adjuntoService = adjuntoService;
        this.notificacionService = notificacionService;
        this.reloj = reloj;
    }

    /** Bandeja: todas las PQRS o solo las críticas, ordenadas por fecha límite, con sus días hábiles restantes. */
    @Transactional(readOnly = true)
    public List<ResumenPqrs> listar(boolean soloCriticas) {
        List<Pqrs> casos = soloCriticas
                ? pqrsRepository.findByPrioridadConDetalle(Prioridad.CRITICA)
                : pqrsRepository.findAllConDetalle();
        return aResumen(casos);
    }

    /**
     * Búsqueda y bandeja por rol (CU-01-HU-03, CU-03-HU-08): aplica los filtros de {@code filtro} combinados con
     * AND y <b>siempre</b> la visibilidad por rol (un ADMIN ve todas las PQRS; un OPERADOR solo las que atiende
     * más las que no tienen responsable). Devuelve una página de {@link ResumenPqrs} de {@value #TAMANO_PAGINA}
     * filas con los días hábiles restantes calculados contra la fecha actual. Ver "Especificación de filtros".
     */
    @Transactional(readOnly = true)
    public Page<ResumenPqrs> buscar(FiltroPqrs filtro, String correoUsuario, int pagina) {
        FiltroPqrs efectivo = filtro == null ? FiltroPqrs.vacio() : filtro;
        Usuario usuario = buscarUsuario(correoUsuario);
        Specification<Pqrs> especificacion = visibilidadPorRol(usuario)
                .and(filtroResponsable(efectivo.responsable(), usuario))
                .and(texto(efectivo.q()))
                .and(igual("prioridad", efectivo.prioridad()))
                .and(igual("estado", efectivo.estado()))
                .and(igualEnTipoConsulta("categoria", efectivo.categoria()))
                .and(igualEnTipoConsulta("automatizacion", efectivo.automatizacion()))
                .and(rangoLlegada(efectivo.desde(), efectivo.hasta()))
                .and(ordenarPor(efectivo.orden()));
        int paginaSegura = Math.max(pagina, 0);
        // El orden va dentro de la especificación (query.orderBy) porque necesita expresiones CASE; por eso el
        // Pageable va sin Sort. La consulta de conteo de la paginación ignora el orden.
        Pageable pageable = PageRequest.of(paginaSegura, TAMANO_PAGINA);
        LocalDate hoy = LocalDate.now(reloj);
        return pqrsRepository.findAll(especificacion, pageable)
                .map(caso -> new ResumenPqrs(caso, diasHabiles.diasHabilesRestantes(hoy, caso.getFechaLimite())));
    }

    /** Visibilidad por rol: el ADMIN ve todo; el OPERADOR solo lo suyo más lo sin asignar (CU-03-HU-08). */
    private Specification<Pqrs> visibilidadPorRol(Usuario usuario) {
        if (usuario.getRol() == Rol.ADMIN) {
            return (raiz, consulta, cb) -> cb.conjunction();
        }
        return (raiz, consulta, cb) -> cb.or(
                cb.isNull(raiz.get("responsable")),
                cb.equal(raiz.get("responsable").get("id"), usuario.getId()));
    }

    /** Filtro por responsable: mis casos, los sin asignar, o todos los que ya puede ver (sin predicado extra). */
    private Specification<Pqrs> filtroResponsable(FiltroPqrs.Responsable responsable, Usuario usuario) {
        return switch (responsable) {
            case MIOS -> (raiz, consulta, cb) -> cb.equal(raiz.get("responsable").get("id"), usuario.getId());
            case SIN_ASIGNAR -> (raiz, consulta, cb) -> cb.isNull(raiz.get("responsable"));
            case TODOS -> (raiz, consulta, cb) -> cb.conjunction();
        };
    }

    /**
     * Búsqueda de texto sin tildes ni mayúsculas en radicado, asunto, nombre y correo del cliente. Pliega las
     * vocales acentuadas y la ñ con {@code TRANSLATE} de H2 para que "envio" encuentre "envío".
     */
    private Specification<Pqrs> texto(String q) {
        if (!StringUtils.hasText(q)) {
            return (raiz, consulta, cb) -> cb.conjunction();
        }
        String patron = "%" + plegar(q.strip().toLowerCase()) + "%";
        return (raiz, consulta, cb) -> {
            var cliente = raiz.<Object>get("cliente");
            return cb.or(
                    cb.like(plegado(cb, raiz.get("radicado")), patron),
                    cb.like(plegado(cb, raiz.get("asunto")), patron),
                    cb.like(plegado(cb, cliente.get("nombre")), patron),
                    cb.like(plegado(cb, cliente.get("correo")), patron));
        };
    }

    /** Expresión SQL que pasa la columna a minúsculas y le quita las tildes y la ñ (TRANSLATE de H2). */
    private jakarta.persistence.criteria.Expression<String> plegado(
            jakarta.persistence.criteria.CriteriaBuilder cb,
            jakarta.persistence.criteria.Expression<String> columna) {
        return cb.function("translate", String.class, cb.lower(columna),
                cb.literal("áéíóúüñ"), cb.literal("aeiouun"));
    }

    private static String plegar(String texto) {
        return texto.replace("á", "a").replace("é", "e").replace("í", "i").replace("ó", "o")
                .replace("ú", "u").replace("ü", "u").replace("ñ", "n");
    }

    /** Igualdad simple sobre un atributo de la PQRS; sin valor no añade predicado. */
    private <T> Specification<Pqrs> igual(String atributo, T valor) {
        if (valor == null) {
            return (raiz, consulta, cb) -> cb.conjunction();
        }
        return (raiz, consulta, cb) -> cb.equal(raiz.get(atributo), valor);
    }

    /** Igualdad sobre un atributo del tipo de consulta (categoría y automatización viven allí). */
    private <T> Specification<Pqrs> igualEnTipoConsulta(String atributo, T valor) {
        if (valor == null) {
            return (raiz, consulta, cb) -> cb.conjunction();
        }
        return (raiz, consulta, cb) -> cb.equal(raiz.get("tipoConsulta").get(atributo), valor);
    }

    /** Rango inclusivo sobre la fecha de llegada; cada extremo es opcional. */
    private Specification<Pqrs> rangoLlegada(LocalDate desde, LocalDate hasta) {
        return (raiz, consulta, cb) -> {
            List<jakarta.persistence.criteria.Predicate> predicados = new ArrayList<>();
            if (desde != null) {
                predicados.add(cb.greaterThanOrEqualTo(raiz.get("fechaLlegada"), desde.atStartOfDay()));
            }
            if (hasta != null) {
                predicados.add(cb.lessThanOrEqualTo(raiz.get("fechaLlegada"), hasta.atTime(LocalTime.MAX)));
            }
            return cb.and(predicados.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
    }

    /**
     * Orden de la bandeja, puesto dentro de la propia consulta ({@code query.orderBy}) porque necesita
     * expresiones CASE que {@code Sort} no sabe expresar. {@code vence}: las abiertas primero y las resueltas al
     * final, dentro de cada grupo por fecha límite ascendente. {@code prioridad}: Crítica &gt; Alta &gt; Media &gt;
     * Baja. {@code llegada}: las más recientes primero. Todos desempatan por id para que el orden sea estable
     * entre páginas. Esta "especificación" no filtra: solo fija el orden y devuelve un predicado verdadero.
     */
    private Specification<Pqrs> ordenarPor(FiltroPqrs.Orden orden) {
        return (raiz, consulta, cb) -> {
            List<jakarta.persistence.criteria.Order> ordenes = new ArrayList<>();
            switch (orden) {
                case VENCE -> {
                    jakarta.persistence.criteria.Expression<Integer> resueltaAlFinal = cb.<Integer>selectCase()
                            .when(cb.equal(raiz.get("estado"), EstadoPqrs.RESUELTA), 1)
                            .otherwise(0);
                    ordenes.add(cb.asc(resueltaAlFinal));
                    ordenes.add(cb.asc(raiz.get("fechaLimite")));
                    ordenes.add(cb.asc(raiz.get("id")));
                }
                case PRIORIDAD -> {
                    ordenes.add(cb.asc(rangoPrioridad(raiz, cb)));
                    ordenes.add(cb.asc(raiz.get("fechaLimite")));
                    ordenes.add(cb.asc(raiz.get("id")));
                }
                case LLEGADA -> {
                    ordenes.add(cb.desc(raiz.get("fechaLlegada")));
                    ordenes.add(cb.desc(raiz.get("id")));
                }
            }
            consulta.orderBy(ordenes);
            return cb.conjunction();
        };
    }

    /** Peso de la prioridad para ordenar de la más alta a la más baja (Crítica 0 … Baja 3). */
    private jakarta.persistence.criteria.Expression<Integer> rangoPrioridad(
            jakarta.persistence.criteria.Root<Pqrs> raiz,
            jakarta.persistence.criteria.CriteriaBuilder cb) {
        return cb.<Integer>selectCase()
                .when(cb.equal(raiz.get("prioridad"), Prioridad.CRITICA), 0)
                .when(cb.equal(raiz.get("prioridad"), Prioridad.ALTA), 1)
                .when(cb.equal(raiz.get("prioridad"), Prioridad.MEDIA), 2)
                .otherwise(3);
    }

    /** Mapea los casos a su resumen con los días hábiles restantes calculados contra la fecha actual. */
    private List<ResumenPqrs> aResumen(List<Pqrs> casos) {
        LocalDate hoy = LocalDate.now(reloj);
        return casos.stream()
                .map(caso -> new ResumenPqrs(caso, diasHabiles.diasHabilesRestantes(hoy, caso.getFechaLimite())))
                .toList();
    }

    @Transactional(readOnly = true)
    public Pqrs buscarPorId(Long id) {
        return pqrsRepository.findByIdConDetalle(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("PQRS", id));
    }

    /**
     * Archivo adjunto de un mensaje de un caso, para abrirlo desde la conversación. Respeta la misma visibilidad que
     * la pantalla del caso: un Operador solo abre los de casos que ve; un adjunto de otro caso se trata como inexistente.
     */
    @Transactional(readOnly = true)
    public AdjuntoDescargable descargarAdjunto(Long pqrsId, Long adjuntoId, String correoUsuario) {
        Pqrs pqrs = buscarPorId(pqrsId);
        Usuario usuario = buscarUsuario(correoUsuario);
        verificarVisibilidad(pqrs, usuario, pqrsId);
        return adjuntoService.descargarDeMensaje(pqrsId, adjuntoId);
    }

    /** Pantalla de un caso: conversación, bitácora y lo que el operador puede hacer sobre él. */
    @Transactional(readOnly = true)
    public DetalleCaso detalle(Long id, String correoUsuario) {
        Pqrs pqrs = buscarPorId(id);
        Usuario usuario = buscarUsuario(correoUsuario);
        verificarVisibilidad(pqrs, usuario, id);

        Map<Long, List<AdjuntoResumen>> adjuntosPorMensaje = adjuntoService.adjuntosPorMensaje(id);
        List<MensajeVista> mensajes = mensajeRepository.findByPqrsIdOrderByFechaAsc(id).stream()
                .map(m -> {
                    List<AdjuntoResumen> adjuntos = m.getId() == null
                            ? List.of() : adjuntosPorMensaje.getOrDefault(m.getId(), List.of());
                    return new MensajeVista(m.getFecha(), m.getDireccion(), m.getAsunto(), m.getCuerpo(),
                            m.isAutomatico(), m.getAutor() == null ? null : m.getAutor().getNombre(),
                            adjuntos.stream().map(AdjuntoResumen::nombre).toList(),
                            adjuntos.stream().map(AdjuntoResumen::id).toList());
                })
                .toList();
        List<RegistroVista> bitacora = bitacoraRepository.findByPqrsIdOrderByFechaAsc(id).stream()
                .map(r -> new RegistroVista(r.getFecha(), r.getAccion(),
                        r.getUsuario() == null ? null : r.getUsuario().getNombre(), motivoVisible(r),
                        r.getNotasInternas()))
                .toList();

        Optional<String> motivoRechazo = motivoRechazoRespuesta(pqrs, usuario);
        boolean puedeTomar = !usuario.isBloqueado()
                && pqrs.getEstado() == EstadoPqrs.PENDIENTE
                && pqrs.getResponsable() == null;
        int diasRestantes = diasHabiles.diasHabilesRestantes(LocalDate.now(reloj), pqrs.getFechaLimite());

        boolean critico = pqrs.getPrioridad() == Prioridad.CRITICA;
        List<PasoVista> protocolo = critico ? protocolo(id) : List.of();
        boolean puedeCompletarPasos = critico && motivoRechazoPaso(pqrs, usuario).isEmpty();

        boolean protocoloIncompleto = critico && protocolo.stream().anyMatch(paso -> !paso.completado());
        Optional<String> motivoNoResolver = motivoRechazoResolver(pqrs, usuario, protocoloIncompleto);
        ResolucionVista resolucion = pqrs.getEstado() == EstadoPqrs.RESUELTA ? resolucionVista(pqrs) : null;

        Optional<String> motivoEscalar = motivoRechazoEscalar(pqrs, usuario);
        Optional<String> motivoDelegar = motivoRechazoDelegar(pqrs, usuario);
        boolean puedeDelegar = motivoDelegar.isEmpty();
        List<OperadorDestino> operadoresDestino = puedeDelegar ? operadoresDestino(pqrs) : List.of();

        return new DetalleCaso(pqrs, mensajes, bitacora, diasRestantes, esCriticoSinAsignar(pqrs),
                puedeTomar, motivoRechazo.isEmpty(), motivoRechazo.orElse(null), protocolo, puedeCompletarPasos,
                motivoNoResolver.isEmpty(), motivoNoResolver.orElse(null), resolucion,
                motivoRechazoNota(pqrs, usuario).orElse(null), adjuntoService.tamanoMaximoLegible(pqrs.getCanal()),
                motivoEscalar.isEmpty(), motivoEscalar.orElse(null), puedeDelegar, motivoDelegar.orElse(null),
                operadoresDestino);
    }

    /**
     * El operador se autoasigna un caso pendiente: pasa a "En atención" (o "Atención inmediata" si es crítico),
     * queda como responsable (lo que desbloquea el envío en los casos críticos) y el cambio de estado
     * se registra en la bitácora.
     */
    @Transactional
    public Pqrs tomarCaso(Long pqrsId, String correoUsuario) {
        Pqrs pqrs = buscarPorId(pqrsId);
        Usuario usuario = buscarUsuario(correoUsuario);
        if (usuario.isBloqueado()) {
            throw new ReglaNegocioException("El operador está bloqueado y no puede tomar casos");
        }
        if (pqrs.getEstado() != EstadoPqrs.PENDIENTE || pqrs.getResponsable() != null) {
            throw new ReglaNegocioException("Solo se puede tomar un caso pendiente que nadie atiende");
        }
        pqrs.setResponsable(usuario);
        cambiarEstado(pqrs, usuario, pqrs.getPrioridad() == Prioridad.CRITICA
                ? EstadoPqrs.ATENCION_INMEDIATA
                : EstadoPqrs.EN_ATENCION, TipoAccion.CASO_TOMADO, null);
        return pqrs;
    }

    /**
     * Envía una respuesta manual a la persona cliente por el canal de mensajería y la deja en la conversación y en la bitácora.
     * Un caso crítico no admite respuesta mientras nadie lo haya tomado.
     */
    @Transactional
    public Mensaje enviarRespuesta(Long pqrsId, String correoUsuario, String asunto, String cuerpo) {
        return enviarRespuesta(pqrsId, correoUsuario, asunto, cuerpo, List.of());
    }

    /**
     * Igual que la anterior, pero con adjuntos JPG, PNG o PDF (CU-02-HU-02). Los adjuntos se validan contra el tamaño
     * máximo del canal del caso antes de guardar nada: si alguno no es válido, no se envía el mensaje.
     */
    @Transactional
    public Mensaje enviarRespuesta(Long pqrsId, String correoUsuario, String asunto, String cuerpo,
                                   List<ArchivoAdjunto> archivos) {
        if (cuerpo == null || cuerpo.isBlank()) {
            throw new ReglaNegocioException("El mensaje no puede estar vacío");
        }
        Pqrs pqrs = buscarPorId(pqrsId);
        Usuario usuario = buscarUsuario(correoUsuario);
        motivoRechazoRespuesta(pqrs, usuario).ifPresent(motivo -> {
            throw new ReglaNegocioException(motivo);
        });
        adjuntoService.validar(archivos, pqrs.getCanal());

        Mensaje mensaje = new Mensaje();
        mensaje.setPqrs(pqrs);
        mensaje.setFecha(LocalDateTime.now(reloj));
        mensaje.setAsunto(asuntoDeRespuesta(pqrs, asunto));
        mensaje.setCuerpo(cuerpo.strip());
        mensaje.setDireccion(DireccionMensaje.SALIENTE);
        mensaje.setAutomatico(false);
        mensaje.setAutor(usuario);
        mensajeRepository.save(mensaje);
        List<Adjunto> adjuntos = adjuntoService.guardar(mensaje, archivos);

        canal.enviar(mensaje, adjuntos);
        registrar(pqrs, usuario, TipoAccion.RESPUESTA_ENVIADA, detalleAdjuntos(adjuntos), null);
        return mensaje;
    }

    /**
     * Agrega una nota interna al caso. Queda solo en la bitácora (visible para el equipo) y no se envía
     * ni aparece en la conversación con la persona cliente. No cambia el estado del caso.
     */
    @Transactional
    public void agregarNotaInterna(Long pqrsId, String correoUsuario, String nota) {
        Pqrs pqrs = buscarPorId(pqrsId);
        Usuario usuario = buscarUsuario(correoUsuario);
        motivoRechazoNota(pqrs, usuario).ifPresent(motivo -> {
            throw new ReglaNegocioException(motivo);
        });
        registrar(pqrs, usuario, TipoAccion.NOTA_INTERNA, null, nota);
    }

    /**
     * Escala un caso (CU-03-HU-05): lo pasa a estado ESCALADA y sube su prioridad un nivel. La nota interna es
     * opcional. Un caso no se escala directamente: el Operador lo solicita y el Admin, que es la última instancia,
     * lo decide; este método lo ejecuta {@link SolicitudService} al aceptar la solicitud.
     */
    @Transactional
    public Pqrs escalarCaso(Long pqrsId, String correoUsuario, String nota) {
        Pqrs pqrs = buscarPorId(pqrsId);
        Usuario usuario = buscarUsuario(correoUsuario);
        exigirAdmin(usuario, "Solo un Admin puede escalar un caso, aceptando una solicitud de escalamiento.");
        motivoRechazoEscalar(pqrs, usuario).ifPresent(motivo -> {
            throw new ReglaNegocioException(motivo);
        });
        // Escalar sube la prioridad un nivel (tope: Crítica) y deja el cambio en la bitácora.
        Prioridad anterior = pqrs.getPrioridad();
        Prioridad nueva = anterior.siguiente();
        String cambio = pqrs.getEstado().getEtiqueta() + " → " + EstadoPqrs.ESCALADA.getEtiqueta();
        if (nueva != anterior) {
            pqrs.setPrioridad(nueva);
            cambio += " · Prioridad: " + anterior.getEtiqueta() + " → " + nueva.getEtiqueta();
        }
        cambiarEstado(pqrs, usuario, EstadoPqrs.ESCALADA, TipoAccion.ESCALADA, cambio, nota);
        notificacionService.notificarCasoEscalado(pqrs);
        return pqrs;
    }

    /**
     * Delega un caso a otro operador no bloqueado (CU-03-HU-06): cambia el responsable y deja el caso en
     * estado DELEGADA. No exige que el ejecutor sea el responsable actual, de modo que un admin u otro operador
     * habilitado puede sacar los casos abiertos de un operador bloqueado. El estado resultante es DELEGADA
     * (coherente con data.sql, donde la PQRS id 8 está en DELEGADA con un responsable asignado).
     */
    @Transactional
    public Pqrs delegarCaso(Long pqrsId, String correoUsuario, Long operadorDestinoId) {
        Pqrs pqrs = buscarPorId(pqrsId);
        Usuario usuario = buscarUsuario(correoUsuario);
        exigirAdmin(usuario, "Solo un Admin puede delegar un caso directamente. Solicita la delegación.");
        motivoRechazoDelegar(pqrs, usuario).ifPresent(motivo -> {
            throw new ReglaNegocioException(motivo);
        });
        Usuario destino = usuarioRepository.findById(operadorDestinoId)
                .orElseThrow(() -> new ReglaNegocioException("El operador destino no existe"));
        if (destino.isBloqueado()) {
            throw new ReglaNegocioException("No puedes delegar a un operador bloqueado");
        }
        if (pqrs.getResponsable() != null && pqrs.getResponsable().getId().equals(destino.getId())) {
            throw new ReglaNegocioException("El caso ya lo atiende ese operador");
        }
        pqrs.setResponsable(destino);
        cambiarEstado(pqrs, usuario, EstadoPqrs.DELEGADA, TipoAccion.DELEGADA,
                "Delegado a " + destino.getNombre(), null);
        notificacionService.notificarCasoDelegado(pqrs, destino);
        return pqrs;
    }

    /**
     * Confirma la automatización de un caso (CU-02-HU-04, automatización supervisada): envía la respuesta
     * propuesta (la plantilla activa con las variables reemplazadas) por el canal activo, deja el caso
     * {@code EN_ATENCION} a nombre de quien confirma y marca la propuesta como CONFIRMADA. <b>No</b> resuelve el
     * caso (resolver sigue exigiendo categoría y nota). Deja la decisión en la bitácora y marca leídas, para
     * todos, las notificaciones pendientes de ese caso. Rechaza si no hay propuesta pendiente o si el operador
     * está bloqueado o no ve el caso.
     */
    @Transactional
    public Pqrs confirmarAutomatizacion(Long pqrsId, String correoUsuario) {
        Pqrs pqrs = buscarPorId(pqrsId);
        Usuario usuario = buscarUsuario(correoUsuario);
        exigirDecisionDeAutomatizacion(pqrs, usuario);

        PlantillaRespuesta plantilla = pqrs.getPlantillaPropuesta();
        if (plantilla == null) {
            throw new ReglaNegocioException("La propuesta de automatización ya no tiene una plantilla asociada");
        }

        Mensaje mensaje = new Mensaje();
        mensaje.setPqrs(pqrs);
        mensaje.setFecha(LocalDateTime.now(reloj));
        mensaje.setAsunto(asuntoDeRespuesta(pqrs, notificacionService.personalizar(plantilla.getAsunto(), pqrs)));
        mensaje.setCuerpo(notificacionService.personalizar(plantilla.getCuerpo(), pqrs));
        mensaje.setDireccion(DireccionMensaje.SALIENTE);
        mensaje.setAutomatico(false);
        mensaje.setAutor(usuario);
        mensajeRepository.save(mensaje);
        canal.enviar(mensaje);

        pqrs.setResponsable(usuario);
        pqrs.setAutomatizacionEstado(EstadoAutomatizacion.CONFIRMADA);
        cambiarEstado(pqrs, usuario, EstadoPqrs.EN_ATENCION, TipoAccion.AUTOMATIZACION_CONFIRMADA,
                "Respuesta automática confirmada y enviada", null);
        notificacionService.resolverLasDelCaso(pqrsId);
        return pqrs;
    }

    /**
     * Descarta la automatización de un caso (CU-02-HU-04): no envía nada y deja el caso para atención manual,
     * con la propuesta marcada como DESCARTADA. Deja la decisión en la bitácora y marca leídas, para todos, las
     * notificaciones pendientes de ese caso. Rechaza si no hay propuesta pendiente o si el operador está
     * bloqueado o no ve el caso.
     */
    @Transactional
    public Pqrs descartarAutomatizacion(Long pqrsId, String correoUsuario) {
        Pqrs pqrs = buscarPorId(pqrsId);
        Usuario usuario = buscarUsuario(correoUsuario);
        exigirDecisionDeAutomatizacion(pqrs, usuario);

        pqrs.setAutomatizacionEstado(EstadoAutomatizacion.DESCARTADA);
        pqrsRepository.save(pqrs);
        registrar(pqrs, usuario, TipoAccion.AUTOMATIZACION_DESCARTADA,
                "Respuesta automática descartada; pasa a atención manual", null);
        notificacionService.resolverLasDelCaso(pqrsId);
        return pqrs;
    }

    /**
     * La respuesta automática propuesta de un caso (M22), con las variables ya reemplazadas, para mostrarla en la
     * pantalla del caso y precargarla al "Editar antes de enviar". Solo tiene valor cuando la propuesta sigue
     * PENDIENTE y conserva su plantilla; en cualquier otro caso devuelve vacío. Es de solo lectura y no aplica
     * las reglas de permiso (eso lo hacen confirmar/descartar); el controlador solo la muestra.
     */
    @Transactional(readOnly = true)
    public Optional<PropuestaAutomatizacion> propuestaAutomatizacion(Long pqrsId) {
        Pqrs pqrs = buscarPorId(pqrsId);
        if (pqrs.getAutomatizacionEstado() != EstadoAutomatizacion.PENDIENTE) {
            return Optional.empty();
        }
        PlantillaRespuesta plantilla = pqrs.getPlantillaPropuesta();
        if (plantilla == null) {
            return Optional.empty();
        }
        String asunto = asuntoDeRespuesta(pqrs, notificacionService.personalizar(plantilla.getAsunto(), pqrs));
        String cuerpo = notificacionService.personalizar(plantilla.getCuerpo(), pqrs);
        return Optional.of(new PropuestaAutomatizacion(plantilla.getId(), plantilla.getNombre(), asunto, cuerpo));
    }

    /**
     * Comprueba que se puede decidir la automatización: el operador no está bloqueado, ve el caso (visibilidad
     * por rol) y la propuesta sigue PENDIENTE. Si otra persona ya decidió, da un mensaje claro.
     */
    private void exigirDecisionDeAutomatizacion(Pqrs pqrs, Usuario usuario) {
        if (usuario.isBloqueado()) {
            throw new ReglaNegocioException("El operador está bloqueado y no puede decidir la automatización");
        }
        verificarVisibilidad(pqrs, usuario, pqrs.getId());
        if (pqrs.getAutomatizacionEstado() != EstadoAutomatizacion.PENDIENTE) {
            throw new ReglaNegocioException("La automatización de este caso ya fue decidida por otra persona");
        }
    }

    /**
     * Marca como completado un paso del protocolo de un caso crítico. Se guarda como registro de bitácora
     * (motivo = nombre del paso); no se puede desmarcar.
     */
    @Transactional
    public void completarPaso(Long pqrsId, String correoUsuario, PasoProtocolo paso) {
        Pqrs pqrs = buscarPorId(pqrsId);
        Usuario usuario = buscarUsuario(correoUsuario);
        motivoRechazoPaso(pqrs, usuario).ifPresent(motivo -> {
            throw new ReglaNegocioException(motivo);
        });
        if (pasosCompletados(pqrsId).containsKey(paso.name())) {
            throw new ReglaNegocioException("Ese paso ya se completó");
        }
        registrar(pqrs, usuario, TipoAccion.PASO_PROTOCOLO_COMPLETADO, paso.name(), null);
    }

    private Optional<String> motivoRechazoNota(Pqrs pqrs, Usuario usuario) {
        if (usuario.isBloqueado()) {
            return Optional.of("El operador está bloqueado y no puede agregar notas");
        }
        if (pqrs.getEstado() == EstadoPqrs.RESUELTA) {
            return Optional.of("El caso ya fue resuelto");
        }
        Usuario responsable = pqrs.getResponsable();
        if (responsable == null) {
            return Optional.of("Toma el caso antes de agregar notas internas");
        }
        if (!responsable.getId().equals(usuario.getId()) && usuario.getRol() != Rol.ADMIN) {
            return Optional.of("El caso lo atiende otra persona");
        }
        return Optional.empty();
    }

    private Optional<String> motivoRechazoEscalar(Pqrs pqrs, Usuario usuario) {
        if (usuario.isBloqueado()) {
            return Optional.of("El operador está bloqueado y no puede escalar casos");
        }
        if (pqrs.getEstado() == EstadoPqrs.RESUELTA) {
            return Optional.of("El caso ya fue resuelto");
        }
        Usuario responsable = pqrs.getResponsable();
        if (responsable == null) {
            return Optional.of("Toma el caso antes de escalarlo");
        }
        if (!responsable.getId().equals(usuario.getId()) && usuario.getRol() != Rol.ADMIN) {
            return Optional.of("El caso lo atiende otra persona");
        }
        return Optional.empty();
    }

    private Optional<String> motivoRechazoDelegar(Pqrs pqrs, Usuario usuario) {
        if (usuario.isBloqueado()) {
            return Optional.of("El operador está bloqueado y no puede delegar casos");
        }
        if (pqrs.getEstado() == EstadoPqrs.RESUELTA) {
            return Optional.of("El caso ya fue resuelto");
        }
        return Optional.empty();
    }

    /** Operadores no bloqueados a los que se puede delegar el caso, sin el responsable actual; nunca expone datos de clientes. */
    private List<OperadorDestino> operadoresDestino(Pqrs pqrs) {
        Long responsableId = pqrs.getResponsable() == null ? null : pqrs.getResponsable().getId();
        return usuarioRepository.findAll().stream()
                .filter(u -> !u.isBloqueado())
                .filter(u -> responsableId == null || !responsableId.equals(u.getId()))
                .map(u -> new OperadorDestino(u.getId(), u.getNombre()))
                .toList();
    }

    /**
     * Resuelve un caso: exige una categoría y una nota interna, lo pasa a "Resuelta", guarda quién y cuándo lo resolvió
     * y lo registra en la bitácora (motivo = categoría, notas internas = la nota). Un caso crítico solo se resuelve con
     * todos los pasos del protocolo completos. La nota es interna: no se envía a la persona cliente.
     * Un caso resuelto ya no admite respuestas.
     */
    @Transactional
    public Pqrs resolverCaso(Long pqrsId, String correoUsuario, CategoriaResolucion categoria, String nota) {
        if (categoria == null) {
            throw new ReglaNegocioException("Elige la categoría de la resolución");
        }
        if (nota == null || nota.isBlank()) {
            throw new ReglaNegocioException("Escribe la nota de resolución");
        }
        String notaLimpia = nota.strip();
        if (notaLimpia.length() > LARGO_MAXIMO_NOTA) {
            throw new ReglaNegocioException("La nota no puede superar " + LARGO_MAXIMO_NOTA + " caracteres");
        }
        Pqrs pqrs = buscarPorId(pqrsId);
        Usuario usuario = buscarUsuario(correoUsuario);
        boolean protocoloIncompleto = pqrs.getPrioridad() == Prioridad.CRITICA
                && pasosCompletados(pqrsId).size() < PasoProtocolo.values().length;
        motivoRechazoResolver(pqrs, usuario, protocoloIncompleto).ifPresent(motivo -> {
            throw new ReglaNegocioException(motivo);
        });

        pqrs.setCategoriaResolucion(categoria);
        pqrs.setDescripcionSolucion(notaLimpia);
        pqrs.setFechaResolucion(LocalDateTime.now(reloj));
        pqrs.setResueltaPor(usuario);
        cambiarEstado(pqrs, usuario, EstadoPqrs.RESUELTA, TipoAccion.CASO_RESUELTO, categoria.name(), notaLimpia);
        return pqrs;
    }

    private Optional<String> motivoRechazoResolver(Pqrs pqrs, Usuario usuario, boolean protocoloIncompleto) {
        if (usuario.isBloqueado()) {
            return Optional.of("El operador está bloqueado y no puede resolver casos");
        }
        if (pqrs.getEstado() == EstadoPqrs.RESUELTA) {
            return Optional.of("El caso ya fue resuelto");
        }
        Usuario responsable = pqrs.getResponsable();
        if (responsable == null) {
            return Optional.of("Toma el caso antes de resolverlo");
        }
        if (!responsable.getId().equals(usuario.getId()) && usuario.getRol() != Rol.ADMIN) {
            return Optional.of("El caso lo atiende otra persona");
        }
        if (protocoloIncompleto) {
            return Optional.of("Completa el protocolo crítico antes de resolver el caso");
        }
        return Optional.empty();
    }

    private ResolucionVista resolucionVista(Pqrs pqrs) {
        Usuario resueltaPor = pqrs.getResueltaPor();
        return new ResolucionVista(pqrs.getCategoriaResolucion(), pqrs.getDescripcionSolucion(),
                pqrs.getFechaResolucion(), resueltaPor == null ? null : resueltaPor.getNombre());
    }

    private Optional<String> motivoRechazoPaso(Pqrs pqrs, Usuario usuario) {
        if (usuario.isBloqueado()) {
            return Optional.of("El operador está bloqueado y no puede completar el protocolo");
        }
        if (pqrs.getPrioridad() != Prioridad.CRITICA) {
            return Optional.of("El protocolo solo aplica a casos críticos");
        }
        if (pqrs.getEstado() == EstadoPqrs.RESUELTA) {
            return Optional.of("El caso ya fue resuelto");
        }
        Usuario responsable = pqrs.getResponsable();
        if (responsable == null) {
            return Optional.of("Toma el caso antes de completar el protocolo");
        }
        if (!responsable.getId().equals(usuario.getId()) && usuario.getRol() != Rol.ADMIN) {
            return Optional.of("El caso lo atiende otra persona");
        }
        return Optional.empty();
    }

    private List<PasoVista> protocolo(Long pqrsId) {
        Map<String, RegistroBitacora> completados = pasosCompletados(pqrsId);
        return Arrays.stream(PasoProtocolo.values())
                .map(paso -> {
                    RegistroBitacora registro = completados.get(paso.name());
                    return registro == null
                            ? new PasoVista(paso, false, null, null)
                            : new PasoVista(paso, true, registro.getFecha(),
                                    registro.getUsuario() == null ? null : registro.getUsuario().getNombre());
                })
                .toList();
    }

    private Map<String, RegistroBitacora> pasosCompletados(Long pqrsId) {
        return bitacoraRepository.findByPqrsIdAndAccionOrderByFechaAsc(pqrsId, TipoAccion.PASO_PROTOCOLO_COMPLETADO)
                .stream()
                .filter(r -> r.getMotivo() != null)
                .collect(Collectors.toMap(RegistroBitacora::getMotivo, Function.identity(), (primero, otro) -> primero));
    }

    private String motivoVisible(RegistroBitacora registro) {
        if (registro.getAccion() == TipoAccion.PASO_PROTOCOLO_COMPLETADO && registro.getMotivo() != null) {
            return PasoProtocolo.valueOf(registro.getMotivo()).getEtiqueta();
        }
        if (registro.getAccion() == TipoAccion.CASO_RESUELTO && registro.getMotivo() != null) {
            return CategoriaResolucion.valueOf(registro.getMotivo()).getEtiqueta();
        }
        return registro.getMotivo();
    }

    private Optional<String> motivoRechazoRespuesta(Pqrs pqrs, Usuario usuario) {
        if (usuario.isBloqueado()) {
            return Optional.of("El operador está bloqueado y no puede responder");
        }
        if (pqrs.getEstado() == EstadoPqrs.RESUELTA) {
            return Optional.of("El caso ya fue resuelto");
        }
        if (esCriticoSinAsignar(pqrs)) {
            return Optional.of("Caso crítico: toma el caso antes de responder");
        }
        Usuario responsable = pqrs.getResponsable();
        boolean esDelOperador = responsable == null || responsable.getId().equals(usuario.getId());
        if (!esDelOperador && usuario.getRol() != Rol.ADMIN) {
            return Optional.of("El caso lo atiende otra persona");
        }
        return Optional.empty();
    }

    private boolean esCriticoSinAsignar(Pqrs pqrs) {
        return pqrs.getPrioridad() == Prioridad.CRITICA
                && pqrs.getResponsable() == null
                && pqrs.getEstado() != EstadoPqrs.RESUELTA;
    }

    /** Lo que queda en la bitácora sobre los adjuntos de una respuesta (nulo si no tiene). */
    private String detalleAdjuntos(List<Adjunto> adjuntos) {
        if (adjuntos == null || adjuntos.isEmpty()) {
            return null;
        }
        String texto = "Adjuntos: " + adjuntos.stream().map(Adjunto::getNombreArchivo).collect(Collectors.joining(", "));
        return texto.length() <= LARGO_MAXIMO_MOTIVO ? texto : texto.substring(0, LARGO_MAXIMO_MOTIVO);
    }

    private String asuntoDeRespuesta(Pqrs pqrs, String asunto) {
        String texto = asunto == null || asunto.isBlank() ? "Re: " + pqrs.getAsunto() : asunto.strip();
        return texto.length() <= LARGO_MAXIMO_ASUNTO ? texto : texto.substring(0, LARGO_MAXIMO_ASUNTO);
    }

    private Usuario buscarUsuario(String correo) {
        return usuarioRepository.findByCorreo(correo)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario", correo));
    }

    /** Exige que el usuario sea Admin; si no, lanza {@link ReglaNegocioException} con el mensaje dado (M19b). */
    private void exigirAdmin(Usuario usuario, String mensaje) {
        if (usuario.getRol() != Rol.ADMIN) {
            throw new ReglaNegocioException(mensaje);
        }
    }

    /**
     * Visibilidad por rol del detalle (CU-03-HU-08): un ADMIN ve cualquier caso; un OPERADOR solo los que le
     * corresponden (los que atiende o los que no tienen responsable). Si abre un caso ajeno se lanza
     * {@link RecursoNoEncontradoException} (404) para no revelar que el caso existe.
     */
    private void verificarVisibilidad(Pqrs pqrs, Usuario usuario, Long id) {
        if (usuario.getRol() == Rol.ADMIN) {
            return;
        }
        Usuario responsable = pqrs.getResponsable();
        if (responsable != null && !responsable.getId().equals(usuario.getId())) {
            throw new RecursoNoEncontradoException("PQRS", id);
        }
    }

    /**
     * Único punto por el que cambia el estado de un caso: valida la nota (si la acción la exige), aplica el
     * nuevo estado y deja el registro en la bitácora con fecha, usuario, acción y el cambio "anterior → nuevo".
     */
    private void cambiarEstado(Pqrs pqrs, Usuario usuario, EstadoPqrs nuevo, TipoAccion accion, String nota) {
        String cambio = pqrs.getEstado().getEtiqueta() + " → " + nuevo.getEtiqueta();
        cambiarEstado(pqrs, usuario, nuevo, accion, cambio, nota);
    }

    /** Igual que el anterior, pero con el detalle (motivo) que se guarda en la bitácora decidido por quien llama. */
    private void cambiarEstado(Pqrs pqrs, Usuario usuario, EstadoPqrs nuevo, TipoAccion accion, String motivo,
                               String nota) {
        validarNota(accion, nota);
        pqrs.setEstado(nuevo);
        pqrsRepository.save(pqrs);
        registrar(pqrs, usuario, accion, motivo, nota);
    }

    /**
     * Guarda un registro de bitácora. Si la acción exige nota interna ({@link TipoAccion#exigeNotaInterna()})
     * y no hay, lanza {@link ReglaNegocioException} sin guardar nada. Visible para las pruebas del paquete.
     */
    void registrar(Pqrs pqrs, Usuario usuario, TipoAccion accion, String motivo, String nota) {
        validarNota(accion, nota);
        String notaLimpia = nota == null || nota.isBlank() ? null : nota.strip();
        RegistroBitacora registro = new RegistroBitacora();
        registro.setMotivo(motivo);
        registro.setNotasInternas(notaLimpia);
        registro.setFecha(LocalDateTime.now(reloj));
        registro.setAccion(accion);
        registro.setPqrs(pqrs);
        registro.setUsuario(usuario);
        bitacoraRepository.save(registro);
    }

    private void validarNota(TipoAccion accion, String nota) {
        boolean hayNota = nota != null && !nota.isBlank();
        if (accion.exigeNotaInterna() && !hayNota) {
            throw new ReglaNegocioException("La nota interna es obligatoria para esta acción");
        }
        if (hayNota && nota.strip().length() > LARGO_MAXIMO_NOTA) {
            throw new ReglaNegocioException("La nota interna no puede superar " + LARGO_MAXIMO_NOTA + " caracteres");
        }
    }
}
