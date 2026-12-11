package py.payos.modelo;

/**
 * Tipo de tarjeta según de dónde sale el dinero.
 *
 * <p>DÉBITO: el dinero ya está en la cuenta del cliente (caja de ahorro o cuenta corriente).
 * CRÉDITO: el banco le presta al cliente hasta un límite, y por eso permite pagar en cuotas.</p>
 *
 * <p>El tipo influye en dos cosas del simulador: el "código de proceso" que viaja en el
 * campo 3 de la trama y la comisión que se le cobra al comercio.</p>
 */
public enum TipoTarjeta {
    /*
     * Código de proceso (campo 3 de ISO 8583), 6 dígitos que se leen de a pares:
     *   00 = compra | 30 = cuenta de crédito, 20 = cuenta corriente | 00 = sin cuenta destino
     *
     * Ojo: la versión anterior del proyecto usaba "200000" para débito. Eso es un error, porque
     * un código que EMPIEZA con 20 significa DEVOLUCIÓN, no compra con débito.
     */
    CREDITO("003000", "CRÉDITO"),
    DEBITO("002000", "DÉBITO");

    private final String codigoProceso;
    private final String descripcion;

    TipoTarjeta(String codigoProceso, String descripcion) {
        this.codigoProceso = codigoProceso;
        this.descripcion = descripcion;
    }

    public String codigoProceso() { return codigoProceso; }

    public String descripcion() { return descripcion; }
}
