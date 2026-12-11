package py.payos.modelo;

import py.payos.seguridad.CriptogramaEmv;

/**
 * La tarjeta física que el cliente acerca al POS.
 *
 * <p>Contiene solo lo que una terminal podría leer. El saldo y el PIN NO están aquí: los
 * conoce únicamente el banco (ver {@link CuentaCliente}). Esa separación es una de las ideas
 * centrales del proyecto: <b>el POS no sabe si el cliente tiene dinero, solo pregunta</b>.</p>
 */
public final class Tarjeta {
    private final String id;
    private final String etiqueta;
    private final String pan;
    private final String vencimiento;
    private final String titular;
    private final String marca;
    private final String banco;
    private final TipoTarjeta tipo;

    /** Clave secreta grabada por el banco dentro del chip. Nunca sale: por eso no tiene "getter". */
    private final byte[] claveChip;

    /** ATC: contador interno del chip. Aumenta en cada operación y hace único al criptograma. */
    private int contador;

    /**
     * @param pan         número de la tarjeta (Primary Account Number)
     * @param vencimiento en formato AAMM, como viaja en el campo 14 (3012 = diciembre de 2030)
     */
    public Tarjeta(String id, String etiqueta, String pan, String vencimiento, String titular,
                   String marca, String banco, TipoTarjeta tipo) {
        if (!esPanValido(pan)) {
            throw new IllegalArgumentException("El número de tarjeta no pasa el control de Luhn");
        }
        this.id = id;
        this.etiqueta = etiqueta;
        this.pan = pan;
        this.vencimiento = vencimiento;
        this.titular = titular;
        this.marca = marca;
        this.banco = banco;
        this.tipo = tipo;
        this.claveChip = CriptogramaEmv.derivarClaveTarjeta(pan);
    }

    /**
     * Algoritmo de Luhn: detecta números mal tipeados usando el último dígito como control.
     * Desde la derecha se duplica un dígito sí y otro no; si el doble pasa de 9, se le resta 9.
     * El número es válido cuando la suma total es múltiplo de 10.
     */
    public static boolean esPanValido(String pan) {
        if (pan == null || !pan.matches("\\d{13,19}")) {
            return false;
        }
        int suma = 0;
        boolean duplicar = false;
        for (int i = pan.length() - 1; i >= 0; i--) {
            int digito = pan.charAt(i) - '0';
            if (duplicar) {
                digito *= 2;
                if (digito > 9) {
                    digito -= 9;
                }
            }
            suma += digito;
            duplicar = !duplicar;
        }
        return suma % 10 == 0;
    }

    /**
     * Oculta el centro del número. La norma PCI DSS permite mostrar como máximo los primeros 6
     * (BIN, identifica al banco) y los últimos 4. Conserva el largo original.
     */
    public static String enmascarar(String pan) {
        int ocultos = pan.length() - 10;
        return pan.substring(0, 6) + "*".repeat(ocultos) + pan.substring(pan.length() - 4);
    }

    /** Aumenta el contador del chip y devuelve el valor para la operación que empieza. */
    public int iniciarOperacionChip() {
        contador++;
        return contador;
    }

    /** El CHIP (no el POS) calcula el criptograma ARQC, porque solo él tiene la clave. */
    public String generarArqc(long monto, String numeroImpredecible, int contadorOperacion) {
        return CriptogramaEmv.calcularArqc(claveChip, monto, numeroImpredecible, contadorOperacion);
    }

    public String id() { return id; }
    public String etiqueta() { return etiqueta; }
    public String pan() { return pan; }
    public String panEnmascarado() { return enmascarar(pan); }
    public String vencimiento() { return vencimiento; }
    public String titular() { return titular; }
    public String marca() { return marca; }
    public String banco() { return banco; }
    public TipoTarjeta tipo() { return tipo; }
}
