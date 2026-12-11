package py.payos.modelo;

import java.util.Set;

/**
 * Máquina de estados de una transacción: en qué punto de su vida está y a cuál puede pasar.
 *
 * <pre>
 *   ENVIADA ──► AUTORIZADA ──► LOTE_CERRADO ──► LIQUIDADA   (camino normal)
 *      │             ├──► ANULADA     (el cajero la anuló antes del cierre)
 *      │             └──► REVERSADA   (solo en el procesador: llegó un aviso de reversa)
 *      ├──► RECHAZADA                 (el banco dijo que no)
 *      └──► REVERSA_PENDIENTE ──► REVERSADA   (no llegó respuesta)
 * </pre>
 *
 * <p>Definir las transiciones en un solo lugar evita errores graves, como anular una venta
 * cuyo dinero ya se le pagó al comercio.</p>
 */
public enum EstadoTransaccion {
    /** El POS mandó la solicitud y espera la respuesta. */
    ENVIADA,
    /** El banco aprobó y RETUVO el dinero. Todavía no se transfirió nada. */
    AUTORIZADA,
    /** El banco no aprobó: PIN incorrecto, fondos insuficientes, tarjeta vencida, etc. */
    RECHAZADA,
    /** No hubo respuesta y tampoco se pudo entregar la reversa: queda guardada para reintentar. */
    REVERSA_PENDIENTE,
    /** La reversa fue confirmada: el cliente recuperó el dinero retenido. */
    REVERSADA,
    /** El cajero la canceló dentro del mismo lote. */
    ANULADA,
    /** Entró en un cierre de lote: ya no se puede anular desde el POS. */
    LOTE_CERRADO,
    /** El procesador calculó la comisión y ordenó pagar al comercio. */
    LIQUIDADA;

    /** Devuelve a qué estados se puede pasar desde el actual. Vacío significa estado final. */
    private Set<EstadoTransaccion> siguientes() {
        return switch (this) {
            case ENVIADA -> Set.of(AUTORIZADA, RECHAZADA, REVERSA_PENDIENTE);
            case REVERSA_PENDIENTE -> Set.of(REVERSADA);
            case AUTORIZADA -> Set.of(ANULADA, REVERSADA, LOTE_CERRADO);
            case LOTE_CERRADO -> Set.of(LIQUIDADA);
            case RECHAZADA, REVERSADA, ANULADA, LIQUIDADA -> Set.of();
        };
    }

    public boolean puedePasarA(EstadoTransaccion nuevo) {
        return siguientes().contains(nuevo);
    }
}
