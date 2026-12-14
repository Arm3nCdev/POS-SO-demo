package py.payos;

import java.awt.Desktop;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.net.BindException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import py.payos.datos.BaseDatos;
import py.payos.web.ServidorWeb;

/**
 * PayOS 6.0 – Simulador didáctico de un POS de cobranza en Paraguay.
 *
 * <p>Punto de entrada: aquí empieza el programa. Inicia el servidor y abre el navegador.</p>
 *
 * <p><b>Orden sugerido para leer el código:</b></p>
 * <ol>
 *   <li>{@link Simulador}: las piezas y cómo se conectan.</li>
 *   <li>{@link py.payos.terminal.TerminalPos}: el recorrido de una venta.</li>
 *   <li>{@link py.payos.iso8583.MensajeIso}: cómo se arma una trama.</li>
 *   <li>{@link py.payos.procesador.SwitchProcesador}: enrutamiento, reversas y cierre.</li>
 *   <li>{@link py.payos.procesador.BancoEmisor}: por qué se aprueba o se rechaza.</li>
 * </ol>
 */
public final class Aplicacion {
    private static final int PUERTO = 8080;

    /** Medio segundo por mensaje: alcanza para ver el "PROCESANDO" en la pantalla del POS. */
    private static final long DEMORA_RED_MS = 500;

    private static final String CARPETA_DATOS = "datos";

    private Aplicacion() { }

    /** @param args opcional: el puerto en el que se quiere iniciar, por ejemplo 9090 */
    public static void main(String[] args) throws IOException {
        // Fuerza UTF-8 para que la consola de Windows muestre bien los acentos.
        System.setOut(new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8));

        int puerto = PUERTO;
        if (args.length > 0) {
            if (!args[0].matches("[0-9]{1,5}") || Integer.parseInt(args[0]) > 65_535) {
                System.out.println("El puerto debe ser un número entre 0 y 65535.");
                System.exit(1);
            }
            puerto = Integer.parseInt(args[0]);
        }

        // El historial se guarda en la carpeta "datos", junto a ejecutar.bat. Sobrevive a los reinicios.
        BaseDatos baseDatos = new BaseDatos(Path.of(CARPETA_DATOS));

        ServidorWeb servidor;
        try {
            servidor = new ServidorWeb(puerto, DEMORA_RED_MS, baseDatos);
        } catch (BindException e) {
            System.out.println("El puerto " + puerto + " está ocupado. Cierre el otro programa o use otro: ejecutar.bat 9090");
            System.exit(1);
            return;
        }
        servidor.iniciar();

        String direccion = "http://127.0.0.1:" + servidor.puerto();
        System.out.println("PayOS iniciado. Abra " + direccion + " (Ctrl+C para detener)");
        System.out.println("Base de datos: " + baseDatos.carpeta() + "  (sesión " + baseDatos.sesion() + ")");
        abrirNavegador(direccion);
    }

    /** Comodidad: si no se puede abrir el navegador, el programa sigue y se entra a mano. */
    private static void abrirNavegador(String direccion) {
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().browse(URI.create(direccion));
            }
        } catch (IOException | UnsupportedOperationException e) {
            System.out.println("No se pudo abrir el navegador automáticamente.");
        }
    }
}
