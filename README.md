# PayOS 6.0 – Simulador de un POS de cobranza en Paraguay

Programa didáctico en **Java 17** que muestra qué ocurre desde que el cajero carga un importe hasta que el comercio cobra: el POS, la red, la procesadora, los bancos y la liquidación.

Es una simulación. No mueve dinero, no se conecta con ninguna procesadora y todos los clientes, tarjetas y claves son inventados.

## Cómo usarlo

Hace falta un JDK 17 o superior. No hay que instalar nada más.

| Archivo | Qué hace |
| :--- | :--- |
| `ejecutar.bat` | Compila, inicia el programa y abre `http://127.0.0.1:8080` |
| `ejecutar.bat 9090` | Lo mismo, en otro puerto |
| `probar.bat` | Ejecuta las 24 pruebas automáticas |

Para cobrar: escriba el importe, presione **ENTRAR**, escriba el PIN y presione **ENTRAR** otra vez.

| Tarjeta de prueba | PIN | Para mostrar |
| :--- | :--- | :--- |
| Visa Crédito | 1234 | Venta normal y cuotas |
| Mastercard Débito | 4321 | Venta con débito y QR |
| Visa Débito (poco saldo) | 1111 | Fondos insuficientes (código 51) |
| Mastercard Crédito (vencida) | 2222 | Tarjeta vencida (código 54) |

## Cómo está organizado

```
TerminalPos ──► CanalSimulado ──► SwitchProcesador ──► BancoEmisor ──► CuentaCliente
 (comercio)        (red)            (procesadora)        (banco)         (saldo)
```

```
src/main/java/py/payos/
├── Aplicacion.java              Inicio del programa
├── Simulador.java               Crea las piezas y las conecta
├── ConfiguracionComercio.java   Comercio, moneda, límites y comisiones
├── modelo/                      Tarjeta, cuenta, transacción y sus estados
├── iso8583/                     Mensajes entre el POS y los bancos
├── seguridad/                   PIN cifrado y criptograma del chip
├── red/                         Conexión simulada y sus fallas
├── terminal/                    El POS: ventas, reversas, anulación, cierre, QR y tickets
├── procesador/                  Enrutamiento, autorización y liquidación
├── datos/                       Base de datos en disco: historial de todo lo ocurrido
└── web/                         Servidor que alimenta la página
src/main/resources/web/          Página: estructura, apariencia y comportamiento
src/test/java/py/payos/          Pruebas automáticas
legado/python/                   Versión anterior, solo como referencia
```

Cada archivo tiene su explicación adentro, en castellano. Orden sugerido de lectura: `Simulador`, `TerminalPos`, `MensajeIso`, `SwitchProcesador` y `BancoEmisor`.

Para preparar la exposición, vea la [guía de exposición](docs/guia-exposicion.md).

## ¿Por qué Java?

Es viable y conviene para este proyecto:

- **Se parece a la realidad.** Muchos POS modernos usan Android, que se programa en Java o Kotlin, y Java es habitual en los sistemas bancarios.
- **Detecta errores antes de ejecutar.** Los estados y los tipos de mensaje son listas cerradas (`enum`) que controla el compilador.
- **No necesita dependencias.** El JDK ya incluye servidor web y criptografía.

El costo es que el código es más extenso que en Python. Tampoco sirve para instalarlo en un POS real: para eso harían falta el kit del fabricante, certificaciones (EMV, PCI) y un contrato con una procesadora.

## Qué está simplificado

- El estado (saldos, lote abierto, reversas pendientes) vive en memoria: al cerrar el programa vuelve al inicio. Un POS real guarda las reversas pendientes en disco.
- El historial sí se guarda: cada acción, transacción, mensaje ISO 8583, movimiento de saldo y liquidación queda en la carpeta `datos/` (un archivo de texto por tabla, un registro JSON por línea) y se consulta en la pestaña **Base de datos**. El PIN y el número completo de la tarjeta nunca se guardan. Para empezar de cero, borre la carpeta `datos/`.
- Las claves están en el código y los algoritmos son versiones reducidas de EMV y DUKPT.
- Todas las tarjetas se validan con PIN. No hay firma ni devoluciones posteriores al cierre.
- El QR sigue la estructura EMVCo, pero no es pagable ni implementa el estándar local PY-QR.
- El plazo de acreditación (un día hábil, sin feriados) y el IVA sumado a la comisión son supuestos.
- No se modelan las retenciones de impuestos al comercio.

## Datos de Paraguay utilizados

- **Comisiones: 3 % crédito y 2 % débito.** Son los topes del Banco Central del Paraguay vigentes desde el 1 de julio de 2026 ([Hoy](https://www.hoy.com.py/negocios/2026/06/29/pagos-con-tarjetas-entra-en-vigor-nueva-reduccion-de-comisiones), [La Nación](https://www.lanacion.com.py/negocios_edicion_impresa/2025/03/15/bcp-reduce-porcentaje-maximo-de-comisiones/)).
- **Pago sin contacto sin PIN hasta Gs. 100.000.** Surge de una [nota de InfoNegocios](https://infonegocios.com.py/y-ademas/paraguay-emitio-mas-de-750-000-tarjetas-contactless-este-ano-pionero-entre-los-vecinos) de hace unos años; el límite actual puede ser otro.
- **Moneda 600.** Código ISO 4217 del guaraní, que no usa centavos.

Todos estos valores se cambian en `ConfiguracionComercio.java`.
