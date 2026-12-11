package py.payos.modelo;

import py.payos.ConfiguracionComercio;

/**
 * Forma en que el cliente presenta su medio de pago ante el POS.
 *
 * <p>Cada forma tiene un "modo de entrada" (campo 22 de ISO 8583) de 3 dígitos. Los dos
 * primeros dicen cómo se leyeron los datos y el tercero, si la terminal puede pedir PIN.
 * El banco usa este dato para medir el riesgo: no es igual de seguro un chip que una banda.</p>
 */
public enum MedioPago {
    /** Tarjeta insertada. El chip genera un criptograma distinto en cada compra. */
    CHIP("051", "CHIP"),
    /** Tarjeta o celular apoyado (NFC). También genera criptograma. */
    SIN_CONTACTO("071", "SIN CONTACTO"),
    /** Banda magnética. Los datos son fijos y se pueden copiar: es el medio menos seguro. */
    BANDA("021", "BANDA"),
    /** Código QR mostrado por el POS y pagado desde la aplicación del banco. */
    QR("031", "QR");

    private final String modoEntrada;
    private final String descripcion;

    MedioPago(String modoEntrada, String descripcion) {
        this.modoEntrada = modoEntrada;
        this.descripcion = descripcion;
    }

    public String modoEntrada() { return modoEntrada; }

    public String descripcion() { return descripcion; }

    /** Solo el chip y el NFC tienen un procesador capaz de generar el criptograma EMV. */
    public boolean generaCriptograma() {
        return this == CHIP || this == SIN_CONTACTO;
    }

    /**
     * Indica si hay que pedir el PIN en el teclado del POS.
     *
     * <p>Con QR nunca se pide en el POS: el cliente ya se identificó en la aplicación de su
     * banco. Sin contacto se omite en montos bajos, para agilizar la fila. Simplificación: en
     * la vida real algunas tarjetas de crédito se validan con firma en lugar de PIN.</p>
     */
    public boolean requierePin(long monto) {
        return switch (this) {
            case QR -> false;
            case SIN_CONTACTO -> monto > ConfiguracionComercio.LIMITE_SIN_PIN;
            case CHIP, BANDA -> true;
        };
    }

    /** Camino inverso: el procesador recibe el campo 22 y averigua qué medio se usó. */
    public static MedioPago desdeModoEntrada(String modo) {
        for (MedioPago medio : values()) {
            if (medio.modoEntrada.equals(modo)) {
                return medio;
            }
        }
        throw new IllegalArgumentException("Modo de entrada desconocido: " + modo);
    }
}
