package py.payos.iso8583;

import static py.payos.iso8583.CampoIso.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import py.payos.ConfiguracionComercio;
import py.payos.modelo.MedioPago;
import py.payos.modelo.Tarjeta;
import py.payos.modelo.TotalesLote;

/**
 * Arma cada tipo de mensaje con los campos que le corresponden.
 *
 * <p>Reunirlos aquí permite responder de un vistazo: "¿qué lleva una compra?", "¿qué lleva una
 * reversa?".</p>
 */
public final class FabricaMensajes {
    private static final DateTimeFormatter FORMATO_HORA = DateTimeFormatter.ofPattern("HHmmss");
    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("MMdd");

    private FabricaMensajes() { }

    /**
     * MTI 0200: "¿Autorizás esta compra?". El PIN y los datos del chip se agregan después,
     * porque dependen del medio de pago.
     */
    public static MensajeIso compra(Tarjeta tarjeta, MedioPago medio, long monto, int cuotas,
                                    String stan, String rrn, int lote) {
        MensajeIso mensaje = base(TipoMensaje.COMPRA, stan, lote)
                .poner(PAN, tarjeta.pan())
                .poner(CODIGO_PROCESO, tarjeta.tipo().codigoProceso())
                .poner(MONTO, String.valueOf(monto))
                .poner(VENCIMIENTO, tarjeta.vencimiento())
                .poner(MODO_ENTRADA, medio.modoEntrada())
                .poner(RRN, rrn)
                .poner(MONEDA, ConfiguracionComercio.MONEDA);
        if (cuotas > 1) {
            mensaje.poner(CUOTAS, String.format("%02d", cuotas));
        }
        return mensaje;
    }

    /**
     * MTI 0420: "No supe qué pasó con esta compra: si la aprobaste, deshacela".
     * Es un aviso, por lo que se reintenta hasta que el procesador confirme.
     */
    public static MensajeIso reversa(MensajeIso original, String stanNuevo) {
        return deshacer(TipoMensaje.REVERSA, original, stanNuevo);
    }

    /** MTI 0400: "El cajero quiere anular esta compra aprobada". */
    public static MensajeIso anulacion(MensajeIso original, String stanNuevo, String autorizacion) {
        return deshacer(TipoMensaje.ANULACION, original, stanNuevo).poner(AUTORIZACION, autorizacion);
    }

    /**
     * Parte común de la reversa y la anulación. El mensaje lleva un STAN nuevo, porque es otro
     * mensaje, y el campo 90 indica cuál es el que se quiere deshacer.
     */
    private static MensajeIso deshacer(TipoMensaje tipo, MensajeIso original, String stanNuevo) {
        int lote = Integer.parseInt(original.obtener(LOTE));
        // Campo 90: MTI (4) + STAN (6) + fecha y hora (10) + dos códigos de institución (22 ceros).
        String referencia = original.tipo().codigo() + original.obtener(STAN)
                + original.obtener(FECHA) + original.obtener(HORA) + "0".repeat(22);
        return base(tipo, stanNuevo, lote)
                .copiar(original, PAN, CODIGO_PROCESO, MONTO, MODO_ENTRADA, RRN, MONEDA)
                .poner(DATOS_ORIGINALES, referencia);
    }

    /** MTI 0500: "Cierro la caja; estos son mis totales". */
    public static MensajeIso cierreLote(String stan, int lote, TotalesLote totales) {
        return base(TipoMensaje.CIERRE_LOTE, stan, lote).poner(TOTALES, totales.codificar());
    }

    /**
     * Respuesta a cualquier solicitud. Repite los campos que identifican la operación para que
     * el POS pueda emparejar la respuesta con lo que preguntó. No repite el número de tarjeta.
     */
    public static MensajeIso respuesta(MensajeIso solicitud, CodigoRespuesta codigo) {
        LocalDateTime ahora = LocalDateTime.now();
        return new MensajeIso(solicitud.tipo().respuesta())
                .copiar(solicitud, CODIGO_PROCESO, MONTO, STAN, RRN, ID_TERMINAL, ID_COMERCIO, MONEDA, LOTE)
                .poner(HORA, ahora.format(FORMATO_HORA))
                .poner(FECHA, ahora.format(FORMATO_FECHA))
                .poner(CODIGO_RESPUESTA, codigo.codigo());
    }

    /**
     * Copia sin PIN ni datos del chip, para guardarla por si hay que anular o reversar.
     * PCI DSS prohíbe conservar el PIN después de la autorización, incluso cifrado.
     */
    public static MensajeIso sinDatosSensibles(MensajeIso original) {
        return new MensajeIso(original.tipo())
                .copiar(original, PAN, CODIGO_PROCESO, MONTO, STAN, HORA, FECHA, MODO_ENTRADA,
                        RRN, ID_TERMINAL, ID_COMERCIO, MONEDA, LOTE);
    }

    /** Campos que lleva todo mensaje que sale del POS: quién lo manda, cuándo y en qué lote. */
    private static MensajeIso base(TipoMensaje tipo, String stan, int lote) {
        LocalDateTime ahora = LocalDateTime.now();
        return new MensajeIso(tipo)
                .poner(STAN, stan)
                .poner(HORA, ahora.format(FORMATO_HORA))
                .poner(FECHA, ahora.format(FORMATO_FECHA))
                .poner(ID_TERMINAL, ConfiguracionComercio.ID_TERMINAL)
                .poner(ID_COMERCIO, ConfiguracionComercio.ID_COMERCIO)
                .poner(LOTE, String.format("%06d", lote));
    }
}
