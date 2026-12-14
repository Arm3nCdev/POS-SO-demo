package py.payos;

import static py.payos.modelo.EstadoTransaccion.*;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import py.payos.datos.BaseDatos;
import py.payos.iso8583.CampoIso;
import py.payos.iso8583.ErrorFormatoIso;
import py.payos.iso8583.FabricaMensajes;
import py.payos.iso8583.MensajeIso;
import py.payos.modelo.CuentaCliente;
import py.payos.modelo.Liquidacion;
import py.payos.modelo.MedioPago;
import py.payos.modelo.Tarjeta;
import py.payos.modelo.TotalesLote;
import py.payos.modelo.Transaccion;
import py.payos.red.EscenarioRed;
import py.payos.seguridad.BloquePin;
import py.payos.terminal.ResultadoOperacion;

/**
 * Pruebas automáticas. Cada una arranca con un simulador nuevo, así que no dependen entre sí.
 *
 * <p>Se ejecutan con probar.bat, sin bibliotecas externas. Además de detectar errores, sirven como
 * documentación: cada nombre describe una regla que el sistema debe cumplir.</p>
 */
public final class PruebasPayOS {
    private static int correctas;
    private static int fallidas;

    private PruebasPayOS() { }

    /** Igual que Runnable, pero permite lanzar cualquier excepción. */
    private interface Prueba { void ejecutar() throws Exception; }

    public static void main(String[] args) {
        System.setOut(new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8));

        System.out.println("\nMensajes ISO 8583 y seguridad");
        probar("Empaquetar y desempaquetar devuelve el mismo mensaje", PruebasPayOS::idaYVuelta);
        probar("El bitmap marca exactamente los campos presentes", PruebasPayOS::bitmap);
        probar("Una trama cortada, alterada o con sobrantes se rechaza", PruebasPayOS::tramasInvalidas);
        probar("El número de tarjeta no aparece completo en la bitácora", PruebasPayOS::bitacoraSinPan);
        probar("El PIN se cifra distinto en cada operación y se recupera", PruebasPayOS::cifradoPin);
        probar("El RRN tiene 12 dígitos", PruebasPayOS::largoRrn);

        System.out.println("\nVentas");
        probar("Una venta aprobada retiene el dinero, sin debitarlo", PruebasPayOS::ventaAprobada);
        probar("Fondos insuficientes: código 51", PruebasPayOS::fondosInsuficientes);
        probar("Tarjeta vencida: código 54", PruebasPayOS::tarjetaVencida);
        probar("PIN incorrecto: código 55, y al tercero se bloquea (75)", PruebasPayOS::pinIncorrecto);
        probar("Sin contacto: no pide PIN en montos bajos, sí en altos", PruebasPayOS::sinContacto);
        probar("Cuotas solo con crédito", PruebasPayOS::cuotas);
        probar("Importes inválidos se frenan en la terminal", PruebasPayOS::importesInvalidos);
        probar("El banco detecta un importe alterado y un criptograma repetido", PruebasPayOS::importeAlterado);
        probar("El QR usa el importe del POS y sirve una sola vez", PruebasPayOS::pagoQr);

        System.out.println("\nFallas de red");
        probar("Respuesta perdida: la reversa devuelve el dinero", PruebasPayOS::respuestaPerdida);
        probar("Sin conexión: la reversa queda en cola y sale después", PruebasPayOS::sinConexion);
        probar("Mensaje duplicado: se cobra una sola vez", PruebasPayOS::mensajeDuplicado);
        probar("Una compra que llega después de su reversa se rechaza", PruebasPayOS::compraTardia);

        System.out.println("\nAnulación, cierre y liquidación");
        probar("Anular devuelve el dinero y deja el neto en cero", PruebasPayOS::anulacion);
        probar("No se anula dos veces ni después del cierre", PruebasPayOS::anulacionesInvalidas);
        probar("El procesador rechaza totales que no coinciden: código 95", PruebasPayOS::descuadre);
        probar("No se liquida un lote abierto, ni dos veces", PruebasPayOS::liquidacionesInvalidas);
        probar("Comisión, IVA y neto se calculan bien", PruebasPayOS::calculoLiquidacion);
        probar("Reimprimir da una COPIA del último ticket, sin volver a cobrar", PruebasPayOS::reimpresion);

        System.out.println("\nBase de datos");
        probar("Guarda transacciones, saldos, mensajes y liquidaciones, sin el número completo",
                PruebasPayOS::baseDatosCicloCompleto);
        probar("El PIN nunca se guarda", PruebasPayOS::baseDatosSinPin);
        probar("Reiniciar abre una sesión nueva y conserva el historial", PruebasPayOS::baseDatosSobreviveReinicio);

        System.out.printf("%n%d pruebas correctas, %d fallidas%n", correctas, fallidas);
        System.exit(fallidas == 0 ? 0 : 1);
    }

    // ------------------------------------------------------------------ ISO 8583 y seguridad

    private static MensajeIso compraDeEjemplo() {
        Tarjeta tarjeta = new Simulador(0).cuenta("visa-credito").tarjeta();
        return FabricaMensajes.compra(tarjeta, MedioPago.BANDA, 150_000, 1, "000101", "634414000101", 1);
    }

    private static void idaYVuelta() {
        MensajeIso compra = compraDeEjemplo();
        igual(compra.campos(), MensajeIso.desempaquetar(compra.empaquetar()).campos());
        // La reversa usa el campo 90 y, por lo tanto, también el segundo bitmap.
        MensajeIso reversa = FabricaMensajes.reversa(compra, "000102");
        igual(reversa.campos(), MensajeIso.desempaquetar(reversa.empaquetar()).campos());
    }

    private static void bitmap() {
        String trama = compraDeEjemplo().toString();
        igual("0200", trama.substring(0, 4));
        // Campos 2, 3, 4, 11, 12, 13, 14, 22, 37, 41, 42, 49 y 60. Calculado a mano.
        igual("703C040008C08010", trama.substring(4, 20));
    }

    private static void tramasInvalidas() {
        String trama = compraDeEjemplo().toString();
        for (String mala : List.of("", "0200", trama.substring(0, trama.length() - 1), trama + "X",
                "9999" + trama.substring(4), trama.replaceFirst("703C", "ZZZZ"))) {
            lanza(ErrorFormatoIso.class, () -> MensajeIso.desempaquetar(mala.getBytes(StandardCharsets.US_ASCII)));
        }
        // El procesador no se cae: contesta con el código 30.
        byte[] respuesta = new Simulador(0).procesador().procesar("basura".getBytes(StandardCharsets.US_ASCII));
        igual("30", MensajeIso.desempaquetar(respuesta).obtener(CampoIso.CODIGO_RESPUESTA));
    }

    private static void bitacoraSinPan() {
        Simulador s = new Simulador(0);
        vender(s, "visa-credito", 50_000, "1234");
        s.terminal().anular(ultima(s).rrn());
        igual(4, s.canal().bitacora().size());
        s.canal().bitacora().forEach(e -> verificar(!e.mensaje().toString().contains("4532789012345671")));
    }

    private static void cifradoPin() {
        String pan = "4532789012345671";
        String ksn1 = BloquePin.armarKsn(1);
        String cifrado = BloquePin.cifrar("1234", pan, ksn1);
        verificar(!cifrado.equals(BloquePin.cifrar("1234", pan, BloquePin.armarKsn(2))));
        igual("1234", BloquePin.descifrar(cifrado, pan, ksn1));
        verificar(!"1234".equals(BloquePin.descifrar(cifrado, pan, BloquePin.armarKsn(2))));
    }

    private static void largoRrn() {
        Simulador s = new Simulador(0);
        vender(s, "visa-credito", 1_000, "1234");
        verificar(ultima(s).rrn().matches("\\d{12}"));
    }

    // ------------------------------------------------------------------ Ventas

    private static void ventaAprobada() {
        Simulador s = new Simulador(0);
        ResultadoOperacion r = vender(s, "mc-debito", 300_000, "4321");
        verificar(r.exito());
        igual("00", r.codigo());
        saldos(s, "mc-debito", 1_500_000, 300_000);
        igual(AUTORIZADA, ultima(s).estado());
        r.comprobante().lines().forEach(linea -> verificar(linea.length() <= 32));
    }

    private static void fondosInsuficientes() {
        Simulador s = new Simulador(0);
        ResultadoOperacion r = vender(s, "visa-poco-saldo", 15_001, "1111");
        igual("51", r.codigo());
        verificar(r.comprobante().contains("RECHAZADA") && !r.comprobante().contains("APROBADA"));
        saldos(s, "visa-poco-saldo", 15_000, 0);
        verificar(vender(s, "visa-poco-saldo", 15_000, "1111").exito()); // El saldo exacto sí alcanza.
    }

    private static void tarjetaVencida() {
        igual("54", vender(new Simulador(0), "mc-vencida", 10_000, "2222").codigo());
    }

    private static void pinIncorrecto() {
        Simulador s = new Simulador(0);
        igual("55", vender(s, "visa-credito", 10_000, "0000").codigo());
        igual("55", vender(s, "visa-credito", 10_000, "0000").codigo());
        igual("75", vender(s, "visa-credito", 10_000, "0000").codigo());
        igual("75", vender(s, "visa-credito", 10_000, "1234").codigo()); // Ya ni el correcto sirve.
        saldos(s, "visa-credito", 4_250_000, 0);
    }

    private static void sinContacto() {
        Simulador s = new Simulador(0);
        Tarjeta tarjeta = s.cuenta("visa-credito").tarjeta();
        long limite = ConfiguracionComercio.LIMITE_SIN_PIN;
        verificar(s.terminal().vender(tarjeta, MedioPago.SIN_CONTACTO, limite, null, 1).exito());
        verificar(!s.terminal().vender(tarjeta, MedioPago.SIN_CONTACTO, limite + 1, null, 1).exito());
        verificar(s.terminal().vender(tarjeta, MedioPago.SIN_CONTACTO, limite + 1, "1234", 1).exito());
    }

    private static void cuotas() {
        Simulador s = new Simulador(0);
        Tarjeta debito = s.cuenta("mc-debito").tarjeta();
        Tarjeta credito = s.cuenta("visa-credito").tarjeta();
        verificar(!s.terminal().vender(debito, MedioPago.CHIP, 90_000, "4321", 3).exito());
        ResultadoOperacion r = s.terminal().vender(credito, MedioPago.CHIP, 90_000, "1234", 3);
        verificar(r.exito() && r.comprobante().contains("CUOTAS"));
        verificar(!s.terminal().vender(credito, MedioPago.CHIP, 90_000, "1234", 99).exito());
    }

    private static void importesInvalidos() {
        Simulador s = new Simulador(0);
        for (long monto : new long[] {0, -5, ConfiguracionComercio.MONTO_MAXIMO + 1, Long.MAX_VALUE}) {
            verificar(!vender(s, "visa-credito", monto, "1234").exito());
            verificar(!s.terminal().generarQr(monto).exito());
        }
        igual(0, s.canal().bitacora().size()); // Nada llegó a salir a la red.
    }

    private static void importeAlterado() {
        Simulador s = new Simulador(0);
        Tarjeta tarjeta = s.cuenta("visa-credito").tarjeta();
        // Un atacante captura un pago sin contacto de 50.000 e intenta cambiarlo por 90.000.
        int contador = tarjeta.iniciarOperacionChip();
        String arqc = tarjeta.generarArqc(50_000, "AABBCCDD", contador);
        String emv = "9F2608" + arqc + "9F3602" + String.format("%04X", contador) + "9F3704AABBCCDD";
        igual("05", responder(s, sinContactoDirecto(tarjeta, 90_000, "000900", emv)));
        saldos(s, "visa-credito", 4_250_000, 0);
        // El mismo criptograma, con el importe verdadero, sí es aceptado.
        igual("00", responder(s, sinContactoDirecto(tarjeta, 50_000, "000901", emv)));
        // Pero no dos veces: el contador del chip ya fue usado.
        igual("05", responder(s, sinContactoDirecto(tarjeta, 50_000, "000902", emv)));
    }

    private static MensajeIso sinContactoDirecto(Tarjeta tarjeta, long monto, String stan, String emv) {
        return FabricaMensajes.compra(tarjeta, MedioPago.SIN_CONTACTO, monto, 1, stan, "634414" + stan, 1)
                .poner(CampoIso.DATOS_EMV, emv);
    }

    private static void pagoQr() {
        Simulador s = new Simulador(0);
        Tarjeta tarjeta = s.cuenta("mc-debito").tarjeta();
        s.terminal().generarQr(80_000);
        String anterior = s.terminal().qrPendiente().id();
        s.terminal().generarQr(90_000);
        String vigente = s.terminal().qrPendiente().id();
        verificar(!s.terminal().pagarQr(anterior, tarjeta).exito());
        verificar(s.terminal().pagarQr(vigente, tarjeta).exito());
        verificar(!s.terminal().pagarQr(vigente, tarjeta).exito());
        saldos(s, "mc-debito", 1_710_000, 90_000);
        igual(MedioPago.QR, ultima(s).medio());
    }

    // ------------------------------------------------------------------ Fallas de red

    private static void respuestaPerdida() {
        Simulador s = new Simulador(0);
        s.canal().cambiarEscenario(EscenarioRed.RESPUESTA_PERDIDA);
        verificar(!vender(s, "mc-debito", 200_000, "4321").exito());
        igual(REVERSADA, ultima(s).estado());
        // El banco sí había aprobado y retenido: por eso el procesador tiene la venta registrada.
        igual(REVERSADA, s.procesador().estadoDe(ultima(s).rrn()).orElseThrow());
        saldos(s, "mc-debito", 1_800_000, 0);
    }

    private static void sinConexion() {
        Simulador s = new Simulador(0);
        s.canal().cambiarEscenario(EscenarioRed.SIN_LINEA);
        verificar(!vender(s, "mc-debito", 200_000, "4321").exito());
        igual(1, s.terminal().cantidadReversasPendientes());
        igual(REVERSA_PENDIENTE, ultima(s).estado());
        verificar(!vender(s, "mc-debito", 200_000, "4321").exito()); // No vende con una reversa en cola.
        igual(1, s.terminal().transacciones().size());

        s.canal().cambiarEscenario(EscenarioRed.NORMAL);
        verificar(vender(s, "mc-debito", 200_000, "4321").exito());
        igual(0, s.terminal().cantidadReversasPendientes());
        igual(REVERSADA, s.terminal().transacciones().get(0).estado());
        saldos(s, "mc-debito", 1_600_000, 200_000);
        verificar(s.terminal().cerrarLote().exito());
    }

    private static void mensajeDuplicado() {
        Simulador s = new Simulador(0);
        s.canal().cambiarEscenario(EscenarioRed.MENSAJE_DUPLICADO);
        verificar(vender(s, "mc-debito", 200_000, "4321").exito());
        igual(4, s.canal().bitacora().size()); // Dos solicitudes y dos respuestas.
        saldos(s, "mc-debito", 1_600_000, 200_000);
    }

    private static void compraTardia() {
        Simulador s = new Simulador(0);
        Tarjeta tarjeta = s.cuenta("mc-debito").tarjeta();
        MensajeIso compra = FabricaMensajes.compra(tarjeta, MedioPago.QR, 70_000, 1, "000500", "634414000500", 1);
        igual("00", responder(s, FabricaMensajes.reversa(compra, "000501")));
        igual("94", responder(s, compra));
        saldos(s, "mc-debito", 1_800_000, 0);
    }

    // ------------------------------------------------------------------ Anulación, cierre y liquidación

    private static void anulacion() {
        Simulador s = new Simulador(0);
        vender(s, "visa-credito", 100_000, "1234");
        ResultadoOperacion r = s.terminal().anular(ultima(s).rrn());
        verificar(r.exito() && r.comprobante().contains("ANULADA") && !r.comprobante().contains("APROBADA"));
        saldos(s, "visa-credito", 4_250_000, 0);
        igual(new TotalesLote(1, 100_000, 1, 100_000), s.terminal().totalesActuales());
        igual(0L, s.terminal().totalesActuales().neto());
        verificar(s.terminal().cerrarLote().exito());
    }

    private static void anulacionesInvalidas() {
        Simulador s = new Simulador(0);
        vender(s, "visa-credito", 100_000, "1234");
        String primera = ultima(s).rrn();
        verificar(s.terminal().anular(primera).exito());
        verificar(!s.terminal().anular(primera).exito());
        verificar(!s.terminal().anular("000000000000").exito());

        vender(s, "visa-credito", 60_000, "1234");
        verificar(s.terminal().cerrarLote().exito());
        verificar(!s.terminal().anular(ultima(s).rrn()).exito());
        saldos(s, "visa-credito", 4_190_000, 60_000);
    }

    private static void descuadre() {
        Simulador s = new Simulador(0);
        vender(s, "visa-credito", 100_000, "1234");
        MensajeIso cierre = FabricaMensajes.cierreLote("000800", 1, new TotalesLote(1, 999_999, 0, 0));
        igual("95", responder(s, cierre));
        igual(AUTORIZADA, s.procesador().estadoDe(ultima(s).rrn()).orElseThrow());
    }

    private static void liquidacionesInvalidas() {
        Simulador s = new Simulador(0);
        verificar(!s.terminal().cerrarLote().exito()); // Sin ventas no hay nada que cerrar.
        vender(s, "visa-credito", 100_000, "1234");
        lanza(IllegalStateException.class, () -> s.procesador().liquidar(1));
        s.terminal().cerrarLote();
        s.procesador().liquidar(1);
        lanza(IllegalStateException.class, () -> s.procesador().liquidar(1));
    }

    private static void calculoLiquidacion() {
        Simulador s = new Simulador(0);
        vender(s, "visa-credito", 100_000, "1234"); // Comisión 3.000 + IVA 300
        vender(s, "mc-debito", 80_000, "4321");     // Comisión 1.600 + IVA 160
        saldos(s, "mc-debito", 1_720_000, 80_000);
        s.terminal().cerrarLote();
        igual(2, s.terminal().loteActual());
        Liquidacion l = s.procesador().liquidar(1);
        igual(180_000L, l.bruto());
        igual(4_600L, l.comision());
        igual(460L, l.ivaComision());
        igual(174_940L, l.neto());
        saldos(s, "mc-debito", 1_720_000, 0); // La retención pasó a ser un débito definitivo.
        igual(LIQUIDADA, s.procesador().estadoDe(ultima(s).rrn()).orElseThrow());
    }

    private static void reimpresion() {
        Simulador s = new Simulador(0);
        verificar(!s.terminal().reimprimir().exito()); // Todavía no se imprimió nada.
        vender(s, "visa-credito", 100_000, "1234");
        ResultadoOperacion copia = s.terminal().reimprimir();
        verificar(copia.exito() && copia.comprobante().contains("COPIA")
                && copia.comprobante().contains(ultima(s).rrn()));
        igual(1, s.terminal().transacciones().size()); // Reimprimir no genera otra venta...
        saldos(s, "visa-credito", 4_150_000, 100_000); // ...ni vuelve a cobrar.
    }

    // ------------------------------------------------------------------ Base de datos

    private static void baseDatosCicloCompleto() throws IOException {
        conBaseTemporal(base -> {
            Simulador s = new Simulador(0);
            base.conectar(s);
            vender(s, "visa-credito", 100_000, "1234");
            base.sincronizar(s, "venta");
            s.terminal().cerrarLote();
            base.sincronizar(s, "cierre");
            s.procesador().liquidar(1);
            base.sincronizar(s, "liquidar");

            String rrn = ultima(s).rrn();
            List<String> transacciones = lineas(base, BaseDatos.Tabla.TRANSACCIONES);
            igual(3, transacciones.size()); // Autorizada, lote cerrado y liquidada en la procesadora.
            verificar(transacciones.stream().allMatch(l -> l.contains(rrn)));
            verificar(transacciones.get(2).contains("\"estadoProcesador\":\"LIQUIDADA\""));
            // 4 saldos iniciales + la retención de la venta + el débito definitivo al liquidar.
            igual(6, lineas(base, BaseDatos.Tabla.SALDOS).size());
            igual(4, lineas(base, BaseDatos.Tabla.MENSAJES).size()); // 0200, 0210, 0500, 0510
            igual(1, lineas(base, BaseDatos.Tabla.LIQUIDACIONES).size());
            // La lectura para la página devuelve primero lo más nuevo.
            verificar(base.leer(BaseDatos.Tabla.TRANSACCIONES).startsWith("[" + transacciones.get(2)));

            String pan = s.cuenta("visa-credito").tarjeta().pan();
            for (BaseDatos.Tabla tabla : BaseDatos.Tabla.values()) {
                verificar(lineas(base, tabla).stream().noneMatch(l -> l.contains(pan)));
            }
        });
    }

    private static void baseDatosSinPin() throws IOException {
        conBaseTemporal(base -> {
            base.conectar(new Simulador(0));
            Map<String, Object> datos = new LinkedHashMap<>();
            datos.put("tarjeta", "visa-credito");
            datos.put("pin", "9876");
            base.registrarAccion("venta", datos, Map.of("exito", false, "mensaje", "PIN INCORRECTO"));
            String linea = lineas(base, BaseDatos.Tabla.ACCIONES).get(0);
            verificar(!linea.contains("9876") && linea.contains("\"pin\":\"****\""));
        });
    }

    private static void baseDatosSobreviveReinicio() throws IOException {
        conBaseTemporal(base -> {
            base.conectar(new Simulador(0));
            String primera = base.sesion();
            base.conectar(new Simulador(0)); // Lo que hace el botón Reiniciar.
            verificar(!primera.equals(base.sesion()));
            List<String> saldos = lineas(base, BaseDatos.Tabla.SALDOS);
            igual(8, saldos.size());
            verificar(saldos.get(0).contains(primera) && saldos.get(7).contains(base.sesion()));
        });
    }

    private interface UsoBase { void ejecutar(BaseDatos base) throws Exception; }

    /** Cada prueba usa una carpeta propia, que se borra al terminar. */
    private static void conBaseTemporal(UsoBase uso) throws IOException {
        Path carpeta = Files.createTempDirectory("payos-prueba");
        try {
            uso.ejecutar(new BaseDatos(carpeta));
        } catch (IOException | RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        } finally {
            try (Stream<Path> archivos = Files.walk(carpeta)) {
                archivos.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
        }
    }

    private static List<String> lineas(BaseDatos base, BaseDatos.Tabla tabla) throws IOException {
        Path archivo = base.carpeta().resolve(tabla.id() + ".jsonl");
        return Files.exists(archivo) ? Files.readAllLines(archivo, StandardCharsets.UTF_8) : List.of();
    }

    // ------------------------------------------------------------------ Ayudas

    private static ResultadoOperacion vender(Simulador s, String tarjeta, long monto, String pin) {
        return s.terminal().vender(s.cuenta(tarjeta).tarjeta(), MedioPago.CHIP, monto, pin, 1);
    }

    private static Transaccion ultima(Simulador s) {
        List<Transaccion> lista = s.terminal().transacciones();
        return lista.get(lista.size() - 1);
    }

    /** Envía una trama directamente al procesador, sin pasar por la terminal. */
    private static String responder(Simulador s, MensajeIso mensaje) {
        return MensajeIso.desempaquetar(s.procesador().procesar(mensaje.empaquetar()))
                .obtener(CampoIso.CODIGO_RESPUESTA);
    }

    private static void saldos(Simulador s, String tarjeta, long disponible, long retenido) {
        CuentaCliente cuenta = s.cuenta(tarjeta);
        igual(disponible, cuenta.disponible());
        igual(retenido, cuenta.retenido());
    }

    private static void probar(String nombre, Prueba prueba) {
        try {
            prueba.ejecutar();
            correctas++;
            System.out.println("  [OK]    " + nombre);
        } catch (Exception | AssertionError e) {
            fallidas++;
            System.out.println("  [FALLA] " + nombre + "\n          " + e);
            for (StackTraceElement paso : e.getStackTrace()) {
                if (paso.getClassName().startsWith("py.payos")) {
                    System.out.println("          en " + paso);
                }
            }
        }
    }

    private static void verificar(boolean condicion) {
        if (!condicion) {
            throw new AssertionError("No se cumplió la condición");
        }
    }

    private static void igual(Object esperado, Object obtenido) {
        if (!Objects.equals(esperado, obtenido)) {
            throw new AssertionError("Se esperaba <" + esperado + "> y se obtuvo <" + obtenido + ">");
        }
    }

    private static void lanza(Class<? extends Exception> tipo, Prueba accion) {
        try {
            accion.ejecutar();
        } catch (Exception e) {
            if (tipo.isInstance(e)) {
                return;
            }
            throw new AssertionError("Se esperaba " + tipo.getSimpleName() + " y ocurrió " + e);
        }
        throw new AssertionError("Se esperaba " + tipo.getSimpleName() + " y no ocurrió");
    }
}
