package py.payos.seguridad;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;

/**
 * Criptogramas EMV: la razón por la que un chip no se puede clonar como una banda magnética.
 *
 * <pre>
 *   1. El POS le pasa al CHIP el importe y un número impredecible.
 *   2. El CHIP calcula el ARQC con su clave secreta.          (etiqueta 9F26)
 *   3. El POS solo lo transporta en el campo 55. NO puede validarlo: no tiene la clave.
 *   4. El BANCO repite el cálculo. Si coincide, la tarjeta es auténtica y el importe no cambió.
 *   5. El BANCO contesta con un ARPC, con el que demuestra ser el banco verdadero. (etiqueta 91)
 * </pre>
 *
 * <p>Simplificación: EMV real usa 3DES o AES con otro formato de datos. Aquí se usa HMAC-SHA256
 * recortado a 8 bytes, que conserva la idea y es más fácil de explicar.</p>
 */
public final class CriptogramaEmv {
    /** IMK: clave maestra del emisor. Ficticia. De ella se derivan las claves de cada tarjeta. */
    private static final byte[] CLAVE_MAESTRA_EMISOR =
            "PAYOS-IMK-SOLO-PARA-SIMULACION".getBytes(StandardCharsets.US_ASCII);

    private CriptogramaEmv() { }

    /**
     * Cada tarjeta tiene su propia clave, calculada a partir de su número. Ventaja: el banco no
     * necesita guardar millones de claves, porque las vuelve a calcular cuando las precisa.
     */
    public static byte[] derivarClaveTarjeta(String pan) {
        return Cripto.hmac(CLAVE_MAESTRA_EMISOR, pan);
    }

    /** Número impredecible (etiqueta 9F37) que impide reutilizar un criptograma grabado antes. */
    public static String nuevoNumeroImpredecible() {
        return Cripto.hexAleatorio(4);
    }

    /** ARQC: 8 bytes (16 letras en hexadecimal) que dependen de todos los datos de la compra. */
    public static String calcularArqc(byte[] claveTarjeta, long monto, String numeroImpredecible, int contador) {
        String datos = monto + "|" + numeroImpredecible + "|" + contador;
        return Cripto.aHex(Arrays.copyOf(Cripto.hmac(claveTarjeta, datos), 8));
    }

    /** El banco recalcula el ARQC y lo compara con el recibido. */
    public static boolean verificarArqc(String pan, String arqc, long monto, String numeroImpredecible, int contador) {
        String esperado = calcularArqc(derivarClaveTarjeta(pan), monto, numeroImpredecible, contador);
        // Comparación en tiempo constante: no revela por demora cuántas letras coinciden.
        return MessageDigest.isEqual(
                esperado.getBytes(StandardCharsets.US_ASCII), arqc.getBytes(StandardCharsets.US_ASCII));
    }

    /** ARPC: respuesta del banco, que combina el ARQC recibido con el código de respuesta. */
    public static String calcularArpc(String pan, String arqc, String codigoRespuesta) {
        byte[] huella = Cripto.hmac(derivarClaveTarjeta(pan), arqc + "|" + codigoRespuesta);
        return Cripto.aHex(Arrays.copyOf(huella, 8));
    }
}
