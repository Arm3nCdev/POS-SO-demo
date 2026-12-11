package py.payos.procesador;

import static py.payos.iso8583.CodigoRespuesta.*;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import py.payos.iso8583.CampoIso;
import py.payos.iso8583.CodigoRespuesta;
import py.payos.iso8583.MensajeIso;
import py.payos.iso8583.TlvEmv;
import py.payos.modelo.CuentaCliente;
import py.payos.modelo.MedioPago;
import py.payos.modelo.Tarjeta;
import py.payos.seguridad.BloquePin;
import py.payos.seguridad.CriptogramaEmv;

/**
 * Banco emisor: el que le dio la tarjeta al cliente y el ÚNICO que decide si aprueba.
 *
 * <p>Es quien conoce el saldo, el PIN y la clave del chip. El POS y el procesador solo transportan
 * la pregunta y la respuesta.</p>
 */
public final class BancoEmisor {
    private static final DateTimeFormatter AAMM = DateTimeFormatter.ofPattern("yyMM");

    private final String nombre;
    private final Map<String, CuentaCliente> cuentasPorPan = new LinkedHashMap<>();

    public BancoEmisor(String nombre) {
        this.nombre = nombre;
    }

    public void agregarCuenta(CuentaCliente cuenta) {
        cuentasPorPan.put(cuenta.tarjeta().pan(), cuenta);
    }

    /**
     * Evalúa una compra. Los controles van en orden y se detienen en el primero que falla: no
     * tiene sentido, por ejemplo, mirar el saldo de una tarjeta vencida.
     */
    public CodigoRespuesta autorizar(MensajeIso solicitud) {
        // 1. ¿La tarjeta existe?
        String pan = solicitud.obtener(CampoIso.PAN);
        CuentaCliente cuenta = cuentasPorPan.get(pan);
        if (cuenta == null) {
            return TARJETA_INEXISTENTE;
        }

        // 2. ¿Está vigente? Vence el ÚLTIMO día del mes indicado; se usa la fecha que tiene el banco.
        YearMonth vencimiento = YearMonth.parse(cuenta.tarjeta().vencimiento(), AAMM);
        if (vencimiento.isBefore(YearMonth.now())) {
            return TARJETA_VENCIDA;
        }

        // 3. ¿El chip es auténtico y el importe no fue alterado?
        long monto = Long.parseLong(solicitud.obtener(CampoIso.MONTO));
        MedioPago medio = MedioPago.desdeModoEntrada(solicitud.obtener(CampoIso.MODO_ENTRADA));
        if (medio.generaCriptograma() && !criptogramaCorrecto(solicitud, cuenta, monto)) {
            return NO_HONRAR;
        }

        // 4. ¿Quien paga es el titular?
        CodigoRespuesta control = controlarPin(solicitud, cuenta, medio, monto);
        if (control != APROBADA) {
            return control;
        }

        // 5. ¿Alcanza el dinero? Si alcanza, se retiene en el mismo paso.
        return cuenta.retener(monto) ? APROBADA : FONDOS_INSUFICIENTES;
    }

    private static boolean criptogramaCorrecto(MensajeIso solicitud, CuentaCliente cuenta, long monto) {
        Map<String, String> emv = TlvEmv.decodificar(solicitud.obtener(CampoIso.DATOS_EMV));
        if (!emv.keySet().containsAll(List.of("9F26", "9F36", "9F37"))) {
            return false;
        }
        int contador = Integer.parseInt(emv.get("9F36"), 16);
        return CriptogramaEmv.verificarArqc(
                cuenta.tarjeta().pan(), emv.get("9F26"), monto, emv.get("9F37"), contador)
                && cuenta.avanzarContadorChip(contador);
    }

    private static CodigoRespuesta controlarPin(MensajeIso solicitud, CuentaCliente cuenta,
                                                MedioPago medio, long monto) {
        if (!solicitud.tiene(CampoIso.BLOQUE_PIN)) {
            return medio.requierePin(monto) ? PIN_INCORRECTO : APROBADA;
        }
        if (cuenta.pinBloqueado()) {
            return PIN_BLOQUEADO;
        }
        String pin = BloquePin.descifrar(solicitud.obtener(CampoIso.BLOQUE_PIN),
                cuenta.tarjeta().pan(), solicitud.obtener(CampoIso.KSN));
        if (cuenta.verificarPin(pin)) {
            return APROBADA;
        }
        // El tercer error ya informa el bloqueo, para que el cajero no siga insistiendo.
        return cuenta.pinBloqueado() ? PIN_BLOQUEADO : PIN_INCORRECTO;
    }

    /** Devuelve al cliente el dinero de una operación anulada o reversada. */
    public void liberar(String pan, long monto) {
        cuentasPorPan.get(pan).liberar(monto);
    }

    /** Débito definitivo, durante la liquidación. */
    public void confirmarDebito(String pan, long monto) {
        cuentasPorPan.get(pan).confirmarDebito(monto);
    }

    public Tarjeta tarjeta(String pan) {
        return cuentasPorPan.get(pan).tarjeta();
    }

    public String nombre() { return nombre; }
}
