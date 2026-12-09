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
import java.time.LocalDateTime;

/**
 * Solicitud de un Operador para escalar o delegar un caso (CU-04-HU-03 y HU-04). Solo un Admin la resuelve:
 * al aceptarla ejecuta la acción real (con su nota) y al rechazarla el caso no cambia. Lleva control optimista
 * ({@link Version}) por si dos Admin la deciden a la vez.
 */
@Entity
@Table(name = "solicitud_caso")
public class SolicitudCaso {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pqrs_id", nullable = false)
    private Pqrs pqrs;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoSolicitud tipo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "solicitante_id", nullable = false)
    private Usuario solicitante;

    @Column(nullable = false, length = 1000)
    private String motivo;

    // Operador propuesto por el solicitante para una delegación; null si no sugirió a nadie o si es un escalamiento.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "operador_sugerido_id", nullable = true)
    private Usuario operadorSugerido;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoSolicitud estado;

    // Admin que aceptó o rechazó la solicitud; null mientras sigue pendiente.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resuelta_por_id", nullable = true)
    private Usuario resueltaPor;

    @Column(name = "nota_decision", nullable = true, length = 1000)
    private String notaDecision;

    @Column(name = "creada_en", nullable = false)
    private LocalDateTime creadaEn;

    @Column(name = "resuelta_en", nullable = true)
    private LocalDateTime resueltaEn;

    @Version
    @Column(nullable = false)
    private long version;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Pqrs getPqrs() {
        return pqrs;
    }

    public void setPqrs(Pqrs pqrs) {
        this.pqrs = pqrs;
    }

    public TipoSolicitud getTipo() {
        return tipo;
    }

    public void setTipo(TipoSolicitud tipo) {
        this.tipo = tipo;
    }

    public Usuario getSolicitante() {
        return solicitante;
    }

    public void setSolicitante(Usuario solicitante) {
        this.solicitante = solicitante;
    }

    public String getMotivo() {
        return motivo;
    }

    public void setMotivo(String motivo) {
        this.motivo = motivo;
    }

    public Usuario getOperadorSugerido() {
        return operadorSugerido;
    }

    public void setOperadorSugerido(Usuario operadorSugerido) {
        this.operadorSugerido = operadorSugerido;
    }

    public EstadoSolicitud getEstado() {
        return estado;
    }

    public void setEstado(EstadoSolicitud estado) {
        this.estado = estado;
    }

    public Usuario getResueltaPor() {
        return resueltaPor;
    }

    public void setResueltaPor(Usuario resueltaPor) {
        this.resueltaPor = resueltaPor;
    }

    public String getNotaDecision() {
        return notaDecision;
    }

    public void setNotaDecision(String notaDecision) {
        this.notaDecision = notaDecision;
    }

    public LocalDateTime getCreadaEn() {
        return creadaEn;
    }

    public void setCreadaEn(LocalDateTime creadaEn) {
        this.creadaEn = creadaEn;
    }

    public LocalDateTime getResueltaEn() {
        return resueltaEn;
    }

    public void setResueltaEn(LocalDateTime resueltaEn) {
        this.resueltaEn = resueltaEn;
    }

    public long getVersion() {
        return version;
    }

    public void setVersion(long version) {
        this.version = version;
    }
}
