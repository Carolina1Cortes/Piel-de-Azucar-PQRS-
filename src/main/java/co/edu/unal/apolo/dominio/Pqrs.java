package co.edu.unal.apolo.dominio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "pqrs")
public class Pqrs {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = true, length = 255)
    private String idExterno;

    // CU-02-HU-03: Message-ID del correo entrante de Gmail, usado para responder en el mismo hilo
    // (In-Reply-To / References). Solo lo fija el flujo IMAP con el Message-ID real; el simulador lo deja null.
    @Column(name = "referencia_hilo", nullable = true, length = 255)
    private String referenciaHilo;

    @Column(nullable = true, length = 30)
    private String radicado;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Canal canal;

    @Column(nullable = false)
    private LocalDateTime fechaLlegada;

    @Column(nullable = false, length = 300)
    private String asunto;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EstadoPqrs estado;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Prioridad prioridad;

    @Column(nullable = false)
    private LocalDate fechaLimite;

    @Column(nullable = true, length = 2000)
    private String descripcionSolucion;

    @Column(nullable = true)
    private LocalDateTime fechaResolucion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = true, length = 40)
    private CategoriaResolucion categoriaResolucion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cliente_id", nullable = false)
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tipo_consulta_id", nullable = false)
    private TipoConsulta tipoConsulta;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "responsable_id", nullable = true)
    private Usuario responsable;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resuelta_por_id", nullable = true)
    private Usuario resueltaPor;

    // CU-02-HU-04 (automatización supervisada): estado de la propuesta de automatización del caso. Null mientras
    // el caso no tenga propuesta; PENDIENTE al llegar un caso automatizable con plantilla activa; CONFIRMADA o
    // DESCARTADA tras la decisión del operador.
    @Enumerated(EnumType.STRING)
    @Column(name = "automatizacion_estado", nullable = true, length = 30)
    private EstadoAutomatizacion automatizacionEstado;

    // Plantilla activa propuesta para la respuesta automática; null si el caso no tiene propuesta.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "plantilla_propuesta_id", nullable = true)
    private PlantillaRespuesta plantillaPropuesta;

    // CU-03-HU-07: control optimista de concurrencia. Si dos operadores cargan el mismo
    // caso y ambos lo guardan, el segundo flush choca y Spring lanza
    // ObjectOptimisticLockingFailureException (la traduce ManejadorErrores a un mensaje claro).
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getIdExterno() {
        return idExterno;
    }

    public void setIdExterno(String idExterno) {
        this.idExterno = idExterno;
    }

    public String getReferenciaHilo() {
        return referenciaHilo;
    }

    public void setReferenciaHilo(String referenciaHilo) {
        this.referenciaHilo = referenciaHilo;
    }

    public String getRadicado() {
        return radicado;
    }

    public void setRadicado(String radicado) {
        this.radicado = radicado;
    }

    public Canal getCanal() {
        return canal;
    }

    public void setCanal(Canal canal) {
        this.canal = canal;
    }

    public LocalDateTime getFechaLlegada() {
        return fechaLlegada;
    }

    public void setFechaLlegada(LocalDateTime fechaLlegada) {
        this.fechaLlegada = fechaLlegada;
    }

    public String getAsunto() {
        return asunto;
    }

    public void setAsunto(String asunto) {
        this.asunto = asunto;
    }

    public EstadoPqrs getEstado() {
        return estado;
    }

    public void setEstado(EstadoPqrs estado) {
        this.estado = estado;
    }

    public Prioridad getPrioridad() {
        return prioridad;
    }

    public void setPrioridad(Prioridad prioridad) {
        this.prioridad = prioridad;
    }

    public LocalDate getFechaLimite() {
        return fechaLimite;
    }

    public void setFechaLimite(LocalDate fechaLimite) {
        this.fechaLimite = fechaLimite;
    }

    public String getDescripcionSolucion() {
        return descripcionSolucion;
    }

    public void setDescripcionSolucion(String descripcionSolucion) {
        this.descripcionSolucion = descripcionSolucion;
    }

    public LocalDateTime getFechaResolucion() {
        return fechaResolucion;
    }

    public void setFechaResolucion(LocalDateTime fechaResolucion) {
        this.fechaResolucion = fechaResolucion;
    }

    public CategoriaResolucion getCategoriaResolucion() {
        return categoriaResolucion;
    }

    public void setCategoriaResolucion(CategoriaResolucion categoriaResolucion) {
        this.categoriaResolucion = categoriaResolucion;
    }

    public Cliente getCliente() {
        return cliente;
    }

    public void setCliente(Cliente cliente) {
        this.cliente = cliente;
    }

    public TipoConsulta getTipoConsulta() {
        return tipoConsulta;
    }

    public void setTipoConsulta(TipoConsulta tipoConsulta) {
        this.tipoConsulta = tipoConsulta;
    }

    public Usuario getResponsable() {
        return responsable;
    }

    public void setResponsable(Usuario responsable) {
        this.responsable = responsable;
    }

    public Usuario getResueltaPor() {
        return resueltaPor;
    }

    public void setResueltaPor(Usuario resueltaPor) {
        this.resueltaPor = resueltaPor;
    }

    public EstadoAutomatizacion getAutomatizacionEstado() {
        return automatizacionEstado;
    }

    public void setAutomatizacionEstado(EstadoAutomatizacion automatizacionEstado) {
        this.automatizacionEstado = automatizacionEstado;
    }

    public PlantillaRespuesta getPlantillaPropuesta() {
        return plantillaPropuesta;
    }

    public void setPlantillaPropuesta(PlantillaRespuesta plantillaPropuesta) {
        this.plantillaPropuesta = plantillaPropuesta;
    }

    public long getVersion() {
        return version;
    }

    public void setVersion(long version) {
        this.version = version;
    }
}
