package py.payos.iso8583;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Formato TLV (Tag – Length – Value) del campo 55: etiqueta, largo y valor, en hexadecimal.
 *
 * <pre>
 *      9F26:criptograma de la aplicacion
 *      08:largo de 08 bytes 
 *      A1B2C3D4E5F60708:el criptograma
 * </pre>
 *
 * <p>Etiquetas usadas aquí: 9F26 criptograma (ARQC), 9F27 tipo de criptograma, 9F36 contador del
 * chip (ATC), 9F37 número impredecible, 91 respuesta del banco (ARPC) y 8A código de respuesta.</p>
 */
public final class TlvEmv {
    private TlvEmv() { }

    public static String codificar(Map<String, String> etiquetas) {
        StringBuilder salida = new StringBuilder();
        etiquetas.forEach((etiqueta, valor) ->
                salida.append(etiqueta).append(String.format("%02X", valor.length() / 2)).append(valor));
        return salida.toString();
    }

    public static Map<String, String> decodificar(String texto) {
        Map<String, String> etiquetas = new LinkedHashMap<>();
        int posicion = 0;
        try {
            while (posicion < texto.length()) {
                // Regla EMV: si los 5 bits bajos del primer byte están en 1, la etiqueta ocupa 2 bytes.
                int primerByte = Integer.parseInt(texto.substring(posicion, posicion + 2), 16);
                int largoEtiqueta = (primerByte & 0x1F) == 0x1F ? 4 : 2;
                String etiqueta = texto.substring(posicion, posicion + largoEtiqueta);
                posicion += largoEtiqueta;
                int largoValor = Integer.parseInt(texto.substring(posicion, posicion + 2), 16) * 2;
                posicion += 2;
                etiquetas.put(etiqueta, texto.substring(posicion, posicion + largoValor));
                posicion += largoValor;
            }
        } catch (IndexOutOfBoundsException | NumberFormatException e) {
            throw new ErrorFormatoIso("Los datos EMV del campo 55 están mal formados");
        }
        return etiquetas;
    }
}
