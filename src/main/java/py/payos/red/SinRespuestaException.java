package py.payos.red;

/**
 * Se agotó el tiempo de espera (timeout).
 *
 * <p><b>Atención:</b> no significa que la venta haya fallado, sino que NO SE SABE qué pasó. El
 * banco pudo aprobarla y perderse solo la respuesta. Por eso el POS debe enviar una reversa.</p>
 *
 * <p>Es una excepción "verificada": Java obliga a quien use el canal a decidir qué hacer.</p>
 */
public class SinRespuestaException extends Exception {
    private static final long serialVersionUID = 1L;

    public SinRespuestaException(String mensaje) {
        super(mensaje);
    }
}
