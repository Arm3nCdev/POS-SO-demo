# PayOS Embedded Kernel (v4.2) — Simulador de Terminal POS FinTech

Sistema Operativo Empotrado de Cobranza FinTech y Emulación de Hardware Terminal POS con arquitectura de enrutamiento dual, criptografía DUKPT, tramas ISO-8583, pagos con código QR directo y conciliación de lotes.

---

## 🚀 Descripción del Proyecto

**PayOS** es una plataforma de simulación interactiva de alta fidelidad que emula el funcionamiento interno de un sistema operativo empotrado para terminales de pago (POS / *Point of Sale*). 

El proyecto demuestra de forma práctica y visual cómo fluyen las transacciones monetarias a través del ecosistema bancario, distinguiendo claramente los canales de autorización entre instrumentos de **Crédito**, **Débito** y **Pagos QR**.

---

## 📌 Reglas de Enrutamiento y Lógica FinTech Implementada

El núcleo del sistema implementa tres flujos financieros fundamentales:

### 1. 💳 Tarjeta de Crédito (Flujo con Procesadora Adquirente)
* **Ruta:** `POS ➔ Módulo HSM DUKPT ➔ Procesadora (Fiserv / Transbank) ➔ Banco Emisor`
* **Lógica:**
  * El POS captura el PAN y fecha de expiración. El módulo de seguridad criptográfico HSM genera un **PIN Block** cifrado mediante el algoritmo **DUKPT con AES-128**.
  * El Kernel genera la trama **ISO-8583 (MTI 0200)** de solicitud de autorización financiera.
  * La transacción viaja a la **Procesadora Adquirente** seleccionada (Fiserv, Transbank, VisaNet o Redecard).
  * **La Procesadora consulta al Banco Emisor si la tarjeta cuenta con cupo / línea de crédito disponible.**
  * Si el cupo es suficiente, el Banco y la Procesadora descuentan el crédito utilizado y retornan la trama de aprobación **ISO-8583 (MTI 0210)** con código de respuesta `00` y código de autorización de 6 dígitos.
  * **Conmutación por Fallo (*Failover*):** Si la procesadora primaria es dada de baja, el Kernel conmuta automáticamente a una red de contingencia para garantizar alta disponibilidad.

### 2. 🏧 Tarjeta de Débito (Flujo Directo a Red Bancaria)
* **Ruta:** `POS ➔ Módulo HSM DUKPT ➔ Switch Interbancario ➔ Banco Emisor Directo`
* **Lógica:**
  * El POS transmite la solicitud directamente al switch del **Banco Emisor** (omitiendo la red adquirente de crédito).
  * **El Banco Emisor valida directamente en tiempo real si el cliente tiene saldo suficiente en su cuenta corriente o de ahorros.**
  * Si el saldo es suficiente, se debita el monto inmediatamente de la cuenta del cuentahabiente y se emite la autorización.

### 3. 📱 Pago con Código QR EMVCo (Directo al Banco — Sin Procesadora)
* **Ruta:** `POS (Display QR) ➔ App Móvil Bancaria ➔ Servidor Central del Banco Emisor`
* **Lógica:**
  * El terminal POS proyecta en su pantalla un código QR dinámico estándar **EMVCo** con el monto exacto, identificador de comercio y terminal.
  * El cliente escanea el código QR desde la **App de su Banco** (simulada en la pestaña interactiva del smartphone).
  * **La App del Banco consulta y debita directamente el saldo en los servidores del banco emisor, sin pasar por la red de la procesadora de tarjetas.**
  * El banco emisor confirma la transferencia al POS en tiempo real mediante un Webhook/Push Callback, completando la venta e imprimiendo los recibos al instante.

---

## 🛠️ Arquitectura del Sistema

El proyecto está diseñado bajo un modelo desacoplado:

```
┌─────────────────────────────────────────────────────────────┐
│                       PAYOS SYSTEM                          │
├──────────────────────────────┬──────────────────────────────┤
│     FRONTEND (React 19)      │      BACKEND / KERNEL        │
├──────────────────────────────┼──────────────────────────────┤
│ • Terminal POS Físico        │ • HAL Drivers (ISO-7816, NFC)│
│ • Impresora Térmica Dual     │ • Motor Criptográfico DUKPT  │
│ • GUI Pantalla Táctil        │ • Tramas ISO-8583 (0200/0210)│
│ • Topología de Red en Vivo   │ • Enrutador Dual + Failover  │
│ • Inspector ISO-8583         │ • Cola Offline Store&Forward │
│ • App Smartphone Simulador   │ • Reversas de Anulación 0400 │
│ • Panel de Banco y Tarjetas  │ • Cierre de Lote (0500)      │
│ • Web Audio Synthesizer      │ • Generador Recibos Térmicos │
└──────────────────────────────┴──────────────────────────────┘
```

### 1. El Backend (Embedded Kernel Engine)
Ubicado en [`src/services/`](file:///src/services/):
* **[`posKernel.js`](file:///src/services/posKernel.js):** 
  * Clase singleton `POSKernelEngine` que gestiona el ciclo transaccional completo.
  * Manejo de drivers HAL para Chip EMV (`ISO-7816`), Banda Magnética (`MSR Track 2`), Contactless (`NFC 13.56 MHz`), Pantalla y Teclado.
  * Módulo criptográfico HSM con derivación de claves DUKPT incremental (KSN).
  * Construcción de tramas ISO-8583: `MTI 0200` (Solicitud), `MTI 0210` (Aprobación), `MTI 0400` (Reversa por anulación) y `MTI 0500` (Liquidación de lote).
  * Almacenamiento seguro en cola **Offline (Store & Forward)** ante caídas de internet.
  * Proceso de **Anulación (Void)** con reintegro automático de fondos/cupo.
  * Proceso de **Cierre de Lote (Batch Settlement)** con balance contable.
* **[`audioService.js`](file:///src/services/audioService.js):**
  * Sintetizador de audio por Web Audio API para reproducir los sonidos mecánicos de teclado, inserción de chip, sonido de tap contactless, campanilla de aprobación y alarma de error.
* **[`posData.js`](file:///src/constants/posData.js):**
  * Base de datos de tarjetas de crédito/débito, procesadoras adquirentes y redes bancarias.

### 2. El Frontend (Terminal POS & Dashboard de Telemetría)
Ubicado en [`src/components/`](file:///src/components/):
* **[`POSTerminal.jsx`](file:///src/components/POSTerminal.jsx):** Chasis físico del hardware POS con ranura de salida de papel térmico, pestaña para alternar entre *Copia Comercio* y *Copia Cliente*, botón para arrancar el comprobante, lector NFC superior, ranura MSR lateral, teclado táctil y ranura inferior de chip.
* **[`POSScreenGUI.jsx`](file:///src/components/POSScreenGUI.jsx):** Pantalla LCD del POS con estados reactivos (*Ingreso de Monto, Selección de Medio, Entrada de PIN, Pantalla QR, Procesando y Resultados*).
* **[`ArchitectureFlow.jsx`](file:///src/components/ArchitectureFlow.jsx):** Diagrama interactivo de los 4 nodos de red (POS, HSM, Procesadora y Banco) con desglose técnico de protocolos y estándares de seguridad.
* **[`TransactionAuditHistory.jsx`](file:///src/components/TransactionAuditHistory.jsx):** Libro de auditoría transaccional, reversa de ventas, sincronización de cola offline, liquidación de lote e **Inspector de tramas ISO-8583 campo por campo**.
* **[`BankProcessorConfig.jsx`](file:///src/components/BankProcessorConfig.jsx):** Tablero para editar saldos, cupos de crédito, PINs, ajustar la latencia de red (80ms, 300ms, 1500ms) y simular caídas de procesadoras.
* **[`BankAppSimulator.jsx`](file:///src/components/BankAppSimulator.jsx):** Emulador interactivo de smartphone para escanear el QR proyectado en el POS y confirmar el débito directo con notificaciones push.

---

## ⌨️ Control por Teclado Físico del Ordenador

Puedes operar la terminal directamente usando las teclas de tu computador:
* **`0` al `9`:** Ingreso de monto y clave PIN.
* **`Enter`:** Aceptar / Confirmar operación (Botón Verde).
* **`Backspace` / `Delete`:** Corregir dígito (Botón Amarillo).
* **`Escape`:** Cancelar / Anular operación (Botón Rojo).

---

## 💻 Pila Tecnológica

* **Núcleo:** React 19, JavaScript ES2022+
* **Empaquetador y Dev Server:** Vite 8
* **Estilos:** Tailwind CSS v4 (`@tailwindcss/vite`) + CSS personalizado
* **Iconografía:** Lucide React
* **Generador QR:** QRCode
* **Efectos:** Canvas Confetti
* **Audio:** Web Audio API (Sintetizador de frecuencias integrado sin librerías pesadas)
* **Linter:** Oxlint

---

## 📦 Instalación y Puesta en Marcha

### Prerrequisitos
* Node.js 18 o superior.
* npm o pnpm.

### 1. Clonar el repositorio
```bash
git clone https://github.com/Arm3nCdev/POS-SO-demo.git
cd POS-SO-demo
```

### 2. Instalar dependencias
```bash
npm install
```

### 3. Iniciar el servidor local
```bash
npm run dev
```
Abre tu navegador en: `http://localhost:5173/`

### 4. Compilar para producción
```bash
npm run build
```

---

## 📄 Licencia

Este proyecto fue desarrollado con fines educativos y de simulación de arquitectura de sistemas embebidos de pago. Licencia MIT.
