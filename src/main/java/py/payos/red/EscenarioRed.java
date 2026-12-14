package py.payos.red;

/**
 * Situaciones de red que se pueden provocar desde la pantalla para mostrar cómo reacciona el POS.
 *
 * <p>Elegir un escenario no hace nada por sí solo: cambia cómo se comporta la red en las
 * <b>próximas</b> operaciones. El efecto se ve al cobrar.</p>
 */
public enum EscenarioRed {
    NORMAL("Red normal",
            "Los mensajes llegan bien en ambos sentidos.",
            "Cobre normalmente. Si quedó una reversa pendiente, sale primero, antes de la venta."),

    /** El caso más delicado: el banco YA retuvo el dinero, pero el POS no se enteró. */
    RESPUESTA_PERDIDA("Se pierde la respuesta",
            "El banco aprueba y retiene el dinero, pero la respuesta (0210) se pierde y el POS no se entera. "
                    + "Ante la duda, el POS envía una reversa (0420) y el dinero se libera.",
            "Haga una venta: el ticket dirá que no se cobró, en Mensajes verá la 0210 perdida y la 0420, "
                    + "y el saldo del cliente queda igual que antes."),

    /** No pasa nada en ninguna dirección: la reversa tampoco sale y queda guardada. */
    SIN_LINEA("Sin conexión",
            "Nada llega a la procesadora. La reversa no puede salir y queda guardada en el POS.",
            "Haga una venta: queda una reversa pendiente (se ve abajo en la pantalla del POS). "
                    + "Después vuelva a «Red normal» y cobre otra vez: primero sale la reversa y luego la venta."),

    /** La red repite el mensaje. El procesador debe cobrar una sola vez. */
    MENSAJE_DUPLICADO("Mensaje duplicado",
            "La compra llega dos veces a la procesadora. La reconoce como repetida y cobra una sola vez.",
            "Haga una venta: en Mensajes verá dos 0200 iguales y dos 0210, pero al cliente se le retiene "
                    + "el importe una sola vez.");

    private final String nombre;
    private final String explicacion;
    private final String comoProbar;

    EscenarioRed(String nombre, String explicacion, String comoProbar) {
        this.nombre = nombre;
        this.explicacion = explicacion;
        this.comoProbar = comoProbar;
    }

    public String nombre() { return nombre; }
    public String explicacion() { return explicacion; }
    /** Qué hacer para ver el efecto, ya que elegir el escenario no hace nada visible. */
    public String comoProbar() { return comoProbar; }
}
