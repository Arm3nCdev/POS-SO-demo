package py.payos.modelo;

import java.util.Collection;

/**
 * Totales de control de un lote. Viajan en el campo 63 del mensaje de cierre (MTI 0500).
 *
 * <p>Regla contable: una venta anulada cuenta en LAS DOS columnas, porque primero se aprobó y
 * después se anuló. Así, el neto da cero:</p>
 * <pre>   Ventas 100.000 − Anulaciones 100.000 = Neto 0</pre>
 *
 * <p>La versión anterior sacaba la venta anulada de "ventas" y además la restaba, por lo que
 * el neto daba −100.000.</p>
 */
public record TotalesLote(int cantidadVentas, long montoVentas, int cantidadAnulaciones, long montoAnulaciones) {

    /** Suma las operaciones recibidas. Las rechazadas y las reversadas no mueven dinero. */
    public static TotalesLote calcular(Collection<Transaccion> transacciones) {
        int ventas = 0;
        int anulaciones = 0;
        long montoVentas = 0;
        long montoAnulaciones = 0;
        for (Transaccion tx : transacciones) {
            switch (tx.estado()) {
                case AUTORIZADA, LOTE_CERRADO, LIQUIDADA -> {
                    ventas++;
                    montoVentas += tx.monto();
                }
                case ANULADA -> {
                    ventas++;
                    montoVentas += tx.monto();
                    anulaciones++;
                    montoAnulaciones += tx.monto();
                }
                default -> { /* RECHAZADA, REVERSADA, etc.: no suman. */ }
            }
        }
        return new TotalesLote(ventas, montoVentas, anulaciones, montoAnulaciones);
    }

    public long neto() {
        return montoVentas - montoAnulaciones;
    }

    public boolean vacio() {
        return cantidadVentas == 0;
    }

    /** Convierte a 32 dígitos fijos: cantidad (4) + monto (12), para ventas y anulaciones. */
    public String codificar() {
        return String.format("%04d%012d%04d%012d",
                cantidadVentas, montoVentas, cantidadAnulaciones, montoAnulaciones);
    }

    /** Operación inversa de {@link #codificar()}: la usa el procesador al recibir el cierre. */
    public static TotalesLote decodificar(String texto) {
        if (!texto.matches("\\d{32}")) {
            throw new IllegalArgumentException("Los totales del lote deben tener 32 dígitos");
        }
        return new TotalesLote(
                Integer.parseInt(texto.substring(0, 4)),
                Long.parseLong(texto.substring(4, 16)),
                Integer.parseInt(texto.substring(16, 20)),
                Long.parseLong(texto.substring(20, 32)));
    }
}
