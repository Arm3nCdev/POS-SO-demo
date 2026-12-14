package py.payos.web;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Conversión mínima entre Java y JSON, el formato con que la página web y el servidor se hablan.
 *
 * <p>Java no trae un conversor propio. Se escribió este, pequeño, para que el proyecto funcione sin
 * descargar nada. En un sistema profesional se usaría una biblioteca probada, como Jackson.</p>
 */
public final class Json {
    private Json() { }

    // ------------------------------------------------------------------ Java → JSON

    /** Admite mapas, listas, textos, números, booleanos y null. También la usa la base de datos. */
    public static String escribir(Object valor) {
        StringBuilder salida = new StringBuilder();
        escribir(valor, salida);
        return salida.toString();
    }

    private static void escribir(Object valor, StringBuilder salida) {
        if (valor == null || valor instanceof Number || valor instanceof Boolean) {
            salida.append(valor);
        } else if (valor instanceof Map<?, ?> mapa) {
            salida.append('{');
            String separador = "";
            for (Map.Entry<?, ?> entrada : mapa.entrySet()) {
                salida.append(separador);
                escribirTexto(entrada.getKey().toString(), salida);
                salida.append(':');
                escribir(entrada.getValue(), salida);
                separador = ",";
            }
            salida.append('}');
        } else if (valor instanceof Iterable<?> lista) {
            salida.append('[');
            for (Iterator<?> it = lista.iterator(); it.hasNext(); ) {
                escribir(it.next(), salida);
                if (it.hasNext()) {
                    salida.append(',');
                }
            }
            salida.append(']');
        } else {
            escribirTexto(valor.toString(), salida);
        }
    }

    /** Las comillas, barras y caracteres invisibles deben "escaparse" para no romper el formato. */
    private static void escribirTexto(String texto, StringBuilder salida) {
        salida.append('"');
        for (char c : texto.toCharArray()) {
            switch (c) {
                case '"' -> salida.append("\\\"");
                case '\\' -> salida.append("\\\\");
                case '\n' -> salida.append("\\n");
                default -> {
                    if (c < 0x20) {
                        salida.append(String.format("\\u%04x", (int) c));
                    } else {
                        salida.append(c);
                    }
                }
            }
        }
        salida.append('"');
    }

    // ------------------------------------------------------------------ JSON → Java

    /**
     * Lee un objeto simple, sin objetos ni listas en su interior: es lo único que envía la página.
     * Ejemplo: {@code {"monto":150000,"medio":"CHIP","pin":"1234"}}
     *
     * @throws IllegalArgumentException si el texto no respeta el formato
     */
    static Map<String, Object> leerObjeto(String texto) {
        return new Analizador(texto).objeto();
    }

    /** Avanza por el texto carácter a carácter, reconociendo las partes. */
    private static final class Analizador {
        private final String texto;
        private int posicion;

        Analizador(String texto) { this.texto = texto; }

        Map<String, Object> objeto() {
            Map<String, Object> resultado = new LinkedHashMap<>();
            exigir('{');
            if (siguiente() == '}') {
                posicion++;
            } else {
                char separador;
                do {
                    String clave = cadena();
                    exigir(':');
                    resultado.put(clave, valor());
                    separador = siguiente();
                    posicion++;
                } while (separador == ',');
                if (separador != '}') {
                    throw error();
                }
            }
            if (!texto.substring(posicion).isBlank()) {
                throw error();
            }
            return resultado;
        }

        private Object valor() {
            if (siguiente() == '"') {
                return cadena();
            }
            int inicio = posicion;
            while (posicion < texto.length() && ",} \t\r\n".indexOf(texto.charAt(posicion)) < 0) {
                posicion++;
            }
            String literal = texto.substring(inicio, posicion);
            return switch (literal) {
                case "null" -> null;
                case "true" -> true;
                case "false" -> false;
                default -> {
                    // Solo enteros: el guaraní no tiene centavos, así que "100.5" es un error.
                    if (!literal.matches("-?[0-9]{1,18}")) {
                        throw error();
                    }
                    yield Long.parseLong(literal);
                }
            };
        }

        private String cadena() {
            exigir('"');
            int fin = texto.indexOf('"', posicion);
            String contenido = fin < 0 ? "\\" : texto.substring(posicion, fin);
            if (contenido.indexOf('\\') >= 0) {
                throw error(); // Texto sin cerrar, o con escapes que la página nunca envía.
            }
            posicion = fin + 1;
            return contenido;
        }

        /** Saltea los espacios y devuelve el próximo carácter, sin consumirlo. */
        private char siguiente() {
            while (posicion < texto.length() && Character.isWhitespace(texto.charAt(posicion))) {
                posicion++;
            }
            if (posicion == texto.length()) {
                throw error();
            }
            return texto.charAt(posicion);
        }

        private void exigir(char esperado) {
            if (siguiente() != esperado) {
                throw error();
            }
            posicion++;
        }

        private static IllegalArgumentException error() {
            return new IllegalArgumentException("Los datos enviados no son válidos");
        }
    }
}
