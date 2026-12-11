package py.payos;

import java.util.Locale;

/**
 * Datos del comercio y reglas del mercado paraguayo, reunidos en un solo lugar.
 *
 * <p>Si cambia una comisión o un límite, se modifica aquí y el resto del programa no se toca.
 * El comercio y sus códigos son FICTICIOS.</p>
 */
public final class ConfiguracionComercio {
    private ConfiguracionComercio() { }

    // ---------- Identificación del comercio ----------
    public static final String NOMBRE = "SUPERMERCADO CENTRAL S.A.";
    public static final String CIUDAD = "ASUNCION";
    /** Código que el procesador asigna al comercio (campo 42). */
    public static final String ID_COMERCIO = "MID-PY-77890";
    /** Código de esta caja en particular (campo 41). Un comercio puede tener muchas terminales. */
    public static final String ID_TERMINAL = "TID-0042";
    /** Rubro del comercio según la tabla internacional MCC: 5411 = supermercados. */
    public static final String RUBRO = "5411";

    // ---------- Paraguay ----------
    /** Código ISO 4217 del guaraní (PYG). Coincide con el código numérico del país. */
    public static final String MONEDA = "600";
    public static final String PAIS = "PY";

    /**
     * Hasta este monto, el pago sin contacto no pide PIN. Es un valor de REFERENCIA tomado de
     * notas de prensa locales: cada emisor puede fijar otro y el límite cambia con el tiempo.
     */
    public static final long LIMITE_SIN_PIN = 100_000;

    /** Tope por operación de esta terminal. Es una regla propia del simulador. */
    public static final long MONTO_MAXIMO = 50_000_000;

    /** Máximo de cuotas con tarjeta de crédito. Es una regla propia del simulador. */
    public static final int CUOTAS_MAXIMAS = 24;

    // ---------- Comisiones ----------
    /*
     * Se expresan en "puntos básicos" (1 % = 100) para calcular siempre con números enteros.
     *
     * El Banco Central del Paraguay fijó topes vigentes desde el 1 de julio de 2026: 3 % para
     * crédito y 2 % para débito (antes eran 4 % y 3 %). El simulador cobra el máximo; un
     * comercio real puede negociar menos con su procesadora.
     */
    public static final int COMISION_CREDITO = 300;
    public static final int COMISION_DEBITO = 200;

    /**
     * IVA sobre la comisión (10 %, tasa general). Supuesto del simulador: se suma aparte de la
     * comisión. No se modelan las retenciones de impuestos que pueda sufrir el comercio.
     */
    public static final int IVA = 1000;

    /**
     * Aplica un porcentaje en puntos básicos y redondea al guaraní más cercano.
     * Ejemplo: porcentaje(80.000, 200) = 1.600. El 5.000 sumado es "medio" divisor, que es el
     * truco habitual para redondear en una división entera.
     */
    public static long porcentaje(long monto, int puntosBasicos) {
        return (monto * puntosBasicos + 5_000) / 10_000;
    }

    /** Escribe un importe como se usa en Paraguay, con punto de miles: 1.250.000. */
    public static String formatearGuaranies(long monto) {
        return String.format(Locale.GERMANY, "%,d", monto);
    }
}
