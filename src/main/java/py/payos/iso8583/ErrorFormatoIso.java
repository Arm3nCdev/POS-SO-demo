package py.payos.iso8583;

/** Se lanza cuando una trama no respeta el formato: está cortada, tiene letras donde van números, etc. */
public class ErrorFormatoIso extends IllegalArgumentException {
    private static final long serialVersionUID = 1L;

    public ErrorFormatoIso(String mensaje) {
        super(mensaje);
    }
}
