package py.payos.procesador;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import py.payos.ConfiguracionComercio;
import py.payos.modelo.Liquidacion;
import py.payos.modelo.TipoTarjeta;
import py.payos.modelo.Transaccion;

/**
 * Calcula cuánto recibe el comercio por sus ventas.
 *
 * <p>Ejemplo con una venta de 100.000 Gs. a crédito:</p>
 * <pre>
 *   Venta                        100.000
 *   Comisión 3 %                −  3.000
 *   IVA 10 % sobre la comisión  −    300
 *   Neto para el comercio         96.700
 * </pre>
 *
 * <p>El cálculo se hace venta por venta y después se suma, para que el total coincida siempre
 * con el detalle.</p>
 */
final class CalculadoraLiquidacion {
    private CalculadoraLiquidacion() { }

    static Liquidacion calcular(int lote, List<Transaccion> ventas) {
        List<Liquidacion.Linea> detalle = new ArrayList<>();
        long bruto = 0;
        long comision = 0;
        long iva = 0;
        for (Transaccion venta : ventas) {
            int tasa = venta.tipoTarjeta() == TipoTarjeta.CREDITO
                    ? ConfiguracionComercio.COMISION_CREDITO : ConfiguracionComercio.COMISION_DEBITO;
            long suComision = ConfiguracionComercio.porcentaje(venta.monto(), tasa);
            long suIva = ConfiguracionComercio.porcentaje(suComision, ConfiguracionComercio.IVA);
            detalle.add(new Liquidacion.Linea(venta.rrn(), venta.tipoTarjeta(), venta.monto(),
                    suComision, suIva, venta.monto() - suComision - suIva));
            bruto += venta.monto();
            comision += suComision;
            iva += suIva;
        }
        return new Liquidacion(lote, siguienteDiaHabil(LocalDate.now()), List.copyOf(detalle),
                bruto, comision, iva, bruto - comision - iva);
    }

    /**
     * Acreditación "T+1": un día hábil después. Es un supuesto del simulador, ya que el plazo real
     * depende del contrato. Saltea sábados y domingos, pero no contempla feriados.
     */
    private static LocalDate siguienteDiaHabil(LocalDate fecha) {
        LocalDate dia = fecha.plusDays(1);
        while (dia.getDayOfWeek() == DayOfWeek.SATURDAY || dia.getDayOfWeek() == DayOfWeek.SUNDAY) {
            dia = dia.plusDays(1);
        }
        return dia;
    }
}
