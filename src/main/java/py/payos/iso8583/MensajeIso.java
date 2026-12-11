package py.payos.iso8583;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;
import py.payos.iso8583.CampoIso.Formato;
import py.payos.modelo.Tarjeta;

/**
 * Un mensaje ISO 8583: lo arma campo por campo y lo convierte a bytes, y viceversa.
 * <p><b>¿Qué es el bitmap?</b> Como los campos van pegados y sin nombre, hace falta un índice.
 * El bitmap son 64 bits, uno por campo: el bit 4 encendido significa "viene el campo 4". Se
 * escribe en hexadecimal (16 letras). Si hay campos mayores a 64 se enciende el bit 1 y se
 * agrega un segundo bitmap para los campos 65 a 128.</p>
 *
 * <p>Simplificación: se transmite en texto ASCII para que se pueda leer a simple vista. Muchas
 * redes reales usan formatos binarios más compactos (BCD).</p>
 */
public final class MensajeIso {
    private final TipoMensaje tipo;

    /** TreeMap mantiene los campos ordenados por número, que es el orden exigido por la norma. */
    private final Map<CampoIso, String> campos = new TreeMap<>();

    public MensajeIso(TipoMensaje tipo) {
        this.tipo = tipo;
    }

    /**
     * Agrega un campo, después de validarlo. Devuelve el mismo mensaje para encadenar llamadas.
     * Los campos fijos se completan: los numéricos con ceros a la izquierda ("5" → "000005") y
     * los de texto con espacios a la derecha.
     */
    public MensajeIso poner(CampoIso campo, String valor) {
        if (valor == null || valor.isEmpty()) {
            throw new ErrorFormatoIso("El campo " + campo.numero() + " está vacío");
        }
        if (valor.length() > campo.largoMaximo()) {
            throw new ErrorFormatoIso("El campo " + campo.numero() + " supera el largo permitido");
        }
        // "[ -~]" abarca todos los caracteres ASCII visibles, del espacio a la tilde.
        if (campo.numerico() ? !valor.matches("[0-9]+") : !valor.matches("[ -~]+")) {
            throw new ErrorFormatoIso("El campo " + campo.numero() + " tiene caracteres no válidos");
        }
        String completo = valor;
        if (campo.formato() == Formato.FIJO) {
            String relleno = (campo.numerico() ? "0" : " ").repeat(campo.largoMaximo() - valor.length());
            completo = campo.numerico() ? relleno + valor : valor + relleno;
        }
        campos.put(campo, completo);
        return this;
    }

    /** Lee un campo obligatorio. Si falta, el mensaje está mal formado. */
    public String obtener(CampoIso campo) {
        String valor = campos.get(campo);
        if (valor == null) {
            throw new ErrorFormatoIso("Falta el campo obligatorio " + campo.numero());
        }
        return valor.stripTrailing();
    }

    public boolean tiene(CampoIso campo) {
        return campos.containsKey(campo);
    }

    /** Copia campos desde otro mensaje; los que no estén presentes se ignoran. */
    public MensajeIso copiar(MensajeIso origen, CampoIso... aCopiar) {
        for (CampoIso campo : aCopiar) {
            if (origen.tiene(campo)) {
                campos.put(campo, origen.campos.get(campo));
            }
        }
        return this;
    }

    public TipoMensaje tipo() { return tipo; }

    // ------------------------------------------------------------------ Empaquetar

    /** Convierte el mensaje en los bytes que viajan por la red. */
    public byte[] empaquetar() {
        return toString().getBytes(StandardCharsets.US_ASCII);
    }

    /** La trama como texto. Para mostrarla en pantalla, usar antes {@link #paraAuditoria()}. */
    @Override
    public String toString() {
        StringBuilder cuerpo = new StringBuilder();
        long primario = 0;
        long secundario = 0;
        for (Map.Entry<CampoIso, String> entrada : campos.entrySet()) {
            CampoIso campo = entrada.getKey();
            String valor = entrada.getValue();

            // El bit 1 es el de más a la izquierda: por eso se desplaza (64 - número) lugares.
            if (campo.numero() <= 64) {
                primario |= 1L << (64 - campo.numero());
            } else {
                secundario |= 1L << (128 - campo.numero());
            }

            int digitos = campo.formato().digitosDeLargo;
            if (digitos > 0) {
                cuerpo.append(String.format("%0" + digitos + "d", valor.length()));
            }
            cuerpo.append(valor);
        }
        if (secundario != 0) {
            primario |= 1L << 63; // Bit 1: "atención, hay un segundo bitmap".
        }
        String mapa = String.format("%016X", primario);
        if (secundario != 0) {
            mapa += String.format("%016X", secundario);
        }
        return tipo.codigo() + mapa + cuerpo;
    }

    // ------------------------------------------------------------------ Desempaquetar

    /**
     * Reconstruye el mensaje a partir de los bytes recibidos.
     * Lee el MTI, luego el bitmap, y con él sabe qué campos vienen y en qué orden.
     *
     * @throws ErrorFormatoIso si la trama está cortada, le sobran datos o trae campos desconocidos
     */
    public static MensajeIso desempaquetar(byte[] bytes) {
        Lector lector = new Lector(new String(bytes, StandardCharsets.US_ASCII));
        MensajeIso mensaje = new MensajeIso(TipoMensaje.desdeCodigo(lector.leer(4)));

        long primario = lector.leerBitmap();
        boolean haySecundario = primario < 0; // En un long, el bit 1 encendido lo hace negativo.
        long secundario = haySecundario ? lector.leerBitmap() : 0;

        for (int numero = 2; numero <= 128; numero++) {
            boolean presente = numero <= 64
                    ? (primario >>> (64 - numero) & 1) == 1
                    : (secundario >>> (128 - numero) & 1) == 1;
            if (!presente) {
                continue;
            }
            CampoIso campo = CampoIso.porNumero(numero);
            if (campo == null) {
                throw new ErrorFormatoIso("Campo no soportado: " + numero);
            }
            int digitos = campo.formato().digitosDeLargo;
            int largo = digitos == 0 ? campo.largoMaximo() : lector.leerNumero(digitos);
            mensaje.poner(campo, lector.leer(largo));
        }
        lector.verificarFin();
        return mensaje;
    }

    /** Recorre el texto de izquierda a derecha, recordando la posición y controlando los límites. */
    private static final class Lector {
        private final String texto;
        private int posicion;

        Lector(String texto) { this.texto = texto; }

        String leer(int cantidad) {
            if (posicion + cantidad > texto.length()) {
                throw new ErrorFormatoIso("La trama está incompleta");
            }
            String parte = texto.substring(posicion, posicion + cantidad);
            posicion += cantidad;
            return parte;
        }

        int leerNumero(int digitos) {
            String parte = leer(digitos);
            if (!parte.matches("[0-9]+")) {
                throw new ErrorFormatoIso("Indicador de largo inválido");
            }
            return Integer.parseInt(parte);
        }

        long leerBitmap() {
            String parte = leer(16);
            if (!parte.matches("[0-9A-F]{16}")) {
                throw new ErrorFormatoIso("Bitmap inválido");
            }
            return Long.parseUnsignedLong(parte, 16);
        }

        void verificarFin() {
            if (posicion != texto.length()) {
                throw new ErrorFormatoIso("Sobran datos al final de la trama");
            }
        }
    }

    // ------------------------------------------------------------------ Auditoría

    /**
     * Copia apta para guardar o mostrar en pantalla, con el número de tarjeta enmascarado.
     * La norma PCI DSS prohíbe que el número completo aparezca en registros.
     */
    public MensajeIso paraAuditoria() {
        MensajeIso copia = new MensajeIso(tipo);
        copia.campos.putAll(campos);
        copia.campos.computeIfPresent(CampoIso.PAN, (campo, pan) -> Tarjeta.enmascarar(pan));
        return copia;
    }

    /** Los campos presentes, en orden. Es una copia: modificarla no altera el mensaje. */
    public Map<CampoIso, String> campos() {
        return new TreeMap<>(campos);
    }
}
