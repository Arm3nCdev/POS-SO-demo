package py.payos.iso8583;

/**
 * Códigos del campo 39: el veredicto sobre la operación.
 *
 * <p>Solo "00" significa aprobada. El cajero ve el mensaje corto; el código sirve para soporte.</p>
 */
public enum CodigoRespuesta {
    APROBADA("00", "APROBADA"),
    COMERCIO_INVALIDO("03", "COMERCIO O TERMINAL NO HABILITADOS"),
    NO_HONRAR("05", "RECHAZADA POR EL BANCO EMISOR"),
    OPERACION_INVALIDA("12", "OPERACIÓN NO PERMITIDA"),
    MONTO_INVALIDO("13", "IMPORTE O MONEDA INVÁLIDOS"),
    TARJETA_INEXISTENTE("14", "TARJETA NO VÁLIDA"),
    ORIGINAL_NO_ENCONTRADA("25", "NO SE ENCONTRÓ LA OPERACIÓN ORIGINAL"),
    ERROR_FORMATO("30", "ERROR DE FORMATO EN EL MENSAJE"),
    FONDOS_INSUFICIENTES("51", "FONDOS INSUFICIENTES"),
    TARJETA_VENCIDA("54", "TARJETA VENCIDA"),
    PIN_INCORRECTO("55", "PIN INCORRECTO"),
    PIN_BLOQUEADO("75", "PIN BLOQUEADO POR INTENTOS FALLIDOS"),
    DUPLICADA("94", "OPERACIÓN DUPLICADA O YA REVERSADA"),
    DESCUADRE("95", "LOS TOTALES DEL LOTE NO COINCIDEN");

    private final String codigo;
    private final String descripcion;

    CodigoRespuesta(String codigo, String descripcion) {
        this.codigo = codigo;
        this.descripcion = descripcion;
    }

    public String codigo() { return codigo; }
    public String descripcion() { return descripcion; }

    public static CodigoRespuesta desdeCodigo(String codigo) {
        for (CodigoRespuesta respuesta : values()) {
            if (respuesta.codigo.equals(codigo)) {
                return respuesta;
            }
        }
        // Ante un código desconocido, lo prudente es no dar por aprobada la operación.
        return NO_HONRAR;
    }
}
