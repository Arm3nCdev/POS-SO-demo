# Guía para exponer el proyecto

## La idea en una frase

> El POS no sabe si el cliente tiene dinero: solo pregunta. Quien decide es el banco, y todo el sistema está pensado para que nadie pierda dinero si la conversación se corta.

## Los cuatro momentos de un cobro

| Momento | Mensaje | Qué pasa con el dinero |
| :--- | :--- | :--- |
| 1. Autorización | 0200 / 0210 | El banco lo **retiene**. El comercio todavía no cobró. |
| 2. Anulación o reversa | 0400 / 0420 | Se libera y vuelve al cliente. |
| 3. Cierre de lote | 0500 / 0510 | Nada. El POS y la procesadora comparan sus totales. |
| 4. Liquidación | Proceso interno | Se debita al cliente y se paga al comercio, menos la comisión. |

La confusión más común es creer que el dinero pasa al comercio cuando el POS dice "APROBADA". En la pantalla se ve que no: sube el importe *Retenido*, que recién baja al liquidar.

## Demostración sugerida (unos 10 minutos)

Antes de empezar, presione **Reiniciar**.

1. **Venta normal.** Visa Crédito, 150.000, 3 cuotas, PIN 1234. Muestre el ticket y el importe retenido en el teléfono.
2. **El mensaje por dentro.** En *Mensajes ISO 8583*, abra el 0200. Señale la tarjeta enmascarada, el PIN cifrado (campo 52) y los datos del chip (campo 55).
3. **Rechazo.** Visa Débito (poco saldo), 20.000, PIN 1111. Responde código 51.
4. **Se pierde la respuesta.** Elija ese estado de red y cobre 300.000 con Mastercard Débito, PIN 4321. El banco aprobó, pero el POS no se enteró: envía solo una reversa (0420) y el saldo queda como estaba.
5. **Sin conexión.** Cobre otra vez: la reversa queda pendiente. Vuelva a *Red normal* y haga una venta; la reversa sale primero.
6. **Pago con QR.** Elija QR, 45.000, ENTRAR, y pague desde el teléfono.
7. **Anulación.** Anule la venta con QR desde *Operaciones*.
8. **Cierre y liquidación.** Cierre el lote, liquídelo y revise la comisión, el IVA y el neto.

## Preguntas probables

**¿Qué pasa si se corta la conexión justo después de aprobar?**
El POS no puede saber si se aprobó, así que siempre envía una reversa. Si tampoco puede enviarla, la guarda y no vende hasta entregarla. → `TerminalPos.resolverSinRespuesta`

**¿Cómo se evita cobrar dos veces?**
Cada compra se identifica por terminal, lote, STAN y RRN. Si llega repetida, la procesadora devuelve la respuesta que ya había dado. → `SwitchProcesador.autorizarCompra`

**¿Cómo sabe a qué banco preguntar?**
Por los 6 primeros dígitos de la tarjeta, llamados BIN. → `SwitchProcesador.evaluar`

**¿El POS ve el PIN?**
En un equipo real, el teclado blindado lo cifra apenas se escribe, con una clave distinta para cada operación. → `BloquePin`

**¿Por qué el chip es más seguro que la banda?**
La banda siempre entrega los mismos datos. El chip calcula un código nuevo en cada compra, que depende del importe y que solo el banco puede verificar. → `CriptogramaEmv`

**¿Cuál es la diferencia entre anulación y reversa?**
La anulación la pide el cajero, sobre una venta que sabe aprobada. La reversa la envía sola la terminal, cuando no sabe qué pasó.

**¿Qué es el bitmap?**
El índice del mensaje: indica qué campos vienen, porque viajan pegados y sin nombre. → `MensajeIso`

**¿Se podría usar en un comercio?**
No. Faltan el equipo certificado, las claves reales y el contrato con una procesadora. El recorrido de los mensajes, en cambio, es el mismo.

## Vocabulario

| Término | Significado |
| :--- | :--- |
| Emisor | Banco que le dio la tarjeta al cliente |
| Procesadora o switch | Empresa que conecta a los comercios con los bancos |
| PAN / BIN | Número de la tarjeta / sus primeros 6 dígitos |
| STAN | Número que el POS asigna a cada mensaje |
| RRN | Referencia única de la venta, para reclamos |
| ARQC / ARPC | Código que genera el chip / respuesta del banco a ese código |
| HSM | Equipo blindado donde el banco guarda sus claves |
| Lote | Conjunto de operaciones entre un cierre y el siguiente |
| SAF | Cola de mensajes guardados para reenviar |
