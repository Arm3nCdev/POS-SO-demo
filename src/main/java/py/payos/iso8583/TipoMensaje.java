package py.payos.iso8583;

/**
 * MTI (Message Type Identifier): los 4 dígitos con que empieza toda trama y dicen qué es.
 *
 * <pre>
 *   0 2 0 0
 *   origen:   0 = lo inicia el comercio
 *   función:  0 = solicitud, 1 = respuesta, 2 = aviso, 3 = respuesta a un aviso
 *   clase:    2 = financiero, 4 = reversa, 5 = conciliación
 *   versión:  0 = ISO 8583 de 1987
 * </pre>
 *
 * <p>Diferencia importante: una "solicitud" pide permiso y puede ser rechazada; un "aviso"
 * informa un hecho consumado y el receptor debe aceptarlo.</p>
 */
public enum TipoMensaje {
    COMPRA("0200", "Solicitud de compra"),
    RESPUESTA_COMPRA("0210", "Respuesta a la compra"),
    ANULACION("0400", "Solicitud de anulación"),
    RESPUESTA_ANULACION("0410", "Respuesta a la anulación"),
    REVERSA("0420", "Aviso de reversa automática"),
    RESPUESTA_REVERSA("0430", "Confirmación de la reversa"),
    CIERRE_LOTE("0500", "Solicitud de cierre de lote"),
    RESPUESTA_CIERRE("0510", "Respuesta al cierre de lote");

    private final String codigo;
    private final String descripcion;

    TipoMensaje(String codigo, String descripcion) {
        this.codigo = codigo;
        this.descripcion = descripcion;
    }

    public String codigo() { return codigo; }
    public String descripcion() { return descripcion; }

    /** Devuelve el tipo con que se contesta este mensaje. */
    public TipoMensaje respuesta() {
        return switch (this) {
            case COMPRA -> RESPUESTA_COMPRA;
            case ANULACION -> RESPUESTA_ANULACION;
            case REVERSA -> RESPUESTA_REVERSA;
            case CIERRE_LOTE -> RESPUESTA_CIERRE;
            default -> throw new ErrorFormatoIso("Una respuesta no se contesta: " + codigo);
        };
    }

    public static TipoMensaje desdeCodigo(String codigo) {
        for (TipoMensaje tipo : values()) {
            if (tipo.codigo.equals(codigo)) {
                return tipo;
            }
        }
        throw new ErrorFormatoIso("Tipo de mensaje desconocido: " + codigo);
    }
}
