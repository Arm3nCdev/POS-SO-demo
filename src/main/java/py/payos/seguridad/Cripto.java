package py.payos.seguridad;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Herramientas criptográficas compartidas. Usa solo las que trae Java.
 *
 * <p><b>AVISO:</b> las claves de este paquete están escritas en el código porque es un simulador.
 * En un sistema real jamás se hace: viven dentro de un HSM (una caja fuerte electrónica) o del
 * chip seguro de la terminal, y nadie puede leerlas.</p>
 */
final class Cripto {
    private static final SecureRandom AZAR = new SecureRandom();

    private Cripto() { }

    /**
     * HMAC-SHA256: genera una "huella" del texto que solo puede calcular quien tiene la clave.
     * Sirve tanto para firmar datos como para derivar una clave a partir de otra.
     */
    static byte[] hmac(byte[] clave, String texto) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(clave, "HmacSHA256"));
            return mac.doFinal(texto.getBytes(StandardCharsets.US_ASCII));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Java no dispone de HmacSHA256", e);
        }
    }

    static String aHex(byte[] bytes) {
        return HexFormat.of().withUpperCase().formatHex(bytes);
    }

    static byte[] desdeHex(String hex) {
        return HexFormat.of().parseHex(hex);
    }

    /** Bytes aleatorios de calidad criptográfica: no se pueden predecir, a diferencia de Random. */
    static String hexAleatorio(int cantidadBytes) {
        byte[] bytes = new byte[cantidadBytes];
        AZAR.nextBytes(bytes);
        return aHex(bytes);
    }
}
