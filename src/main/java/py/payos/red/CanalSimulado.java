package py.payos.red;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import py.payos.iso8583.MensajeIso;
import py.payos.iso8583.TipoMensaje;

/**
 * Red simulada: entrega las tramas al procesador, puede fallar a propósito y lleva una bitácora.
 *
 * <p>Las fallas están aquí y no en la terminal ni en el procesador. Así, esas dos clases quedan
 * igual que en la realidad: ninguna "sabe" que está en una simulación.</p>
 */
public final class CanalSimulado implements CanalComunicacion {
    /** Cantidad de mensajes que se conservan. Evita que la memoria crezca sin límite. */
    private static final int MAXIMO_BITACORA = 100;

    /**
     * Un mensaje visto en la red.
     *
     * @param mensaje   con el número de tarjeta ya enmascarado
     * @param haciaPos  {@code true} si va del procesador al POS
     * @param entregado {@code false} si se perdió en el camino
     */
    public record Entrada(LocalDateTime momento, MensajeIso mensaje, boolean haciaPos, boolean entregado) { }

    /** El destino: una función que recibe la trama y devuelve la respuesta. */
    private final UnaryOperator<byte[]> procesador;
    private final long demoraMs;
    private final List<Entrada> bitacora = new ArrayList<>();
    private EscenarioRed escenario = EscenarioRed.NORMAL;

    /** Reciben cada mensaje apenas se anota (por ejemplo, para guardarlo en disco o mostrarlo). */
    private final List<Consumer<Entrada>> observadores = new ArrayList<>();

    /** @param demoraMs tiempo de viaje simulado; las pruebas automáticas usan 0 */
    public CanalSimulado(UnaryOperator<byte[]> procesador, long demoraMs) {
        this.procesador = procesador;
        this.demoraMs = demoraMs;
    }

    @Override
    public byte[] enviar(byte[] solicitud) throws SinRespuestaException {
        esperar();
        if (escenario == EscenarioRed.SIN_LINEA) {
            anotar(solicitud, false, false);
            throw new SinRespuestaException("Sin conexión con el procesador");
        }

        // Estas dos fallas afectan solo a la compra, para que la reversa posterior sí funcione.
        boolean esCompra = MensajeIso.desempaquetar(solicitud).tipo() == TipoMensaje.COMPRA;

        byte[] respuesta = entregar(solicitud);
        if (esCompra && escenario == EscenarioRed.MENSAJE_DUPLICADO) {
            anotar(respuesta, true, true);
            respuesta = entregar(solicitud); // Llega por segunda vez, idéntica.
        }

        boolean sePierde = esCompra && escenario == EscenarioRed.RESPUESTA_PERDIDA;
        anotar(respuesta, true, !sePierde);
        if (sePierde) {
            throw new SinRespuestaException("La respuesta no llegó a tiempo");
        }
        return respuesta;
    }

    private byte[] entregar(byte[] solicitud) {
        anotar(solicitud, false, true);
        return procesador.apply(solicitud);
    }

    private void anotar(byte[] trama, boolean haciaPos, boolean entregado) {
        MensajeIso seguro = MensajeIso.desempaquetar(trama).paraAuditoria();
        Entrada entrada = new Entrada(LocalDateTime.now(), seguro, haciaPos, entregado);
        bitacora.add(entrada);
        observadores.forEach(o -> o.accept(entrada));
        if (bitacora.size() > MAXIMO_BITACORA) {
            bitacora.remove(0);
        }
    }

    private void esperar() {
        try {
            Thread.sleep(demoraMs);
        } catch (InterruptedException e) {
            // Se vuelve a marcar la interrupción para que el programa pueda cerrarse bien.
            Thread.currentThread().interrupt();
        }
    }

    /** La bitácora en memoria guarda solo los últimos mensajes; el observador los ve todos. */
    public void observar(Consumer<Entrada> nuevo) { observadores.add(nuevo); }
    public void cambiarEscenario(EscenarioRed nuevo) { escenario = nuevo; }
    public EscenarioRed escenario() { return escenario; }
    public List<Entrada> bitacora() { return List.copyOf(bitacora); }
}
