package py.payos.procesador;

import static py.payos.iso8583.CodigoRespuesta.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import py.payos.ConfiguracionComercio;
import py.payos.iso8583.CampoIso;
import py.payos.iso8583.CodigoRespuesta;
import py.payos.iso8583.FabricaMensajes;
import py.payos.iso8583.MensajeIso;
import py.payos.iso8583.TipoMensaje;
import py.payos.iso8583.TlvEmv;
import py.payos.modelo.EstadoTransaccion;
import py.payos.modelo.Liquidacion;
import py.payos.modelo.MedioPago;
import py.payos.modelo.Tarjeta;
import py.payos.modelo.TotalesLote;
import py.payos.modelo.Transaccion;
import py.payos.seguridad.CriptogramaEmv;

/**
 * Switch de la procesadora: la central que conecta a los comercios con los bancos.
 *
 * <p>En Paraguay ese papel lo cumplen empresas como Bancard, Bepsa (marca Dinelco) o Procard.
 * Este código no reproduce el sistema de ninguna de ellas: muestra el funcionamiento general.</p>
 *
 * <p>Responsabilidades:</p>
 * <ol>
 *   <li><b>Enrutar</b>: los 6 primeros dígitos de la tarjeta (BIN) dicen a qué banco preguntar.</li>
 *   <li><b>No cobrar dos veces</b>: reconoce los mensajes repetidos (idempotencia).</li>
 *   <li><b>Deshacer</b>: procesa anulaciones (0400) y reversas (0420).</li>
 *   <li><b>Conciliar</b>: compara los totales del POS con los propios al cerrar el lote (0500).</li>
 *   <li><b>Liquidar</b>: calcula cuánto cobra el comercio.</li>
 * </ol>
 */
public final class SwitchProcesador {
    /** Una venta aprobada, junto con lo necesario para poder deshacerla o liquidarla. */
    private record Operacion(Transaccion transaccion, BancoEmisor emisor, String pan) { }

    private final Map<String, BancoEmisor> emisorPorBin = new HashMap<>();
    private final Map<String, Operacion> aprobadas = new LinkedHashMap<>();

    /** Respuestas ya dadas. Si llega la misma compra otra vez, se repite la respuesta guardada. */
    private final Map<String, MensajeIso> respuestasDadas = new HashMap<>();

    /** Reversas de compras que nunca llegaron. Si la compra aparece tarde, hay que rechazarla. */
    private final Set<String> reversadasSinOriginal = new HashSet<>();

    private final Set<Integer> lotesCerrados = new HashSet<>();
    private final List<Liquidacion> liquidaciones = new ArrayList<>();

    /** Da de alta una ruta: "las tarjetas que empiezan con estos 6 dígitos son de este banco". */
    public void agregarRuta(String bin, BancoEmisor emisor) {
        emisorPorBin.put(bin, emisor);
    }

    /** Puerta de entrada: recibe los bytes de la red y devuelve los bytes de la respuesta. */
    public byte[] procesar(byte[] trama) {
        MensajeIso solicitud;
        try {
            solicitud = MensajeIso.desempaquetar(trama);
        } catch (IllegalArgumentException e) {
            // No se pudo leer: solo se puede informar que el formato es incorrecto.
            return new MensajeIso(TipoMensaje.RESPUESTA_COMPRA)
                    .poner(CampoIso.CODIGO_RESPUESTA, ERROR_FORMATO.codigo()).empaquetar();
        }
        MensajeIso respuesta;
        try {
            respuesta = switch (solicitud.tipo()) {
                case COMPRA -> autorizarCompra(solicitud);
                case ANULACION, REVERSA -> deshacer(solicitud);
                case CIERRE_LOTE -> cerrarLote(solicitud);
                default -> new MensajeIso(solicitud.tipo())
                        .poner(CampoIso.CODIGO_RESPUESTA, OPERACION_INVALIDA.codigo());
            };
        } catch (IllegalArgumentException e) {
            // Se leyó, pero falta un campo obligatorio o alguno tiene un valor imposible.
            respuesta = FabricaMensajes.respuesta(solicitud, ERROR_FORMATO);
        }
        return respuesta.empaquetar();
    }

    // ------------------------------------------------------------------ Compra (0200)

    private MensajeIso autorizarCompra(MensajeIso solicitud) {
        String clave = clave(solicitud, solicitud.obtener(CampoIso.STAN));

        // Idempotencia: "hacerlo dos veces es igual que hacerlo una". Evita el doble cobro.
        MensajeIso anterior = respuestasDadas.get(clave);
        if (anterior != null) {
            return anterior;
        }

        MensajeIso respuesta = evaluar(solicitud, clave);
        respuestasDadas.put(clave, respuesta);
        return respuesta;
    }

    private MensajeIso evaluar(MensajeIso solicitud, String clave) {
        if (reversadasSinOriginal.contains(clave)) {
            return FabricaMensajes.respuesta(solicitud, DUPLICADA);
        }
        if (!comercioHabilitado(solicitud)) {
            return FabricaMensajes.respuesta(solicitud, COMERCIO_INVALIDO);
        }
        long monto = Long.parseLong(solicitud.obtener(CampoIso.MONTO));
        if (monto <= 0 || !ConfiguracionComercio.MONEDA.equals(solicitud.obtener(CampoIso.MONEDA))) {
            return FabricaMensajes.respuesta(solicitud, MONTO_INVALIDO);
        }

        String pan = solicitud.obtener(CampoIso.PAN);
        BancoEmisor emisor = pan.length() < 13 ? null : emisorPorBin.get(pan.substring(0, 6));
        if (emisor == null) {
            return FabricaMensajes.respuesta(solicitud, TARJETA_INEXISTENTE);
        }

        CodigoRespuesta codigo = emisor.autorizar(solicitud);
        MensajeIso respuesta = FabricaMensajes.respuesta(solicitud, codigo);
        agregarRespuestaAlChip(solicitud, respuesta, pan, codigo);
        if (codigo == APROBADA) {
            String autorizacion = String.format("%06d", ThreadLocalRandom.current().nextInt(1, 1_000_000));
            respuesta.poner(CampoIso.AUTORIZACION, autorizacion);
            registrarAprobada(solicitud, clave, emisor, pan, monto, autorizacion);
        }
        return respuesta;
    }

    private void registrarAprobada(MensajeIso solicitud, String clave, BancoEmisor emisor, String pan,
                                   long monto, String autorizacion) {
        Tarjeta tarjeta = emisor.tarjeta(pan);
        int cuotas = solicitud.tiene(CampoIso.CUOTAS) ? Integer.parseInt(solicitud.obtener(CampoIso.CUOTAS)) : 1;
        Transaccion tx = new Transaccion(solicitud.obtener(CampoIso.STAN), solicitud.obtener(CampoIso.RRN),
                Integer.parseInt(solicitud.obtener(CampoIso.LOTE)), monto, cuotas,
                MedioPago.desdeModoEntrada(solicitud.obtener(CampoIso.MODO_ENTRADA)),
                tarjeta.tipo(), tarjeta.panEnmascarado(), emisor.nombre());
        tx.registrarRespuesta(APROBADA.codigo(), autorizacion, true);
        aprobadas.put(clave, new Operacion(tx, emisor, pan));
    }

    /** Si la compra usó chip, el banco contesta con su propio criptograma (ARPC). */
    private static void agregarRespuestaAlChip(MensajeIso solicitud, MensajeIso respuesta,
                                               String pan, CodigoRespuesta codigo) {
        if (!solicitud.tiene(CampoIso.DATOS_EMV)) {
            return;
        }
        String arqc = TlvEmv.decodificar(solicitud.obtener(CampoIso.DATOS_EMV)).getOrDefault("9F26", "");
        // El código "00" se escribe como sus dos caracteres ASCII en hexadecimal: "3030".
        String codigoHex = String.format("%02X%02X", (int) codigo.codigo().charAt(0), (int) codigo.codigo().charAt(1));
        Map<String, String> etiquetas = new LinkedHashMap<>();
        etiquetas.put("91", CriptogramaEmv.calcularArpc(pan, arqc, codigo.codigo()) + codigoHex);
        etiquetas.put("8A", codigoHex);
        respuesta.poner(CampoIso.DATOS_EMV, TlvEmv.codificar(etiquetas));
    }

    // ------------------------------------------------------------------ Anulación (0400) y reversa (0420)

    /**
     * Deshace una compra y libera el dinero retenido. Repetir el mensaje no tiene consecuencias:
     * si ya estaba deshecha, se confirma sin devolver el dinero por segunda vez.
     */
    private MensajeIso deshacer(MensajeIso solicitud) {
        boolean esReversa = solicitud.tipo() == TipoMensaje.REVERSA;
        // En el campo 90, los caracteres 5 a 10 son el STAN de la compra original.
        String stanOriginal = solicitud.obtener(CampoIso.DATOS_ORIGINALES).substring(4, 10);
        String clave = clave(solicitud, stanOriginal);
        Operacion operacion = aprobadas.get(clave);

        if (operacion == null) {
            if (!esReversa) {
                return FabricaMensajes.respuesta(solicitud, ORIGINAL_NO_ENCONTRADA);
            }
            // La compra fue rechazada o nunca llegó: no hay nada que devolver, pero se acepta el aviso.
            reversadasSinOriginal.add(clave);
            return FabricaMensajes.respuesta(solicitud, APROBADA);
        }

        Transaccion tx = operacion.transaccion();
        EstadoTransaccion destino = esReversa ? EstadoTransaccion.REVERSADA : EstadoTransaccion.ANULADA;
        if (tx.estado() == destino) {
            return FabricaMensajes.respuesta(solicitud, APROBADA);
        }
        if (!tx.estado().puedePasarA(destino)) {
            return FabricaMensajes.respuesta(solicitud, OPERACION_INVALIDA);
        }
        tx.cambiarEstado(destino);
        operacion.emisor().liberar(operacion.pan(), tx.monto());
        return FabricaMensajes.respuesta(solicitud, APROBADA);
    }

    // ------------------------------------------------------------------ Cierre de lote (0500)

    /** Compara los totales del POS con los propios. Solo cierra si coinciden exactamente. */
    private MensajeIso cerrarLote(MensajeIso solicitud) {
        if (!comercioHabilitado(solicitud)) {
            return FabricaMensajes.respuesta(solicitud, COMERCIO_INVALIDO);
        }
        int lote = Integer.parseInt(solicitud.obtener(CampoIso.LOTE));
        TotalesLote delPos = TotalesLote.decodificar(solicitud.obtener(CampoIso.TOTALES));
        List<Transaccion> propias = operacionesDelLote(lote).stream().map(Operacion::transaccion).toList();

        if (!delPos.equals(TotalesLote.calcular(propias))) {
            return FabricaMensajes.respuesta(solicitud, DESCUADRE);
        }
        propias.stream()
                .filter(tx -> tx.estado() == EstadoTransaccion.AUTORIZADA)
                .forEach(tx -> tx.cambiarEstado(EstadoTransaccion.LOTE_CERRADO));
        lotesCerrados.add(lote);
        return FabricaMensajes.respuesta(solicitud, APROBADA);
    }

    // ------------------------------------------------------------------ Liquidación

    /**
     * Liquida un lote cerrado: calcula el pago al comercio y debita en forma definitiva al cliente.
     *
     * @throws IllegalStateException si el lote sigue abierto o no tiene ventas pendientes de liquidar
     */
    public Liquidacion liquidar(int lote) {
        if (!lotesCerrados.contains(lote)) {
            throw new IllegalStateException("El lote " + lote + " todavía no fue cerrado desde el POS");
        }
        List<Operacion> pendientes = operacionesDelLote(lote).stream()
                .filter(op -> op.transaccion().estado() == EstadoTransaccion.LOTE_CERRADO)
                .toList();
        if (pendientes.isEmpty()) {
            throw new IllegalStateException("El lote " + lote + " ya fue liquidado o no tiene ventas");
        }
        Liquidacion liquidacion = CalculadoraLiquidacion.calcular(
                lote, pendientes.stream().map(Operacion::transaccion).toList());
        for (Operacion operacion : pendientes) {
            operacion.transaccion().cambiarEstado(EstadoTransaccion.LIQUIDADA);
            operacion.emisor().confirmarDebito(operacion.pan(), operacion.transaccion().monto());
        }
        liquidaciones.add(liquidacion);
        return liquidacion;
    }

    // ------------------------------------------------------------------ Consultas y ayudas

    /** Estado de una venta según el procesador. Vacío si nunca la aprobó. */
    public Optional<EstadoTransaccion> estadoDe(String rrn) {
        return aprobadas.values().stream()
                .map(Operacion::transaccion)
                .filter(tx -> tx.rrn().equals(rrn))
                .map(Transaccion::estado)
                .findFirst();
    }

    public List<Liquidacion> liquidaciones() { return List.copyOf(liquidaciones); }

    private List<Operacion> operacionesDelLote(int lote) {
        return aprobadas.values().stream().filter(op -> op.transaccion().lote() == lote).toList();
    }

    private static boolean comercioHabilitado(MensajeIso mensaje) {
        return ConfiguracionComercio.ID_TERMINAL.equals(mensaje.obtener(CampoIso.ID_TERMINAL))
                && ConfiguracionComercio.ID_COMERCIO.equals(mensaje.obtener(CampoIso.ID_COMERCIO));
    }

    /** Identidad única de una compra: terminal + lote + STAN + RRN. */
    private static String clave(MensajeIso mensaje, String stan) {
        return String.join("|", mensaje.obtener(CampoIso.ID_TERMINAL), mensaje.obtener(CampoIso.LOTE),
                stan, mensaje.obtener(CampoIso.RRN));
    }
}
