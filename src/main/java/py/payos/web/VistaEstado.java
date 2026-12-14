package py.payos.web;

import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import py.payos.ConfiguracionComercio;
import py.payos.Simulador;
import py.payos.iso8583.CampoIso;
import py.payos.iso8583.CodigoRespuesta;
import py.payos.modelo.CuentaCliente;
import py.payos.modelo.Liquidacion;
import py.payos.modelo.TotalesLote;
import py.payos.modelo.Transaccion;
import py.payos.red.CanalSimulado;
import py.payos.red.EscenarioRed;
import py.payos.terminal.CodigoQr;
import py.payos.terminal.ResultadoOperacion;
import py.payos.terminal.TerminalPos;

/**
 * Elige qué datos se muestran en la página y con qué forma.
 *
 * <p>Es un filtro de seguridad: aquí se decide que el número completo de la tarjeta y el PIN
 * <b>nunca</b> salgan hacia el navegador. (La versión anterior enviaba los dos.)</p>
 */
final class VistaEstado {
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private VistaEstado() { }

    /** Foto completa del sistema. La página la pide después de cada operación. */
    static Map<String, Object> completa(Simulador simulador) {
        return mapa(
                "terminal", terminal(simulador.terminal()),
                "tarjetas", simulador.cuentas().stream().map(VistaEstado::cuenta).toList(),
                "operaciones", simulador.terminal().transacciones().stream()
                        .map(tx -> operacion(tx, simulador)).toList(),
                "mensajes", simulador.canal().bitacora().stream().map(VistaEstado::mensaje).toList(),
                "liquidaciones", simulador.procesador().liquidaciones().stream()
                        .map(VistaEstado::liquidacion).toList(),
                "escenario", simulador.canal().escenario().name(),
                "escenarios", Arrays.stream(EscenarioRed.values()).map(e -> mapa(
                        "id", e.name(), "nombre", e.nombre(), "explicacion", e.explicacion(),
                        "comoProbar", e.comoProbar())).toList());
    }

    static Map<String, Object> resultado(ResultadoOperacion r) {
        return mapa("exito", r.exito(), "codigo", r.codigo(), "mensaje", r.mensaje(), "comprobante", r.comprobante());
    }

    private static Map<String, Object> terminal(TerminalPos t) {
        TotalesLote totales = t.totalesActuales();
        CodigoQr qr = t.qrPendiente();
        return mapa(
                "id", ConfiguracionComercio.ID_TERMINAL,
                "comercio", ConfiguracionComercio.NOMBRE,
                "lote", t.loteActual(),
                "limiteSinPin", ConfiguracionComercio.LIMITE_SIN_PIN,
                "reversasPendientes", t.cantidadReversasPendientes(),
                "ventas", totales.montoVentas(),
                "anulaciones", totales.montoAnulaciones(),
                "neto", totales.neto(),
                "comprobante", t.ultimoComprobante(),
                "qr", qr == null ? null : mapa("id", qr.id(), "monto", qr.monto(), "contenido", qr.contenido()));
    }

    private static Map<String, Object> cuenta(CuentaCliente c) {
        return mapa(
                "id", c.tarjeta().id(),
                "etiqueta", c.tarjeta().etiqueta(),
                "titular", c.tarjeta().titular(),
                "marca", c.tarjeta().marca(),
                "banco", c.tarjeta().banco(),
                "tipo", c.tarjeta().tipo().name(),
                "numero", c.tarjeta().panEnmascarado(),
                "disponible", c.disponible(),
                "retenido", c.retenido());
    }

    private static Map<String, Object> operacion(Transaccion tx, Simulador simulador) {
        return mapa(
                "hora", tx.fechaHora().format(HORA),
                "rrn", tx.rrn(),
                "lote", tx.lote(),
                "monto", tx.monto(),
                "cuotas", tx.cuotas(),
                "medio", tx.medio().descripcion(),
                "tarjeta", tx.panEnmascarado(),
                "estadoPos", tx.estado().name(),
                "estadoProcesador", simulador.procesador().estadoDe(tx.rrn()).map(Enum::name).orElse("SIN REGISTRO"));
    }

    private static Map<String, Object> mensaje(CanalSimulado.Entrada e) {
        List<Map<String, Object>> campos = e.mensaje().campos().entrySet().stream()
                .map(c -> mapa("numero", c.getKey().numero(), "nombre", c.getKey().descripcion(),
                        "valor", explicar(c.getKey(), c.getValue()))).toList();
        return mapa(
                "hora", e.momento().format(HORA),
                "mti", e.mensaje().tipo().codigo(),
                "descripcion", e.mensaje().tipo().descripcion(),
                "haciaPos", e.haciaPos(),
                "entregado", e.entregado(),
                "campos", campos,
                "trama", e.mensaje().toString());
    }

    /** Agrega una traducción a los valores que, por sí solos, no se entienden. */
    private static String explicar(CampoIso campo, String valor) {
        return switch (campo) {
            case MONTO -> valor + "  →  Gs. " + ConfiguracionComercio.formatearGuaranies(Long.parseLong(valor));
            case CODIGO_RESPUESTA -> valor + "  →  " + CodigoRespuesta.desdeCodigo(valor).descripcion();
            default -> valor;
        };
    }

    private static Map<String, Object> liquidacion(Liquidacion l) {
        return mapa(
                "lote", l.lote(),
                "cantidad", l.detalle().size(),
                "bruto", l.bruto(),
                "comision", l.comision(),
                "iva", l.ivaComision(),
                "neto", l.neto(),
                "fechaPago", l.fechaPago().format(FECHA));
    }

    /** Arma un mapa con pares "clave, valor". A diferencia de Map.of, admite null y conserva el orden. */
    static Map<String, Object> mapa(Object... clavesYValores) {
        Map<String, Object> resultado = new LinkedHashMap<>();
        for (int i = 0; i < clavesYValores.length; i += 2) {
            resultado.put((String) clavesYValores[i], clavesYValores[i + 1]);
        }
        return resultado;
    }
}
