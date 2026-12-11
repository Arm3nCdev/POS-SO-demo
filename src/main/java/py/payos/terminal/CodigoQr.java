package py.payos.terminal;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import py.payos.ConfiguracionComercio;

/**
 * Cobro con QR dinámico: el POS genera un código distinto para cada venta, con el importe incluido.
 *
 * <p>El texto sigue la estructura del estándar internacional EMVCo, formado por bloques
 * "identificador (2) + largo (2) + valor". Por ejemplo, {@code 5303600} significa: campo 53
 * (moneda), de 3 caracteres, con valor 600 (guaraní).</p>
 *
 * <p>No es un QR pagable: usa identificadores ficticios y no está registrado en ninguna red. En
 * Paraguay el formato interoperable entre bancos lo define el estándar local PY-QR.</p>
 *
 * @param id        referencia del cobro
 * @param monto     importe a pagar
 * @param contenido texto que estaría codificado en la imagen
 * @param vence     momento a partir del cual ya no se puede pagar
 */
public record CodigoQr(String id, long monto, String contenido, Instant vence) {
    private static final Duration VALIDEZ = Duration.ofMinutes(3);

    static CodigoQr generar(String id, long monto) {
        String cuentaComercio = bloque("00", "py.payos.demo") + bloque("01", ConfiguracionComercio.ID_COMERCIO);
        String texto = bloque("00", "01")                             // Versión del formato
                + bloque("01", "12")                                  // 12 = dinámico, de un solo uso
                + bloque("26", cuentaComercio)                        // A quién se le paga
                + bloque("52", ConfiguracionComercio.RUBRO)           // Rubro del comercio
                + bloque("53", ConfiguracionComercio.MONEDA)          // Moneda
                + bloque("54", String.valueOf(monto))                 // Importe
                + bloque("58", ConfiguracionComercio.PAIS)            // País
                + bloque("59", ConfiguracionComercio.NOMBRE)          // Nombre (hasta 25 caracteres)
                + bloque("60", ConfiguracionComercio.CIUDAD)          // Ciudad
                + bloque("62", bloque("05", id))                      // Referencia de esta venta
                + "6304";                                             // Control: se calcula sobre todo lo anterior
        return new CodigoQr(id, monto, texto + crc16(texto), Instant.now().plus(VALIDEZ));
    }

    boolean vencido() {
        return Instant.now().isAfter(vence);
    }

    private static String bloque(String identificador, String valor) {
        return identificador + String.format("%02d", valor.length()) + valor;
    }

    /**
     * CRC-16 (variante CCITT, polinomio 1021): número de control que detecta errores de lectura.
     * Si la cámara lee mal un solo carácter, el resultado no coincide y la app descarta el código.
     */
    static String crc16(String texto) {
        int crc = 0xFFFF;
        for (byte b : texto.getBytes(StandardCharsets.US_ASCII)) {
            crc ^= (b & 0xFF) << 8;
            for (int i = 0; i < 8; i++) {
                crc = (crc & 0x8000) != 0 ? (crc << 1) ^ 0x1021 : crc << 1;
                crc &= 0xFFFF;
            }
        }
        return String.format("%04X", crc);
    }
}
