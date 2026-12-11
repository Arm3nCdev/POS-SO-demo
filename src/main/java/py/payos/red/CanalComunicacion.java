package py.payos.red;

/**
 * El "cable" entre el POS y el procesador: recibe bytes y devuelve bytes.
 *
 * <p>Es una interfaz para que la terminal no dependa de cómo viajan los datos. Hoy se usa un
 * canal simulado dentro del mismo programa; mañana podría escribirse otro que use una conexión
 * TCP/IP o 4G real, sin cambiar una sola línea de la terminal.</p>
 */
public interface CanalComunicacion {
    /**
     * Envía una trama y espera la respuesta.
     *
     * @throws SinRespuestaException si se agota el tiempo de espera
     */
    byte[] enviar(byte[] solicitud) throws SinRespuestaException;
}
