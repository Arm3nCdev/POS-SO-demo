package py.payos.modelo;

import java.time.LocalDate;
import java.util.List;

/**
 * Resultado de liquidar un lote: cuánto se vendió, cuánto se descuenta y cuánto cobra el comercio.
 *
 * @param lote          número de lote liquidado
 * @param fechaPago     fecha prevista de acreditación en la cuenta del comercio
 * @param detalle       una línea por venta
 * @param bruto         suma de las ventas
 * @param comision      suma de las comisiones del procesador
 * @param ivaComision   IVA cobrado sobre esas comisiones
 * @param neto          lo que finalmente recibe el comercio
 */
public record Liquidacion(int lote, LocalDate fechaPago, List<Linea> detalle,
                          long bruto, long comision, long ivaComision, long neto) {

    /** Cálculo individual de una venta. Siempre se cumple: neto = bruto − comisión − IVA. */
    public record Linea(String rrn, TipoTarjeta tipo, long bruto, long comision, long ivaComision, long neto) { }
}
