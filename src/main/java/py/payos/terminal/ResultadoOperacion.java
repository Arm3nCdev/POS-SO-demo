package py.payos.terminal;

/**
 * Lo que la terminal informa al terminar una operación.
 *
 * @param exito       {@code true} solo si la operación se completó
 * @param codigo      código del banco (campo 39), o vacío si la terminal la frenó antes de enviarla
 * @param mensaje     texto para la pantalla del POS
 * @param comprobante ticket para imprimir, o vacío si no corresponde
 */
public record ResultadoOperacion(boolean exito, String codigo, String mensaje, String comprobante) {

    /** La terminal rechazó la operación sin consultar al banco (dato mal cargado, sin red, etc.). */
    static ResultadoOperacion error(String mensaje) {
        return new ResultadoOperacion(false, "", mensaje, "");
    }
}
