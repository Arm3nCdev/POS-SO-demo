package py.payos.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import py.payos.Simulador;
import py.payos.datos.BaseDatos;
import py.payos.iso8583.CampoIso;
import py.payos.iso8583.CodigoRespuesta;
import py.payos.iso8583.MensajeIso;
import py.payos.red.CanalSimulado;
import py.payos.modelo.CuentaCliente;
import py.payos.modelo.MedioPago;
import py.payos.red.EscenarioRed;
import py.payos.terminal.ResultadoOperacion;

/**
 * Servidor web: entrega la página y recibe las órdenes de los botones.
 *
 * <p>Usa el servidor HTTP que viene con el JDK, por lo que no hay que instalar nada más. Solo
 * traduce entre la web y el simulador; aquí no hay reglas de negocio.</p>
 *
 * <pre>
 *   GET  /api/estado       todo lo que se muestra en pantalla
 *   GET  /api/datos        resumen de la base de datos (tablas y cantidad de registros)
 *   GET  /api/datos/TABLA  los registros más recientes de una tabla (por ejemplo, /api/datos/saldos)
 *   POST /api/venta        {tarjeta, medio, monto, pin, cuotas}
 *   POST /api/qr/generar   {monto}
 *   POST /api/qr/pagar     {qr, tarjeta}
 *   POST /api/qr/cancelar  {}
 *   POST /api/anular       {rrn}
 *   POST /api/reimprimir   {}     copia del último comprobante
 *   POST /api/cierre       {}
 *   POST /api/liquidar     {lote}
 *   POST /api/escenario    {escenario}
 *   POST /api/reiniciar    {}
 * </pre>
 */
public final class ServidorWeb {
    private static final int TAMANO_MAXIMO = 10_000;

    /** Únicos archivos que se pueden descargar. Pedir cualquier otro devuelve error 404. */
    private static final Map<String, String> ARCHIVOS = Map.of(
            "/", "index.html",
            "/estilos.css", "estilos.css",
            "/aplicacion.js", "aplicacion.js");

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final HttpServer servidor;
    private final long demoraRedMs;
    private final BaseDatos baseDatos;
    private Simulador simulador;

    /*
     * Lo que se recuerda del pedido en curso para mostrarlo en la consola al terminar. Alcanza con
     * campos comunes porque los pedidos se atienden de a uno (ver el constructor).
     */
    private Map<String, Object> datosPedido;
    private Object resultadoPedido;
    private final List<String> detallePedido = new ArrayList<>();

    public ServidorWeb(int puerto, long demoraRedMs, BaseDatos baseDatos) throws IOException {
        this.demoraRedMs = demoraRedMs;
        this.baseDatos = baseDatos;
        conectar(new Simulador(demoraRedMs));
        // Solo se puede entrar desde esta misma computadora, no desde la red.
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), puerto), 0);
        servidor.createContext("/", this::atender);
        // Un único hilo: los pedidos se atienden de a uno, como en un POS real, y así dos ventas
        // simultáneas no pueden modificar el mismo saldo a la vez.
        servidor.setExecutor(Executors.newSingleThreadExecutor());
    }

    public void iniciar() {
        servidor.start();
    }

    public int puerto() {
        return servidor.getAddress().getPort();
    }

    /** Usa un simulador nuevo: abre una sesión en la base de datos y muestra sus mensajes en consola. */
    private void conectar(Simulador nuevo) {
        simulador = nuevo;
        baseDatos.conectar(nuevo);
        nuevo.canal().observar(this::anotarMensaje);
    }

    private void atender(HttpExchange pedido) throws IOException {
        long inicio = System.nanoTime();
        datosPedido = null;
        resultadoPedido = null;
        detallePedido.clear();
        try {
            String ruta = pedido.getRequestURI().getPath();
            boolean esPost = pedido.getRequestMethod().equals("POST");
            if (!ruta.startsWith("/api/")) {
                enviarArchivo(pedido, ruta);
            } else if (esPost) {
                atenderOrden(pedido, ruta);
            } else if (ruta.equals("/api/estado")) {
                enviarJson(pedido, 200, VistaEstado.completa(simulador));
            } else if (ruta.equals("/api/datos")) {
                enviarJson(pedido, 200, baseDatos.resumen());
            } else if (ruta.startsWith("/api/datos/")) {
                enviarTabla(pedido, ruta.substring("/api/datos/".length()));
            } else {
                enviarError(pedido, 405, "Método no permitido");
            }
        } catch (RuntimeException e) {
            // Error de programación: el detalle queda en la consola y no se muestra en la página.
            e.printStackTrace();
            enviarError(pedido, 500, "Error interno del simulador");
        } finally {
            pedido.close();
            anotarEnConsola(pedido, (System.nanoTime() - inicio) / 1_000_000);
        }
    }

    /**
     * Muestra en la consola una línea por pedido y, debajo, lo que provocó en el sistema:
     * <pre>
     *   11:30:01  POST /api/venta     200   512 ms  {tarjeta=visa-credito, pin=****, ...}  → APROBADA
     *             red   POS → Procesadora   0200 Solicitud de compra  RRN 634811000101
     *             red   Procesadora → POS   0210 Respuesta de compra  cód. 00 (Aprobada)
     *             saldo CARLOS GOMEZ: disponible −150.000 | retenido +150.000
     * </pre>
     */
    private void anotarEnConsola(HttpExchange pedido, long milisegundos) {
        StringBuilder linea = new StringBuilder(String.format("%s  %-4s %-22s %3d %5d ms",
                LocalTime.now().format(HORA), pedido.getRequestMethod(), pedido.getRequestURI().getPath(),
                pedido.getResponseCode(), milisegundos));
        if (datosPedido != null) {
            linea.append("  ").append(datosPedido);
        }
        if (resultadoPedido != null) {
            linea.append("  → ").append(resultadoPedido);
        }
        System.out.println(linea);
        detallePedido.forEach(detalle -> System.out.println("          " + detalle));
    }

    /** Cada mensaje que cruza la red simulada, en el momento en que pasa. */
    private void anotarMensaje(CanalSimulado.Entrada e) {
        MensajeIso m = e.mensaje();
        StringBuilder linea = new StringBuilder(String.format("red   %-18s %s %s",
                e.haciaPos() ? "Procesadora → POS" : "POS → Procesadora", m.tipo().codigo(), m.tipo().descripcion()));
        if (m.tiene(CampoIso.RRN)) {
            linea.append("  RRN ").append(m.obtener(CampoIso.RRN));
        }
        if (m.tiene(CampoIso.CODIGO_RESPUESTA)) {
            String codigo = m.obtener(CampoIso.CODIGO_RESPUESTA);
            linea.append("  cód. ").append(codigo).append(" (")
                    .append(CodigoRespuesta.desdeCodigo(codigo).descripcion()).append(")");
        }
        if (!e.entregado()) {
            linea.append("   ⚠ SE PERDIÓ EN LA RED");
        }
        detallePedido.add(linea.toString());
    }

    /** Copia de los datos recibidos para mostrar o guardar, con el PIN tapado. */
    private static Map<String, Object> sinPin(Map<String, Object> datos) {
        Map<String, Object> copia = new LinkedHashMap<>(datos);
        if (copia.get("pin") != null) {
            copia.put("pin", "****");
        }
        return copia;
    }

    private void atenderOrden(HttpExchange pedido, String ruta) throws IOException {
        // Exigir JSON impide que otra página web abierta en el navegador envíe órdenes a escondidas.
        String tipo = pedido.getRequestHeaders().getFirst("Content-Type");
        if (tipo == null || !tipo.startsWith("application/json")) {
            enviarError(pedido, 415, "Se espera contenido JSON");
            return;
        }
        byte[] cuerpo = pedido.getRequestBody().readNBytes(TAMANO_MAXIMO + 1);
        if (cuerpo.length > TAMANO_MAXIMO) {
            enviarError(pedido, 413, "El pedido es demasiado grande");
            return;
        }
        Map<String, Object> datos;
        Map<String, Object> respuesta;
        try {
            datos = Json.leerObjeto(new String(cuerpo, StandardCharsets.UTF_8));
            datosPedido = sinPin(datos);
            respuesta = ejecutar(ruta, datos);
        } catch (IllegalArgumentException e) {
            enviarError(pedido, 400, e.getMessage());
            return;
        }
        if (respuesta == null) {
            enviarError(pedido, 404, "Operación inexistente");
            return;
        }
        // Primero se guarda y después se responde: lo que la página muestra ya quedó en disco.
        String accion = ruta.substring("/api/".length());
        baseDatos.registrarAccion(accion, datos, respuesta);
        detallePedido.addAll(baseDatos.sincronizar(simulador, accion));
        resultadoPedido = respuesta.get("mensaje");
        enviarJson(pedido, 200, respuesta);
    }

    private void enviarTabla(HttpExchange pedido, String id) throws IOException {
        BaseDatos.Tabla tabla = BaseDatos.Tabla.desdeId(id);
        if (tabla == null) {
            enviarError(pedido, 404, "Tabla inexistente");
        } else {
            enviar(pedido, 200, "application/json", baseDatos.leer(tabla).getBytes(StandardCharsets.UTF_8));
        }
    }

    /** Ejecuta la orden que corresponde a cada dirección, o devuelve {@code null} si no existe. */
    private Map<String, Object> ejecutar(String ruta, Map<String, Object> datos) {
        return switch (ruta) {
            case "/api/venta" -> VistaEstado.resultado(simulador.terminal().vender(
                    cuenta(datos).tarjeta(),
                    opcion(MedioPago.class, texto(datos, "medio")),
                    numero(datos, "monto"),
                    datos.get("pin") == null ? null : texto(datos, "pin"),
                    datos.get("cuotas") == null ? 1 : entero(datos, "cuotas")));
            case "/api/qr/generar" -> VistaEstado.resultado(simulador.terminal().generarQr(numero(datos, "monto")));
            case "/api/qr/pagar" -> VistaEstado.resultado(
                    simulador.terminal().pagarQr(texto(datos, "qr"), cuenta(datos).tarjeta()));
            case "/api/qr/cancelar" -> {
                simulador.terminal().cancelarQr();
                yield correcto("QR CANCELADO");
            }
            case "/api/reimprimir" -> VistaEstado.resultado(simulador.terminal().reimprimir());
            case "/api/anular" -> VistaEstado.resultado(simulador.terminal().anular(texto(datos, "rrn")));
            case "/api/cierre" -> VistaEstado.resultado(simulador.terminal().cerrarLote());
            case "/api/liquidar" -> liquidar(entero(datos, "lote"));
            case "/api/escenario" -> {
                // Cambiar la red no envía nada: el efecto aparece recién en la próxima operación.
                EscenarioRed escenario = opcion(EscenarioRed.class, texto(datos, "escenario"));
                simulador.canal().cambiarEscenario(escenario);
                detallePedido.add("red   " + escenario.explicacion());
                detallePedido.add("      Para verlo: " + escenario.comoProbar());
                yield correcto(escenario == EscenarioRed.NORMAL ? "RED NORMAL" : "RED: " + escenario.nombre().toUpperCase());
            }
            case "/api/reiniciar" -> {
                conectar(new Simulador(demoraRedMs)); // Sesión nueva; el historial anterior se conserva.
                yield correcto("SIMULADOR REINICIADO");
            }
            default -> null;
        };
    }

    private Map<String, Object> liquidar(int lote) {
        try {
            simulador.procesador().liquidar(lote);
            return correcto("LOTE " + lote + " LIQUIDADO");
        } catch (IllegalStateException e) {
            return VistaEstado.resultado(new ResultadoOperacion(false, "", e.getMessage(), ""));
        }
    }

    private static Map<String, Object> correcto(String mensaje) {
        return VistaEstado.resultado(new ResultadoOperacion(true, "", mensaje, ""));
    }

    // ------------------------------------------------------------------ Lectura de datos recibidos

    private CuentaCliente cuenta(Map<String, Object> datos) {
        CuentaCliente cuenta = simulador.cuenta(texto(datos, "tarjeta"));
        if (cuenta == null) {
            throw new IllegalArgumentException("La tarjeta no existe");
        }
        return cuenta;
    }

    private static String texto(Map<String, Object> datos, String clave) {
        if (datos.get(clave) instanceof String valor) {
            return valor;
        }
        throw new IllegalArgumentException("Falta el dato: " + clave);
    }

    private static long numero(Map<String, Object> datos, String clave) {
        if (datos.get(clave) instanceof Long valor) {
            return valor;
        }
        throw new IllegalArgumentException("Falta el número: " + clave);
    }

    private static int entero(Map<String, Object> datos, String clave) {
        long valor = numero(datos, clave);
        if (valor < 0 || valor > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Número fuera de rango: " + clave);
        }
        return (int) valor;
    }

    /** Convierte un texto en una opción de un enum, con un mensaje de error entendible. */
    private static <T extends Enum<T>> T opcion(Class<T> tipo, String nombre) {
        try {
            return Enum.valueOf(tipo, nombre);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Opción desconocida");
        }
    }

    // ------------------------------------------------------------------ Envío de respuestas

    private void enviarArchivo(HttpExchange pedido, String ruta) throws IOException {
        String archivo = ARCHIVOS.get(ruta);
        if (archivo == null) {
            enviarError(pedido, 404, "No encontrado");
            return;
        }
        String tipo = archivo.endsWith(".css") ? "text/css"
                : archivo.endsWith(".js") ? "text/javascript" : "text/html";
        try (InputStream entrada = ServidorWeb.class.getResourceAsStream("/web/" + archivo)) {
            if (entrada == null) {
                enviarError(pedido, 500, "Falta el archivo " + archivo);
                return;
            }
            enviar(pedido, 200, tipo, entrada.readAllBytes());
        }
    }

    private void enviarError(HttpExchange pedido, int codigo, String mensaje) throws IOException {
        resultadoPedido = mensaje;
        enviarJson(pedido, codigo, VistaEstado.mapa("exito", false, "mensaje", mensaje));
    }

    private static void enviarJson(HttpExchange pedido, int codigo, Object contenido) throws IOException {
        enviar(pedido, codigo, "application/json", Json.escribir(contenido).getBytes(StandardCharsets.UTF_8));
    }

    private static void enviar(HttpExchange pedido, int codigo, String tipo, byte[] cuerpo) throws IOException {
        pedido.getResponseHeaders().set("Content-Type", tipo + "; charset=utf-8");
        pedido.getResponseHeaders().set("Cache-Control", "no-store");
        pedido.sendResponseHeaders(codigo, cuerpo.length);
        pedido.getResponseBody().write(cuerpo);
    }
}
