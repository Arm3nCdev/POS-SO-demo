package py.payos.modelo;

/**
 * La cuenta del cliente tal como la ve SU BANCO. El POS nunca accede a esta clase.
 *
 * <p>Maneja dos importes para mostrar que autorizar no es lo mismo que cobrar:</p>
 * <ul>
 *   <li><b>disponible</b>: lo que el cliente todavía puede gastar.</li>
 *   <li><b>retenido</b>: lo ya autorizado que aún no se pagó al comercio.</li>
 * </ul>
 *
 * <pre>
 *   Autorizar:  disponible baja,   retenido sube   (el dinero queda "congelado")
 *   Reversar:   disponible sube,   retenido baja   (se deshace la retención)
 *   Liquidar:   disponible igual,  retenido baja   (el dinero sale de verdad)
 * </pre>
 */
public final class CuentaCliente {
    /** Al tercer PIN equivocado se bloquea el uso con PIN, igual que en un cajero automático. */
    private static final int MAXIMO_INTENTOS_PIN = 3;

    private final Tarjeta tarjeta;

    /** Simplificación: un banco real no guarda el PIN legible, sino un valor de control en su HSM. */
    private final String pin;

    private long disponible;
    private long retenido;
    private int intentosFallidos;
    private int ultimoContadorChip;

    public CuentaCliente(Tarjeta tarjeta, String pin, long disponible) {
        this.tarjeta = tarjeta;
        this.pin = pin;
        this.disponible = disponible;
    }

    /** Compara el PIN y lleva la cuenta de intentos. Un acierto pone el contador en cero. */
    public boolean verificarPin(String pinIngresado) {
        if (pin.equals(pinIngresado)) {
            intentosFallidos = 0;
            return true;
        }
        intentosFallidos++;
        return false;
    }

    public boolean pinBloqueado() {
        return intentosFallidos >= MAXIMO_INTENTOS_PIN;
    }

    /**
     * Controla que el contador del chip (ATC) siempre avance. Si se repite, alguien está usando un
     * criptograma copiado de una compra anterior.
     */
    public boolean avanzarContadorChip(int contador) {
        if (contador <= ultimoContadorChip) {
            return false;
        }
        ultimoContadorChip = contador;
        return true;
    }

    /** Congela el importe. Devuelve {@code false}, sin cambiar nada, si no alcanza. */
    public boolean retener(long monto) {
        if (monto > disponible) {
            return false;
        }
        disponible -= monto;
        retenido += monto;
        return true;
    }

    /** Devuelve al cliente un importe retenido (por reversa o anulación). */
    public void liberar(long monto) {
        descontarRetencion(monto);
        disponible += monto;
    }

    /** Convierte la retención en un débito definitivo, al liquidar. */
    public void confirmarDebito(long monto) {
        descontarRetencion(monto);
    }

    private void descontarRetencion(long monto) {
        if (monto > retenido) {
            throw new IllegalStateException("Se intenta liberar más de lo retenido");
        }
        retenido -= monto;
    }

    public Tarjeta tarjeta() { return tarjeta; }
    public long disponible() { return disponible; }
    public long retenido() { return retenido; }
}
