package py.payos.seguridad;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

/**
 * Protección del PIN entre el teclado del POS y el banco.
 *
 * <p><b>Paso 1 – PIN block, formato 0 de ISO 9564.</b> El PIN se mezcla con el número de tarjeta,
 * para que dos clientes con el mismo PIN no produzcan el mismo resultado:</p>
 * <pre>
 *       04 1234 FFFFFFFFFF     largo (4) + PIN + relleno F
 *   XOR 0000 278901234567      ceros + 12 dígitos de la tarjeta
 * </pre>
 *
 * <p><b>Paso 2 – cifrado con una clave de un solo uso.</b> Es la idea de DUKPT (Derived Unique Key
 * Per Transaction): de una clave base y un contador sale una clave distinta para cada venta. Al
 * mensaje se le agrega el KSN, que contiene ese contador, para que el banco pueda rehacer la
 * clave. Si alguien descubre una, solo le sirve para una operación.</p>
 *
 * <p>Simplificación: la derivación usa HMAC-SHA256 en lugar del algoritmo de la norma ANSI X9.24.
 * Además, en un POS real todo esto ocurre dentro de un teclado blindado que se borra si lo abren.</p>
 */
public final class BloquePin {
    /** BDK: clave base compartida con el procesador. Ficticia. */
    private static final byte[] CLAVE_BASE =
            "PAYOS-BDK-SOLO-PARA-SIMULACION".getBytes(StandardCharsets.US_ASCII);

    /** Primera parte del KSN: identifica el juego de claves y el dispositivo. */
    private static final String PREFIJO_KSN = "FFFF9876543210";

    private BloquePin() { }

    /** KSN de 20 letras: identificación fija (14) + contador de operaciones en hexadecimal (6). */
    public static String armarKsn(int contador) {
        return PREFIJO_KSN + String.format("%06X", contador);
    }

    /** Regla compartida con la terminal, que la controla antes de enviar. */
    public static boolean formatoValido(String pin) {
        return pin != null && pin.matches("[0-9]{4,6}");
    }

    /** Lo ejecuta el POS. Devuelve 16 letras hexadecimales para el campo 52. */
    public static String cifrar(String pin, String pan, String ksn) {
        if (!formatoValido(pin)) {
            throw new IllegalArgumentException("El PIN debe tener entre 4 y 6 dígitos");
        }
        String conRelleno = "0" + pin.length() + pin;
        conRelleno += "F".repeat(16 - conRelleno.length());
        byte[] mezcla = xor(Cripto.desdeHex(conRelleno), bloqueTarjeta(pan));
        return Cripto.aHex(tripleDes(Cipher.ENCRYPT_MODE, mezcla, ksn));
    }

    /**
     * Lo ejecuta el banco dentro de su HSM. Deshace los pasos en orden inverso.
     * Si los datos fueron alterados devuelve una cadena vacía, que nunca coincide con un PIN.
     */
    public static String descifrar(String bloque, String pan, String ksn) {
        if (!bloque.matches("[0-9A-F]{16}")) {
            return "";
        }
        byte[] mezcla = tripleDes(Cipher.DECRYPT_MODE, Cripto.desdeHex(bloque), ksn);
        String claro = Cripto.aHex(xor(mezcla, bloqueTarjeta(pan)));
        int largo = Character.digit(claro.charAt(1), 16);
        String pin = claro.substring(2, Math.min(2 + largo, 16));
        return formatoValido(pin) ? pin : "";
    }

    /** Los 12 últimos dígitos de la tarjeta, sin contar el verificador, precedidos por 4 ceros. */
    private static byte[] bloqueTarjeta(String pan) {
        return Cripto.desdeHex("0000" + pan.substring(pan.length() - 13, pan.length() - 1));
    }

    /** XOR: combina bit a bit. Aplicado dos veces con el mismo dato, devuelve el original. */
    private static byte[] xor(byte[] a, byte[] b) {
        byte[] resultado = new byte[a.length];
        for (int i = 0; i < a.length; i++) {
            resultado[i] = (byte) (a[i] ^ b[i]);
        }
        return resultado;
    }

    /**
     * 3DES, el cifrado histórico del PIN en los POS (hoy se migra a AES). El modo ECB, inseguro
     * para textos largos, es aceptable aquí: se cifra un único bloque con una clave irrepetible.
     */
    private static byte[] tripleDes(int modo, byte[] bloque, String ksn) {
        try {
            byte[] claveUnica = Arrays.copyOf(Cripto.hmac(CLAVE_BASE, ksn), 24);
            Cipher cifrador = Cipher.getInstance("DESede/ECB/NoPadding");
            cifrador.init(modo, new SecretKeySpec(claveUnica, "DESede"));
            return cifrador.doFinal(bloque);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo procesar el PIN block", e);
        }
    }
}
