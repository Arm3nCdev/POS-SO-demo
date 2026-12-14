package py.payos;

import java.util.ArrayList;
import java.util.List;
import py.payos.modelo.CuentaCliente;
import py.payos.modelo.Tarjeta;
import py.payos.modelo.TipoTarjeta;
import py.payos.procesador.BancoEmisor;
import py.payos.procesador.SwitchProcesador;
import py.payos.red.CanalSimulado;
import py.payos.terminal.TerminalPos;

/**
 * Crea todas las piezas y las conecta entre sí. Es el mejor lugar para ver el sistema completo:
 *
 * <pre>
 *   TerminalPos ──► CanalSimulado ──► SwitchProcesador ──► BancoEmisor ──► CuentaCliente
 *    (comercio)        (red)            (procesadora)        (banco)         (saldo)
 * </pre>
 *
 * <p>El estado vive en memoria: al reiniciar el programa se vuelve a los datos iniciales. Lo que
 * ocurrió queda guardado en disco por {@link py.payos.datos.BaseDatos}, que solo observa.</p>
 *
 * <p><b>Los clientes, las tarjetas y los saldos son inventados.</b> Los nombres de bancos se usan
 * solo como ejemplo; los números de tarjeta no pertenecen a nadie.</p>
 */
public final class Simulador {
    private final SwitchProcesador procesador = new SwitchProcesador();
    private final CanalSimulado canal;
    private final TerminalPos terminal;
    private final List<CuentaCliente> cuentas = new ArrayList<>();

    /** @param demoraRedMs demora de cada mensaje, para que el proceso se pueda apreciar en pantalla */
    public Simulador(long demoraRedMs) {
        canal = new CanalSimulado(procesador::procesar, demoraRedMs);
        terminal = new TerminalPos(canal);

        BancoEmisor familiar = new BancoEmisor("Banco Familiar");
        BancoEmisor continental = new BancoEmisor("Banco Continental");
        BancoEmisor itau = new BancoEmisor("Banco Itaú");

        // Cada alta: banco, tarjeta (id, nombre, número, vencimiento AAMM, titular, marca, tipo), PIN, disponible.
        alta(familiar, new Tarjeta("visa-credito", "Visa Crédito", "4532789012345671", "3012",
                "CARLOS GOMEZ", "VISA", familiar.nombre(), TipoTarjeta.CREDITO), "1234", 4_250_000);
        alta(continental, new Tarjeta("mc-debito", "Mastercard Débito", "5412349876543218", "2908",
                "MARIA LOPEZ", "MASTERCARD", continental.nombre(), TipoTarjeta.DEBITO), "4321", 1_800_000);
        alta(itau, new Tarjeta("visa-poco-saldo", "Visa Débito (poco saldo)", "4020112233445569", "2904",
                "JUAN PEREZ", "VISA", itau.nombre(), TipoTarjeta.DEBITO), "1111", 15_000);
        alta(familiar, new Tarjeta("mc-vencida", "Mastercard Crédito (vencida)", "5412990000111123", "2501",
                "ANA BENITEZ", "MASTERCARD", familiar.nombre(), TipoTarjeta.CREDITO), "2222", 3_000_000);
    }

    private void alta(BancoEmisor banco, Tarjeta tarjeta, String pin, long disponible) {
        CuentaCliente cuenta = new CuentaCliente(tarjeta, pin, disponible);
        cuentas.add(cuenta);
        banco.agregarCuenta(cuenta);
        procesador.agregarRuta(tarjeta.pan().substring(0, 6), banco);
    }

    /** Busca por el identificador que maneja la pantalla, o devuelve {@code null} si no existe. */
    public CuentaCliente cuenta(String idTarjeta) {
        return cuentas.stream().filter(c -> c.tarjeta().id().equals(idTarjeta)).findFirst().orElse(null);
    }

    public List<CuentaCliente> cuentas() { return List.copyOf(cuentas); }
    public TerminalPos terminal() { return terminal; }
    public SwitchProcesador procesador() { return procesador; }
    public CanalSimulado canal() { return canal; }
}
