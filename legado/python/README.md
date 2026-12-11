# PayOS v5.0 — Simulador Didáctico de Pagos Electrónicos e ISO-8583

Simulador didáctico de terminal de cobro (POS) y switch transaccional desarrollado en **Python** (Backend) y **HTML5 / CSS3 / Vanilla JS** (Frontend), con soporte para tramas financieras **ISO-8583**, manejo de contingencias (timeouts con reversa automática y deduplicación), cierre operativo de terminal y compensación interbancaria.

---

## 🎯 Alcance del Simulador (Scope)

### ✅ Qué SÍ modela este simulador:
1. **Máquina de Estados Transaccional:** Modela formalmente los estados `INICIADA`, `ENVIADA`, `AUTORIZADA`, `RECHAZADA`, `TIMEOUT_REVERSADA`, `ANULADA_MANUAL`, `LOTE_CERRADO` y `CONCILIADA`.
2. **Estándar de Mensajería ISO-8583:**
   * `MTI 0200`: Solicitud de autorización financiera.
   * `MTI 0210`: Respuesta de autorización del banco emisor.
   * `MTI 0420`: Reversa técnica automática por timeout de comunicación.
   * `MTI 0400`: Anulación voluntaria por el cajero dentro del lote activo.
   * `MTI 0500`: Cierre operativo de lote de la terminal POS.
   * `MTI 0510`: Confirmación de recepción de lote por el procesador.
3. **Manejo de Fallas y Resiliencia:** Timeouts con reversa automática (Reversal Advice), deduplicación por clave de idempotencia (`TerminalID + STAN + RRN`) y respuestas tardías.
4. **Separación de Procesos:** Diferenciación neta entre el cierre de turno del comercio (POS) y la compensación/liquidación interbancaria (Clearing & Settlement).
5. **Circuito de Pagos QR:** Emulación de cobro QR dinámico tipo SIPAP / SPI con aplicación bancaria móvil del cliente.

### ⚠️ Qué NO hace el simulador (Límites didácticos):
* **No reemplaza una terminal física certificada PCI-PTS:** No interactúa con microcontroladores embebidos ni inyección de claves en silicio físico.
* **No es un switch bancario de producción masiva:** No ejecuta compensación multilateral con el Banco Central en tiempo real; simula la lógica contable y el archivo de liquidación con descuento MDR (Merchant Discount Rate).

---

## 💡 Conceptos Clave de la Industria de Pagos

Para explicar con rigor técnico el proyecto ante una mesa evaluadora o académica:

| Concepto | Definición en la Industria | Cómo lo implementa PayOS |
| :--- | :--- | :--- |
| **Autorización (0200 / 0210)** | Consulta en tiempo real que **retiene/bloquea** el cupo o saldo. **No transfiere dinero real en ese momento.** | El switch valida fondos/PIN y genera código de aprobación (MTI 0210 / 00), congelando el importe. |
| **Reversa Técnica (0420)** | Mensaje que **deshace la retención** si el POS no recibió respuesta a tiempo (timeout) o se atascó el papel. | Si el temporizador expira sin recibir 0210, la terminal emite automáticamente MTI 0420 para liberar la reserva del emisor. |
| **Anulación Manual (0400)** | Reversa solicitada por el cajero dentro del mismo día/lote antes del cierre de caja. | El botón "Anular" emite MTI 0400 y restituye el saldo en el emisor. |
| **Cierre Operativo POS (0500)** | Arqueo local del comercio al finalizar el turno. Corta el lote en la terminal y envía totales de control. | El botón "Cerrar Lote POS" emite MTI 0500, totaliza ventas/anulaciones y abre un nuevo número de lote. |
| **Compensación y Liquidación** | Proceso centralizado donde se calculan comisiones (MDR) y se transfieren fondos interbancarios reales (T+1/T+2). | El botón "Liquidar con Procesador" cruza las ventas, resta la tasa MDR (ej. 2.5% crédito, 1.2% débito) y genera el neto a abonar al comercio. |
| **Criptograma EMV (ARQC Tag 9F26)** | Criptograma generado por el chip de la tarjeta que **solo puede validar el Banco Emisor** con su HSM. | **El POS no valida el Tag 9F26 por sí solo.** Simplemente lo lee y lo envía en el **Campo 55** para que el Emisor lo verifique. |

---

## 📁 Estructura del Proyecto

```
pos OS/
├── app.py                     # Punto de entrada del servidor Flask
├── run.bat                    # Script para ejecutar con un solo clic en Windows
├── test_flows.py              # Suite de pruebas automatizadas de flujos FinTech
├── backend/
│   ├── models.py              # Estados (Enum), base de datos simulada y tarjetas
│   ├── iso8583.py             # Generador y parser de tramas ISO-8583 (0200, 0420, 0500)
│   ├── pos_terminal.py        # Lógica de la terminal POS (cobros, timeouts, corte de lote)
│   └── processor_switch.py    # Lógica del switch (enrutamiento, validación emisor, liquidación)
├── templates/
│   └── index.html             # Interfaz web en HTML5 (POS + Smartphone + Auditoría)
└── static/
    ├── css/
    │   └── style.css          # Estilos CSS limpios y modernos
    └── js/
        └── app.js             # Lógica cliente (fetch API, interactividad y visor ISO)
```

---

## 🚀 Cómo Ejecutar el Proyecto

### Opción 1: Con el lanzador rápido (Recomendada en Windows)
Haz doble clic sobre el archivo:
```bat
run.bat
```
El script iniciará el servidor Python y abrirá automáticamente tu navegador en `http://127.0.0.1:5000`.

### Opción 2: Desde la terminal
```bash
python app.py
```
Abre en tu navegador: **http://127.0.0.1:5000**

### Ejecutar pruebas de validación automatizadas
```bash
python test_flows.py
```

---

## 🧪 Pruebas de Contingencia en la Interfaz

1. **Prueba de Venta Estándar:**
   * Selecciona medio (Chip, Contactless o Banda), ingresa el importe y presiona **"PROCESAR PAGO"**.
   * Observa la emisión de la trama MTI 0200, la aprobación MTI 0210 y el voucher térmico impreso.
2. **Prueba de Timeout y Reversa Automática:**
   * En el panel de QA selecciona **"Forzar Timeout"**.
   * Presiona **"PROCESAR PAGO"**.
   * La terminal detectará la falta de respuesta y emitirá automáticamente la trama **ISO-8583 MTI 0420 (Reversal Advice)**, liberando cualquier retención indebida en el emisor.
3. **Prueba de Pago con QR Dinámico:**
   * Selecciona **"QR Dinámico"** en el POS.
   * Proyecta el código en pantalla y presiona **"PAGAR DESDE APP BANCARIA"** en el marco del smartphone.
   * La app debitará directamente de la cuenta y enviará confirmación en tiempo real al terminal.
4. **Prueba de Cierre Operativo vs Liquidación:**
   * Presiona **"CERRAR LOTE POS (MTI 0500)"** para ejecutar el arqueo local de la terminal.
   * Luego presiona **"LIQUIDAR LOTE CON PROCESADOR"** para ver cómo el switch aplica las comisiones MDR y calcula el importe neto a liquidar con fecha valor T+1.
