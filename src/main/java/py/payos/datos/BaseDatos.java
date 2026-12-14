package py.payos.datos;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import py.payos.ConfiguracionComercio;
import py.payos.Simulador;
import py.payos.iso8583.CampoIso;
import py.payos.modelo.CuentaCliente;
import py.payos.modelo.Liquidacion;
import py.payos.modelo.Transaccion;
import py.payos.red.CanalSimulado;
import py.payos.web.Json;

/**
 * Pequeña base de datos en disco: guarda lo que pasó, para poder consultarlo después de reiniciar.
 *
 * <p>Cada tabla es un archivo de texto en la carpeta {@code datos/}, con un registro JSON por línea
 * (formato "JSON Lines"). Solo se agregan líneas al final, nunca se modifican: es un registro de
 * auditoría, como el "journal" de un POS real. Se puede abrir con cualquier editor de texto.</p>
 *
 * <pre>
 *   acciones.jsonl        lo que hizo el usuario y qué respondió el sistema
 *   transacciones.jsonl   cada cambio de estado de una venta, en el POS y en la procesadora
 *   mensajes.jsonl        todas las tramas ISO 8583 (con la tarjeta enmascarada)
 *   saldos.jsonl          cada movimiento de disponible y retenido de los clientes
 *   liquidaciones.jsonl   lo que se le pagó al comercio por cada lote
 * </pre>
 *
 * <p><b>Alcance:</b> guarda el historial, pero no restaura el estado. Al reiniciar el programa los
 * saldos y el lote vuelven a los valores iniciales y empieza una <i>sesión</i> nueva; cada registro
 * indica a qué sesión pertenece. El PIN nunca se guarda.</p>
 */
public final class BaseDatos {
    private static final DateTimeFormatter MOMENTO = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter ID_SESION = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    /** Para que la página no reciba archivos enormes: se devuelven solo los registros más nuevos. */
    private static final int MAXIMO_LECTURA = 500;

    /** Las tablas disponibles. El nombre del archivo es el id en minúsculas. */
    public enum Tabla {
        ACCIONES("Acciones", "Lo que hizo el usuario y qué respondió el sistema"),
        TRANSACCIONES("Transacciones", "Cada cambio de estado de una venta, en el POS y en la procesadora"),
        MENSAJES("Mensajes ISO 8583", "Todas las tramas que viajaron por la red, con la tarjeta enmascarada"),
        SALDOS("Movimientos de saldo", "Cada vez que cambió el disponible o el retenido de un cliente"),
        LIQUIDACIONES("Liquidaciones", "Lo que la procesadora le pagó al comercio por cada lote");

        private final String nombre;
        private final String descripcion;

        Tabla(String nombre, String descripcion) {
            this.nombre = nombre;
            this.descripcion = descripcion;
        }

        public String id() { return name().toLowerCase(); }
        public String nombre() { return nombre; }
        public String descripcion() { return descripcion; }
        String archivo() { return id() + ".jsonl"; }

        /** Devuelve {@code null} si no existe, para responder 404 sin lanzar excepciones. */
        public static Tabla desdeId(String id) {
            for (Tabla tabla : values()) {
                if (tabla.id().equals(id)) {
                    return tabla;
                }
            }
            return null;
        }
    }

    private final Path carpeta;
    private String sesion = "";
    private String ultimaSesion = "";
    private int repeticionSesion;

    /** Lo último que se guardó de cada venta y de cada cuenta, para registrar solo los cambios. */
    private final Map<String, String> transaccionesVistas = new HashMap<>();
    private final Map<String, long[]> saldosVistos = new HashMap<>();
    private int liquidacionesVistas;
    private boolean avisoErrorMostrado;

    /** @param carpeta donde se guardan los archivos; se crea si no existe */
    public BaseDatos(Path carpeta) throws IOException {
        this.carpeta = carpeta.toAbsolutePath();
        Files.createDirectories(this.carpeta);
    }

    /**
     * Empieza una sesión nueva para un simulador recién creado: anota los saldos iniciales y
     * se suscribe a la red para guardar cada mensaje.
     */
    public synchronized void conectar(Simulador simulador) {
        String base = LocalDateTime.now().format(ID_SESION);
        repeticionSesion = base.equals(ultimaSesion) ? repeticionSesion + 1 : 0;
        ultimaSesion = base;
        sesion = repeticionSesion == 0 ? base : base + "-" + repeticionSesion;

        transaccionesVistas.clear();
        saldosVistos.clear();
        liquidacionesVistas = 0;
        simulador.canal().observar(this::guardarMensaje);
        sincronizar(simulador, "Saldo inicial");
    }

    /**
     * Anota una orden recibida desde la página. El PIN se descarta antes de guardar.
     *
     * @param resultado la respuesta enviada a la página ({@code exito}, {@code codigo}, {@code mensaje})
     */
    public synchronized void registrarAccion(String accion, Map<String, Object> datos, Map<String, Object> resultado) {
        Map<String, Object> detalle = new LinkedHashMap<>(datos);
        if (detalle.containsKey("pin")) {
            detalle.put("pin", detalle.get("pin") == null ? null : "****");
        }
        guardar(Tabla.ACCIONES, registro(
                "accion", accion,
                "detalle", detalle,
                "exito", resultado.get("exito"),
                "codigo", resultado.getOrDefault("codigo", ""),
                "mensaje", resultado.get("mensaje")));
    }

    /**
     * Compara el estado actual con lo último guardado y agrega un registro por cada diferencia.
     * Se llama después de cada orden: así no hace falta tocar las clases del modelo.
     *
     * @param motivo qué provocó los cambios (por ejemplo, "venta"); se anota en los saldos
     * @return una línea legible por cada cambio, para mostrarla en la consola
     */
    public synchronized List<String> sincronizar(Simulador simulador, String motivo) {
        List<String> cambios = new ArrayList<>();
        for (Transaccion tx : simulador.terminal().transacciones()) {
            String estadoProcesador = simulador.procesador().estadoDe(tx.rrn()).map(Enum::name).orElse("SIN_REGISTRO");
            String firma = tx.estado() + "|" + estadoProcesador + "|" + tx.codigoRespuesta();
            if (!firma.equals(transaccionesVistas.put(tx.rrn(), firma))) {
                cambios.add(String.format("venta RRN %s  Gs. %s  →  en el POS: %s | en la procesadora: %s",
                        tx.rrn(), ConfiguracionComercio.formatearGuaranies(tx.monto()),
                        tx.estado(), estadoProcesador));
                guardar(Tabla.TRANSACCIONES, registro(
                        "rrn", tx.rrn(),
                        "stan", tx.stan(),
                        "lote", tx.lote(),
                        "fechaVenta", tx.fechaHora().format(MOMENTO),
                        "medio", tx.medio().descripcion(),
                        "tarjeta", tx.panEnmascarado(),
                        "tipo", tx.tipoTarjeta().name(),
                        "banco", tx.banco(),
                        "monto", tx.monto(),
                        "cuotas", tx.cuotas(),
                        "estadoPos", tx.estado().name(),
                        "estadoProcesador", estadoProcesador,
                        "codigoRespuesta", tx.codigoRespuesta(),
                        "autorizacion", tx.codigoAutorizacion()));
            }
        }

        for (CuentaCliente cuenta : simulador.cuentas()) {
            long[] actual = {cuenta.disponible(), cuenta.retenido()};
            long[] anterior = saldosVistos.put(cuenta.tarjeta().id(), actual);
            if (anterior == null || anterior[0] != actual[0] || anterior[1] != actual[1]) {
                if (anterior != null) {
                    cambios.add(String.format("saldo %s: disponible %s | retenido %s  (queda Gs. %s / retenido Gs. %s)",
                            cuenta.tarjeta().titular(), conSigno(actual[0] - anterior[0]),
                            conSigno(actual[1] - anterior[1]), ConfiguracionComercio.formatearGuaranies(actual[0]),
                            ConfiguracionComercio.formatearGuaranies(actual[1])));
                }
                guardar(Tabla.SALDOS, registro(
                        "motivo", motivo,
                        "tarjeta", cuenta.tarjeta().panEnmascarado(),
                        "titular", cuenta.tarjeta().titular(),
                        "banco", cuenta.tarjeta().banco(),
                        "variacionDisponible", anterior == null ? 0 : actual[0] - anterior[0],
                        "variacionRetenido", anterior == null ? 0 : actual[1] - anterior[1],
                        "disponible", actual[0],
                        "retenido", actual[1]));
            }
        }

        List<Liquidacion> liquidaciones = simulador.procesador().liquidaciones();
        for (Liquidacion l : liquidaciones.subList(liquidacionesVistas, liquidaciones.size())) {
            cambios.add(String.format("pago  lote %d: ventas Gs. %s - comisión e IVA = el comercio cobra Gs. %s el %s",
                    l.lote(), ConfiguracionComercio.formatearGuaranies(l.bruto()),
                    ConfiguracionComercio.formatearGuaranies(l.neto()), l.fechaPago()));
            guardar(Tabla.LIQUIDACIONES, registro(
                    "lote", l.lote(),
                    "ventas", l.detalle().size(),
                    "bruto", l.bruto(),
                    "comision", l.comision(),
                    "iva", l.ivaComision(),
                    "neto", l.neto(),
                    "fechaPago", l.fechaPago().toString()));
        }
        liquidacionesVistas = liquidaciones.size();
        return cambios;
    }

    private static String conSigno(long variacion) {
        String signo = variacion > 0 ? "+" : variacion < 0 ? "−" : "";
        return signo + ConfiguracionComercio.formatearGuaranies(Math.abs(variacion));
    }

    private synchronized void guardarMensaje(CanalSimulado.Entrada e) {
        Map<String, Object> datos = registro(
                "mti", e.mensaje().tipo().codigo(),
                "descripcion", e.mensaje().tipo().descripcion(),
                "sentido", e.haciaPos() ? "Procesadora → POS" : "POS → Procesadora",
                "entregado", e.entregado(),
                "rrn", e.mensaje().tiene(CampoIso.RRN) ? e.mensaje().obtener(CampoIso.RRN) : "",
                "codigoRespuesta", e.mensaje().tiene(CampoIso.CODIGO_RESPUESTA)
                        ? e.mensaje().obtener(CampoIso.CODIGO_RESPUESTA) : "",
                "trama", e.mensaje().toString());
        datos.put("momento", e.momento().format(MOMENTO)); // La hora en que viajó, no la de ahora.
        guardar(Tabla.MENSAJES, datos);
    }

    // ------------------------------------------------------------------ Consultas

    /** Los registros más recientes de una tabla, del más nuevo al más viejo, como arreglo JSON. */
    public synchronized String leer(Tabla tabla) {
        List<String> lineas = lineas(tabla);
        List<String> ultimas = new ArrayList<>(lineas.subList(Math.max(0, lineas.size() - MAXIMO_LECTURA), lineas.size()));
        Collections.reverse(ultimas);
        // Cada línea ya es un objeto JSON válido: basta con unirlas entre corchetes.
        return "[" + String.join(",", ultimas) + "]";
    }

    /** Resumen para la página: dónde están los archivos y cuántos registros tiene cada tabla. */
    public synchronized Map<String, Object> resumen() {
        List<Map<String, Object>> tablas = new ArrayList<>();
        for (Tabla tabla : Tabla.values()) {
            Map<String, Object> datos = new LinkedHashMap<>();
            datos.put("id", tabla.id());
            datos.put("nombre", tabla.nombre());
            datos.put("descripcion", tabla.descripcion());
            datos.put("registros", lineas(tabla).size());
            tablas.add(datos);
        }
        Map<String, Object> resumen = new LinkedHashMap<>();
        resumen.put("carpeta", carpeta.toString());
        resumen.put("sesion", sesion);
        resumen.put("maximo", MAXIMO_LECTURA);
        resumen.put("tablas", tablas);
        return resumen;
    }

    public Path carpeta() { return carpeta; }
    public String sesion() { return sesion; }

    // ------------------------------------------------------------------ Archivos

    /** Todo registro empieza con la sesión y el momento, en ese orden. */
    private Map<String, Object> registro(Object... clavesYValores) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("sesion", sesion);
        datos.put("momento", LocalDateTime.now().format(MOMENTO));
        for (int i = 0; i < clavesYValores.length; i += 2) {
            datos.put((String) clavesYValores[i], clavesYValores[i + 1]);
        }
        return datos;
    }

    /**
     * Agrega una línea al final del archivo. Si el disco falla, el simulador sigue funcionando:
     * perder el historial es preferible a dejar una venta a medias.
     */
    private void guardar(Tabla tabla, Map<String, Object> datos) {
        try {
            Files.writeString(carpeta.resolve(tabla.archivo()), Json.escribir(datos) + "\n",
                    StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            if (!avisoErrorMostrado) {
                avisoErrorMostrado = true;
                System.out.println("No se pudo guardar en la base de datos: " + e.getMessage());
            }
        }
    }

    private List<String> lineas(Tabla tabla) {
        try {
            return Files.readAllLines(carpeta.resolve(tabla.archivo()), StandardCharsets.UTF_8).stream()
                    // Descarta líneas incompletas (por ejemplo, si se cortó la luz mientras se escribía).
                    .filter(linea -> linea.startsWith("{") && linea.endsWith("}"))
                    .toList();
        } catch (NoSuchFileException e) {
            return List.of();
        } catch (IOException e) {
            System.out.println("No se pudo leer la base de datos: " + e.getMessage());
            return List.of();
        }
    }
}
