package py.payos.modelo;

import java.time.LocalDateTime;

/**
 * Registro de una venta.
 *
 * <p>Cada parte guarda SU PROPIO registro: el POS tiene un objeto y el procesador otro para la
 * misma venta. Es como en la realidad, y es lo que da sentido al cierre de lote: comparar las
 * dos versiones y verificar que coincidan.</p>
 */
public final class Transaccion {
    private final String stan;
    private final String rrn;
    private final int lote;
    private final long monto;
    private final int cuotas;
    private final MedioPago medio;
    private final TipoTarjeta tipoTarjeta;
    private final String panEnmascarado;
    private final String banco;
    private final LocalDateTime fechaHora;

    private EstadoTransaccion estado = EstadoTransaccion.ENVIADA;
    private String codigoRespuesta = "";
    private String codigoAutorizacion = "";

    /**
     * @param stan número de seguimiento que el POS asigna a cada mensaje (6 dígitos)
     * @param rrn  referencia única de la venta (12 dígitos), la que se usa en los reclamos
     */
    public Transaccion(String stan, String rrn, int lote, long monto, int cuotas, MedioPago medio,
                       TipoTarjeta tipoTarjeta, String panEnmascarado, String banco) {
        this.stan = stan;
        this.rrn = rrn;
        this.lote = lote;
        this.monto = monto;
        this.cuotas = cuotas;
        this.medio = medio;
        this.tipoTarjeta = tipoTarjeta;
        this.panEnmascarado = panEnmascarado;
        this.banco = banco;
        this.fechaHora = LocalDateTime.now();
    }

    /** Único lugar donde cambia el estado. Rechaza los saltos que no tienen sentido. */
    public void cambiarEstado(EstadoTransaccion nuevo) {
        if (!estado.puedePasarA(nuevo)) {
            throw new IllegalStateException("Transición no permitida: " + estado + " -> " + nuevo);
        }
        estado = nuevo;
    }

    /** Anota lo que respondió el banco y actualiza el estado según corresponda. */
    public void registrarRespuesta(String codigo, String autorizacion, boolean aprobada) {
        codigoRespuesta = codigo;
        codigoAutorizacion = autorizacion;
        cambiarEstado(aprobada ? EstadoTransaccion.AUTORIZADA : EstadoTransaccion.RECHAZADA);
    }

    public String stan() { return stan; }
    public String rrn() { return rrn; }
    public int lote() { return lote; }
    public long monto() { return monto; }
    public int cuotas() { return cuotas; }
    public MedioPago medio() { return medio; }
    public TipoTarjeta tipoTarjeta() { return tipoTarjeta; }
    public String panEnmascarado() { return panEnmascarado; }
    public String banco() { return banco; }
    public LocalDateTime fechaHora() { return fechaHora; }
    public EstadoTransaccion estado() { return estado; }
    public String codigoRespuesta() { return codigoRespuesta; }
    public String codigoAutorizacion() { return codigoAutorizacion; }
}
