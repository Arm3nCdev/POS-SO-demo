package py.payos.iso8583;

/**
 * Catálogo de los campos ("Data Elements") de ISO 8583 que usa el simulador.
 *
 * <p>ISO 8583 es el idioma que hablan los POS, los cajeros y los bancos. La norma define 128
 * campos y cada procesadora usa los que necesita. Para poder leer una trama, ambas partes deben
 * conocer el formato de cada campo:</p>
 * <ul>
 *   <li><b>FIJO</b>: siempre ocupa lo mismo. Se completa con ceros o espacios.</li>
 *   <li><b>LLVAR</b>: largo variable, precedido por 2 dígitos que dicen cuánto ocupa.</li>
 *   <li><b>LLLVAR</b>: igual, pero con 3 dígitos (hasta 999 caracteres).</li>
 * </ul>
 */
public enum CampoIso {
    PAN(2, "Número de tarjeta (PAN)", Formato.LLVAR, 19, true),
    CODIGO_PROCESO(3, "Código de proceso", Formato.FIJO, 6, true),
    MONTO(4, "Importe", Formato.FIJO, 12, true),
    STAN(11, "Número de seguimiento (STAN)", Formato.FIJO, 6, true),
    HORA(12, "Hora local (HHMMSS)", Formato.FIJO, 6, true),
    FECHA(13, "Fecha local (MMDD)", Formato.FIJO, 4, true),
    VENCIMIENTO(14, "Vencimiento de la tarjeta (AAMM)", Formato.FIJO, 4, true),
    MODO_ENTRADA(22, "Modo de lectura", Formato.FIJO, 3, true),
    RRN(37, "Referencia de la operación (RRN)", Formato.FIJO, 12, false),
    AUTORIZACION(38, "Código de autorización", Formato.FIJO, 6, false),
    CODIGO_RESPUESTA(39, "Código de respuesta", Formato.FIJO, 2, false),
    ID_TERMINAL(41, "Identificador de la terminal", Formato.FIJO, 8, false),
    ID_COMERCIO(42, "Identificador del comercio", Formato.FIJO, 15, false),
    CUOTAS(48, "Cantidad de cuotas (uso privado)", Formato.LLLVAR, 2, true),
    MONEDA(49, "Moneda (600 = guaraní)", Formato.FIJO, 3, true),
    BLOQUE_PIN(52, "PIN cifrado (PIN block)", Formato.FIJO, 16, false),
    DATOS_EMV(55, "Datos del chip (EMV)", Formato.LLLVAR, 510, false),
    LOTE(60, "Número de lote (uso privado)", Formato.LLLVAR, 6, true),
    KSN(61, "Número de serie de clave, KSN (uso privado)", Formato.LLLVAR, 20, false),
    TOTALES(63, "Totales del lote (uso privado)", Formato.LLLVAR, 32, true),
    DATOS_ORIGINALES(90, "Datos del mensaje original", Formato.FIJO, 42, true);

    /** Forma en que se indica el largo del campo. */
    public enum Formato {
        FIJO(0), LLVAR(2), LLLVAR(3);

        /** Cuántos dígitos ocupa el prefijo de largo. */
        final int digitosDeLargo;

        Formato(int digitosDeLargo) { this.digitosDeLargo = digitosDeLargo; }
    }

    private final int numero;
    private final String descripcion;
    private final Formato formato;
    private final int largoMaximo;
    private final boolean numerico;

    CampoIso(int numero, String descripcion, Formato formato, int largoMaximo, boolean numerico) {
        this.numero = numero;
        this.descripcion = descripcion;
        this.formato = formato;
        this.largoMaximo = largoMaximo;
        this.numerico = numerico;
    }

    public int numero() { return numero; }
    public String descripcion() { return descripcion; }
    public Formato formato() { return formato; }
    public int largoMaximo() { return largoMaximo; }
    public boolean numerico() { return numerico; }

    /** Busca un campo por su número, o devuelve {@code null} si el simulador no lo conoce. */
    public static CampoIso porNumero(int numero) {
        for (CampoIso campo : values()) {
            if (campo.numero == numero) {
                return campo;
            }
        }
        return null;
    }
}
