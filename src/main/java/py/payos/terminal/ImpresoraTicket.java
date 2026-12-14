package py.payos.terminal;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import py.payos.ConfiguracionComercio;
import py.payos.iso8583.CodigoRespuesta;
import py.payos.modelo.TotalesLote;
import py.payos.modelo.Transaccion;

/**
 * Arma el texto de los comprobantes para una impresora térmica de 58 mm, que entra en 32 columnas.
 *
 * <p>Solo da formato: no toma decisiones ni cambia datos. El número de tarjeta siempre se imprime
 * enmascarado. Este comprobante no reemplaza a la factura, que el comercio emite aparte.</p>
 */
final class ImpresoraTicket {
    private static final int ANCHO = 32;
    private static final String SEPARADOR = "-".repeat(ANCHO);
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private ImpresoraTicket() { }

    static String venta(Transaccion tx) {
        return operacion(tx, "COMPROBANTE DE VENTA", "APROBADA");
    }

    static String rechazo(Transaccion tx) {
        return operacion(tx, "OPERACIÓN RECHAZADA",
                CodigoRespuesta.desdeCodigo(tx.codigoRespuesta()).descripcion());
    }

    static String anulacion(Transaccion tx) {
        return operacion(tx, "COMPROBANTE DE ANULACIÓN", "ANULADA - IMPORTE DEVUELTO");
    }

    static String sinRespuesta(Transaccion tx, boolean reversaConfirmada) {
        return operacion(tx, "OPERACIÓN NO REALIZADA",
                reversaConfirmada ? "REVERSADA - NO SE COBRÓ" : "REVERSA PENDIENTE DE ENVÍO");
    }

    /**
     * Copia de un comprobante ya impreso (por ejemplo, si el cliente perdió el suyo). Lleva la marca
     * COPIA arriba y abajo, para que no se pueda presentar como un segundo pago.
     */
    static String copia(String original) {
        StringBuilder t = new StringBuilder();
        centrar(t, "***** COPIA *****");
        centrar(t, "REIMPRESO " + LocalDateTime.now().format(FECHA));
        t.append(SEPARADOR).append('\n');
        t.append(original).append('\n');
        t.append(SEPARADOR).append('\n');
        centrar(t, "***** COPIA *****");
        return t.toString().stripTrailing();
    }

    private static String operacion(Transaccion tx, String titulo, String resultado) {
        StringBuilder t = encabezado(titulo);
        fila(t, "FECHA", tx.fechaHora().format(FECHA));
        fila(t, "TERMINAL", ConfiguracionComercio.ID_TERMINAL);
        fila(t, "LOTE", String.format("%06d", tx.lote()));
        fila(t, "STAN", tx.stan());
        fila(t, "RRN", tx.rrn());
        t.append(SEPARADOR).append('\n');
        fila(t, "TARJETA", tx.panEnmascarado());
        fila(t, "TIPO", tx.tipoTarjeta().descripcion());
        fila(t, "LECTURA", tx.medio().descripcion());
        fila(t, "BANCO", tx.banco());
        if (tx.cuotas() > 1) {
            fila(t, "CUOTAS", String.valueOf(tx.cuotas()));
        }
        t.append(SEPARADOR).append('\n');
        fila(t, "TOTAL", "Gs. " + ConfiguracionComercio.formatearGuaranies(tx.monto()));
        if (!tx.codigoAutorizacion().isEmpty()) {
            fila(t, "AUTORIZACIÓN", tx.codigoAutorizacion());
        }
        if (!tx.codigoRespuesta().isEmpty()) {
            fila(t, "CÓDIGO", tx.codigoRespuesta());
        }
        t.append(SEPARADOR).append('\n');
        centrar(t, resultado);
        return pie(t);
    }

    static String cierre(int lote, TotalesLote totales) {
        StringBuilder t = encabezado("CIERRE DE LOTE");
        fila(t, "FECHA", LocalDateTime.now().format(FECHA));
        fila(t, "TERMINAL", ConfiguracionComercio.ID_TERMINAL);
        fila(t, "LOTE CERRADO", String.format("%06d", lote));
        t.append(SEPARADOR).append('\n');
        fila(t, "VENTAS (" + totales.cantidadVentas() + ")",
                ConfiguracionComercio.formatearGuaranies(totales.montoVentas()));
        fila(t, "ANULACIONES (" + totales.cantidadAnulaciones() + ")",
                "-" + ConfiguracionComercio.formatearGuaranies(totales.montoAnulaciones()));
        fila(t, "NETO Gs.", ConfiguracionComercio.formatearGuaranies(totales.neto()));
        t.append(SEPARADOR).append('\n');
        centrar(t, "TOTALES CONCILIADOS");
        centrar(t, "El pago se acredita después,");
        centrar(t, "al liquidar el lote.");
        return pie(t);
    }

    private static StringBuilder encabezado(String titulo) {
        StringBuilder t = new StringBuilder();
        centrar(t, ConfiguracionComercio.NOMBRE);
        centrar(t, ConfiguracionComercio.CIUDAD);
        t.append(SEPARADOR).append('\n');
        centrar(t, titulo);
        t.append(SEPARADOR).append('\n');
        return t;
    }

    private static String pie(StringBuilder t) {
        centrar(t, "NO VÁLIDO COMO FACTURA");
        centrar(t, "** SIMULACIÓN **");
        return t.toString().stripTrailing();
    }

    /** Escribe la etiqueta a la izquierda y el valor a la derecha. Si no entran, usa dos renglones. */
    private static void fila(StringBuilder t, String etiqueta, String valor) {
        int espacios = ANCHO - etiqueta.length() - valor.length();
        if (espacios < 1) {
            t.append(etiqueta).append('\n');
            espacios = Math.max(0, ANCHO - valor.length());
            t.append(" ".repeat(espacios)).append(valor).append('\n');
        } else {
            t.append(etiqueta).append(" ".repeat(espacios)).append(valor).append('\n');
        }
    }

    /** Centra un texto. Si es más ancho que el papel, lo corta por palabras en varios renglones. */
    private static void centrar(StringBuilder t, String texto) {
        String resto = texto;
        while (resto.length() > ANCHO) {
            int corte = resto.lastIndexOf(' ', ANCHO);
            corte = corte <= 0 ? ANCHO : corte;
            centrar(t, resto.substring(0, corte));
            resto = resto.substring(corte).strip();
        }
        t.append(" ".repeat((ANCHO - resto.length()) / 2)).append(resto).append('\n');
    }
}
