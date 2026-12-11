package py.payos.red;

/** Situaciones de red que se pueden provocar desde la pantalla para mostrar cómo reacciona el POS. */
public enum EscenarioRed {
    NORMAL("Red normal", "Los mensajes llegan bien en ambos sentidos."),

    /** El caso más delicado: el banco YA retuvo el dinero, pero el POS no se enteró. */
    RESPUESTA_PERDIDA("Se pierde la respuesta",
            "El banco aprueba y retiene el dinero, pero el POS no se entera. Envía una reversa (0420) y se libera."),

    /** No pasa nada en ninguna dirección: la reversa tampoco sale y queda guardada. */
    SIN_LINEA("Sin conexión",
            "Nada llega. La reversa queda guardada y se reenvía al volver la red, antes de la próxima operación."),

    /** La red repite el mensaje. El procesador debe cobrar una sola vez. */
    MENSAJE_DUPLICADO("Mensaje duplicado",
            "La compra llega dos veces. El procesador la reconoce y cobra una sola vez.");

    private final String nombre;
    private final String explicacion;

    EscenarioRed(String nombre, String explicacion) {
        this.nombre = nombre;
        this.explicacion = explicacion;
    }

    public String nombre() { return nombre; }
    public String explicacion() { return explicacion; }
}
