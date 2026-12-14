package py.payos.terminal;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import py.payos.ConfiguracionComercio;
import py.payos.iso8583.CampoIso;
import py.payos.iso8583.CodigoRespuesta;
import py.payos.iso8583.FabricaMensajes;
import py.payos.iso8583.MensajeIso;
import py.payos.iso8583.TlvEmv;
import py.payos.modelo.EstadoTransaccion;
import py.payos.modelo.MedioPago;
import py.payos.modelo.Tarjeta;
import py.payos.modelo.TipoTarjeta;
import py.payos.modelo.TotalesLote;
import py.payos.modelo.Transaccion;
import py.payos.red.CanalComunicacion;
import py.payos.red.SinRespuestaException;
import py.payos.seguridad.BloquePin;
import py.payos.seguridad.CriptogramaEmv;

/**
 * La terminal de cobro (POS) que está sobre el mostrador del comercio.
 *
 * <p>Recorrido de una venta:</p>
 * <pre>
 *   1. Valida los datos cargados por el cajero.
 *   2. Si quedó alguna reversa sin entregar, la envía ANTES de vender.
 *   3. Arma la trama 0200, con el PIN cifrado y el criptograma del chip.
 *   4. La envía y espera.
 *        ├─ Llega respuesta  → aprobada o rechazada → imprime.
 *        └─ No llega nada    → reversa automática 0420 → imprime.
 * </pre>
 *
 * <p>La terminal nunca consulta saldos ni PIN correctos: solo conoce lo que le contestan.</p>
 */
public final class TerminalPos {
    /** Una reversa que todavía no fue confirmada, junto con la venta a la que pertenece. */
    private record ReversaPendiente(MensajeIso mensaje, Transaccion transaccion) { }

    private final CanalComunicacion canal;
    private final List<Transaccion> transacciones = new ArrayList<>();

    /** Solicitudes aprobadas, guardadas sin PIN ni datos del chip, por si hay que anular. */
    private final Map<String, MensajeIso> originales = new HashMap<>();

    /**
     * Cola de guardado y reenvío (SAF, Store And Forward). Una reversa no se puede perder: si lo
     * hiciera, el cliente quedaría con su dinero retenido por una compra que no se concretó.
     * Simplificación: está en memoria; un POS real la graba para que sobreviva a un corte de luz.
     */
    private final Deque<ReversaPendiente> reversasPendientes = new ArrayDeque<>();

    private int ultimoStan = 100;
    private int loteActual = 1;
    private CodigoQr qrPendiente;
    private String ultimoComprobante = "";

    public TerminalPos(CanalComunicacion canal) {
        this.canal = canal;
    }

    // ------------------------------------------------------------------ Venta con tarjeta

    /**
     * Cobra con chip, sin contacto o banda.
     *
     * @param pin    lo digitado por el cliente; puede ser {@code null} si el medio no lo pide
     * @param cuotas 1 = al contado; más de 1 solo con tarjeta de crédito
     */
    public ResultadoOperacion vender(Tarjeta tarjeta, MedioPago medio, long monto, String pin, int cuotas) {
        if (medio == MedioPago.QR) {
            return ResultadoOperacion.error("EL PAGO CON QR SE INICIA GENERANDO EL CÓDIGO");
        }
        if (!montoValido(monto)) {
            return ResultadoOperacion.error("IMPORTE INVÁLIDO");
        }
        if (cuotas < 1 || cuotas > ConfiguracionComercio.CUOTAS_MAXIMAS) {
            return ResultadoOperacion.error("CANTIDAD DE CUOTAS INVÁLIDA");
        }
        if (cuotas > 1 && tarjeta.tipo() != TipoTarjeta.CREDITO) {
            return ResultadoOperacion.error("LAS CUOTAS SON SOLO PARA CRÉDITO");
        }
        boolean pidePin = medio.requierePin(monto);
        if (pidePin && !BloquePin.formatoValido(pin)) {
            return ResultadoOperacion.error("INGRESE UN PIN DE 4 A 6 DÍGITOS");
        }
        return cobrar(tarjeta, medio, monto, pidePin ? pin : null, cuotas);
    }

    private static boolean montoValido(long monto) {
        return monto > 0 && monto <= ConfiguracionComercio.MONTO_MAXIMO;
    }

    /** Parte común a todas las ventas, incluso las de QR. */
    private ResultadoOperacion cobrar(Tarjeta tarjeta, MedioPago medio, long monto, String pin, int cuotas) {
        if (!enviarReversasPendientes()) {
            return ResultadoOperacion.error("SIN CONEXIÓN: HAY UNA REVERSA PENDIENTE");
        }

        String stan = siguienteStan();
        String rrn = generarRrn(stan);
        MensajeIso solicitud = FabricaMensajes.compra(tarjeta, medio, monto, cuotas, stan, rrn, loteActual);
        if (pin != null) {
            String ksn = BloquePin.armarKsn(Integer.parseInt(stan));
            solicitud.poner(CampoIso.BLOQUE_PIN, BloquePin.cifrar(pin, tarjeta.pan(), ksn))
                    .poner(CampoIso.KSN, ksn);
        }
        if (medio.generaCriptograma()) {
            solicitud.poner(CampoIso.DATOS_EMV, leerChip(tarjeta, monto));
        }

        Transaccion tx = new Transaccion(stan, rrn, loteActual, monto, cuotas, medio, tarjeta.tipo(),
                tarjeta.panEnmascarado(), tarjeta.banco());
        transacciones.add(tx);

        MensajeIso respuesta;
        try {
            respuesta = transmitir(solicitud);
        } catch (SinRespuestaException e) {
            return resolverSinRespuesta(tx, solicitud);
        }

        CodigoRespuesta codigo = CodigoRespuesta.desdeCodigo(respuesta.obtener(CampoIso.CODIGO_RESPUESTA));
        if (codigo != CodigoRespuesta.APROBADA) {
            tx.registrarRespuesta(codigo.codigo(), "", false);
            return terminar(false, codigo, codigo.descripcion(), ImpresoraTicket.rechazo(tx));
        }
        tx.registrarRespuesta(codigo.codigo(), respuesta.obtener(CampoIso.AUTORIZACION), true);
        originales.put(rrn, FabricaMensajes.sinDatosSensibles(solicitud));
        return terminar(true, codigo, "APROBADA - AUT. " + tx.codigoAutorizacion(), ImpresoraTicket.venta(tx));
    }

    /** Le pide al chip su criptograma y lo prepara para el campo 55. La terminal no puede validarlo. */
    private static String leerChip(Tarjeta tarjeta, long monto) {
        String numeroImpredecible = CriptogramaEmv.nuevoNumeroImpredecible();
        int contador = tarjeta.iniciarOperacionChip();
        Map<String, String> etiquetas = new LinkedHashMap<>();
        etiquetas.put("9F26", tarjeta.generarArqc(monto, numeroImpredecible, contador));
        etiquetas.put("9F27", "80"); // 80 = "es un ARQC, consultar al banco en línea"
        etiquetas.put("9F36", String.format("%04X", contador));
        etiquetas.put("9F37", numeroImpredecible);
        return TlvEmv.codificar(etiquetas);
    }

    // ------------------------------------------------------------------ Reversa automática

    /** No se sabe si el banco aprobó. Regla de oro: ante la duda, deshacer la operación. */
    private ResultadoOperacion resolverSinRespuesta(Transaccion tx, MensajeIso solicitud) {
        tx.cambiarEstado(EstadoTransaccion.REVERSA_PENDIENTE);
        MensajeIso reversa = FabricaMensajes.reversa(solicitud, siguienteStan());
        reversasPendientes.add(new ReversaPendiente(reversa, tx));

        boolean confirmada = enviarReversasPendientes();
        ultimoComprobante = ImpresoraTicket.sinRespuesta(tx, confirmada);
        String mensaje = confirmada
                ? "SIN RESPUESTA: REVERSADA, NO SE COBRÓ"
                : "SIN CONEXIÓN: LA REVERSA QUEDÓ PENDIENTE";
        return new ResultadoOperacion(false, "", mensaje, ultimoComprobante);
    }

    /**
     * Intenta entregar todas las reversas guardadas, de la más antigua a la más nueva. Cada una
     * sale de la cola recién cuando el procesador la confirma.
     *
     * @return {@code true} si la cola quedó vacía
     */
    public boolean enviarReversasPendientes() {
        while (!reversasPendientes.isEmpty()) {
            ReversaPendiente pendiente = reversasPendientes.peek();
            try {
                MensajeIso respuesta = transmitir(pendiente.mensaje());
                if (!fueAprobada(respuesta)) {
                    return false;
                }
            } catch (SinRespuestaException e) {
                return false;
            }
            pendiente.transaccion().cambiarEstado(EstadoTransaccion.REVERSADA);
            reversasPendientes.remove();
        }
        return true;
    }

    // ------------------------------------------------------------------ Pago con QR

    /** Muestra un QR en pantalla. Solo hay uno activo: generar otro invalida el anterior. */
    public ResultadoOperacion generarQr(long monto) {
        if (!montoValido(monto)) {
            return ResultadoOperacion.error("IMPORTE INVÁLIDO");
        }
        qrPendiente = CodigoQr.generar("QR" + siguienteStan(), monto);
        return new ResultadoOperacion(true, "", "ESCANEE EL CÓDIGO QR", "");
    }

    /**
     * El cliente confirmó el pago en la aplicación de su banco.
     *
     * <p>Simplificación: en la realidad el aviso llega al POS desde el procesador. Aquí la venta
     * recorre el mismo camino que una tarjeta, con modo de lectura 03 (código QR). El importe se
     * toma del código generado y nunca del teléfono, para que el cliente no pueda cambiarlo.</p>
     */
    public ResultadoOperacion pagarQr(String idQr, Tarjeta medioDelCliente) {
        CodigoQr qr = qrPendiente;
        if (qr == null || !qr.id().equals(idQr)) {
            return ResultadoOperacion.error("EL CÓDIGO QR YA NO ESTÁ ACTIVO");
        }
        qrPendiente = null; // Un solo uso, cualquiera sea el resultado.
        if (qr.vencido()) {
            return ResultadoOperacion.error("EL CÓDIGO QR VENCIÓ");
        }
        return cobrar(medioDelCliente, MedioPago.QR, qr.monto(), null, 1);
    }

    public void cancelarQr() {
        qrPendiente = null;
    }

    // ------------------------------------------------------------------ Anulación

    /**
     * Anula una venta aprobada del lote abierto (0400). Después del cierre ya no es posible: se
     * debe gestionar una devolución, que no está incluida en el simulador.
     *
     * <p>Si no llega respuesta, la venta sigue vigente en el POS y se puede reintentar sin riesgo,
     * porque el procesador no devuelve el dinero dos veces.</p>
     */
    public ResultadoOperacion anular(String rrn) {
        Transaccion tx = transacciones.stream().filter(t -> t.rrn().equals(rrn)).findFirst().orElse(null);
        if (tx == null) {
            return ResultadoOperacion.error("OPERACIÓN NO ENCONTRADA");
        }
        if (!tx.estado().puedePasarA(EstadoTransaccion.ANULADA)) {
            return ResultadoOperacion.error("NO SE PUEDE ANULAR: ESTADO " + tx.estado());
        }
        if (!enviarReversasPendientes()) {
            return ResultadoOperacion.error("SIN CONEXIÓN: HAY UNA REVERSA PENDIENTE");
        }
        MensajeIso solicitud = FabricaMensajes.anulacion(
                originales.get(rrn), siguienteStan(), tx.codigoAutorizacion());
        try {
            MensajeIso respuesta = transmitir(solicitud);
            CodigoRespuesta codigo = CodigoRespuesta.desdeCodigo(respuesta.obtener(CampoIso.CODIGO_RESPUESTA));
            if (codigo != CodigoRespuesta.APROBADA) {
                return new ResultadoOperacion(false, codigo.codigo(), codigo.descripcion(), "");
            }
            tx.cambiarEstado(EstadoTransaccion.ANULADA);
            originales.remove(rrn);
            return terminar(true, codigo, "VENTA ANULADA", ImpresoraTicket.anulacion(tx));
        } catch (SinRespuestaException e) {
            return ResultadoOperacion.error("SIN RESPUESTA: REINTENTE LA ANULACIÓN");
        }
    }

    // ------------------------------------------------------------------ Cierre de lote

    /**
     * Cierre de caja (0500): envía los totales y, si el procesador coincide, abre un lote nuevo.
     * Cerrar el lote NO acredita el dinero: eso ocurre después, en la liquidación.
     */
    public ResultadoOperacion cerrarLote() {
        if (!enviarReversasPendientes()) {
            return ResultadoOperacion.error("SIN CONEXIÓN: HAY UNA REVERSA PENDIENTE");
        }
        TotalesLote totales = totalesActuales();
        if (totales.vacio()) {
            return ResultadoOperacion.error("EL LOTE NO TIENE VENTAS");
        }
        try {
            MensajeIso respuesta = transmitir(FabricaMensajes.cierreLote(siguienteStan(), loteActual, totales));
            CodigoRespuesta codigo = CodigoRespuesta.desdeCodigo(respuesta.obtener(CampoIso.CODIGO_RESPUESTA));
            if (codigo != CodigoRespuesta.APROBADA) {
                return new ResultadoOperacion(false, codigo.codigo(), codigo.descripcion(), "");
            }
            delLoteActual().stream()
                    .filter(tx -> tx.estado() == EstadoTransaccion.AUTORIZADA)
                    .forEach(tx -> tx.cambiarEstado(EstadoTransaccion.LOTE_CERRADO));
            originales.clear(); // Ya no se pueden anular: no hay motivo para conservar los números.
            int cerrado = loteActual++;
            qrPendiente = null;
            return terminar(true, codigo, "LOTE " + cerrado + " CERRADO", ImpresoraTicket.cierre(cerrado, totales));
        } catch (SinRespuestaException e) {
            return ResultadoOperacion.error("SIN RESPUESTA: REINTENTE EL CIERRE");
        }
    }

    // ------------------------------------------------------------------ Ayudas internas

    /**
     * Envía una trama y comprueba que la respuesta corresponda a lo preguntado. Una respuesta
     * ilegible o ajena se trata igual que si no hubiera llegado.
     */
    private MensajeIso transmitir(MensajeIso solicitud) throws SinRespuestaException {
        byte[] bytes = canal.enviar(solicitud.empaquetar());
        try {
            MensajeIso respuesta = MensajeIso.desempaquetar(bytes);
            boolean corresponde = respuesta.tipo() == solicitud.tipo().respuesta()
                    && respuesta.obtener(CampoIso.STAN).equals(solicitud.obtener(CampoIso.STAN));
            if (corresponde) {
                return respuesta;
            }
        } catch (IllegalArgumentException e) {
            throw new SinRespuestaException("Respuesta ilegible: " + e.getMessage());
        }
        throw new SinRespuestaException("La respuesta pertenece a otra operación");
    }

    private static boolean fueAprobada(MensajeIso respuesta) {
        return CodigoRespuesta.APROBADA.codigo().equals(respuesta.obtener(CampoIso.CODIGO_RESPUESTA));
    }

    // ------------------------------------------------------------------ Reimpresión

    /**
     * Vuelve a imprimir el último comprobante, marcado como COPIA. No consulta a nadie ni mueve
     * dinero: la terminal guarda el texto del último ticket justamente para esto.
     */
    public ResultadoOperacion reimprimir() {
        if (ultimoComprobante.isEmpty()) {
            return ResultadoOperacion.error("NO HAY COMPROBANTE PARA REIMPRIMIR");
        }
        return new ResultadoOperacion(true, "", "COPIA IMPRESA", ImpresoraTicket.copia(ultimoComprobante));
    }

    private ResultadoOperacion terminar(boolean exito, CodigoRespuesta codigo, String mensaje, String ticket) {
        ultimoComprobante = ticket;
        return new ResultadoOperacion(exito, codigo.codigo(), mensaje, ticket);
    }

    /** STAN: contador de mensajes, de 000001 a 999999, que luego vuelve a empezar. */
    private String siguienteStan() {
        ultimoStan = ultimoStan == 999_999 ? 1 : ultimoStan + 1;
        return String.format("%06d", ultimoStan);
    }

    /**
     * RRN: 12 dígitos = último dígito del año (1) + día del año (3) + hora (2) + STAN (6).
     * Ejemplo: 634414000101 es el día 344 de un año terminado en 6, a las 14 h, STAN 000101.
     * (La versión anterior generaba 11 dígitos, y la norma exige exactamente 12.)
     */
    private static String generarRrn(String stan) {
        LocalDateTime ahora = LocalDateTime.now();
        return ahora.getYear() % 10 + ahora.format(DateTimeFormatter.ofPattern("DDDHH")) + stan;
    }

    private List<Transaccion> delLoteActual() {
        return transacciones.stream().filter(tx -> tx.lote() == loteActual).toList();
    }

    // ------------------------------------------------------------------ Consultas para la pantalla

    public TotalesLote totalesActuales() { return TotalesLote.calcular(delLoteActual()); }
    public List<Transaccion> transacciones() { return List.copyOf(transacciones); }
    public int loteActual() { return loteActual; }
    public int cantidadReversasPendientes() { return reversasPendientes.size(); }
    public String ultimoComprobante() { return ultimoComprobante; }

    /** El QR que se está mostrando, o {@code null} si no hay ninguno vigente. */
    public CodigoQr qrPendiente() {
        return qrPendiente == null || qrPendiente.vencido() ? null : qrPendiente;
    }
}
