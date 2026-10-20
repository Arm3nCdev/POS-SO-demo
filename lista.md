# 📋 Guía Técnica y Funcionalidades del Sistema PayOS (POS v4.2)
### *Documento Didáctico de Arquitectura FinTech para Presentación Académica*
*Contextualizado para el ecosistema de pagos electrónicos de Paraguay (Bancard Infonet, BEPSA Dinelco, SIPAP / SPI y Apps Bancarias)*

---

## 🎯 Resumen Ejecutivo para el Profesor
> *"Profe, este proyecto no es una tienda web convencional ni una pasarela genérica con Stripe. Es un **simulador integral de sistema operativo empotrado para terminales de cobro (POS)** que replica la capa física del hardware, la criptografía financiera (DUKPT), las tramas bancarias internacionales (**ISO-8583**) y el enrutamiento inteligente según el medio de pago: las tarjetas de crédito consultan a la procesadora adquirente, las de débito van directo al switch bancario para consultar saldo de cuenta, y los pagos QR viajan directo a la app móvil bancaria (estilo SIPAP/SPI), evitando intermediarios innecesarios."*

---

## 📑 Índice de Funcionalidades Implementadas

1. [Emulación Física del Hardware POS (Multi-Interfaz)](#1-emulación-física-del-hardware-pos-multi-interfaz)
2. [Motor de Enrutamiento Dual FinTech (El "Cerebro" del Sistema)](#2-motor-de-enrutamiento-dual-fintech-el-cerebro-del-sistema)
3. [Módulo de Seguridad Criptográfica Hardware (HSM & DUKPT)](#3-módulo-de-seguridad-criptográfica-hardware-hsm--dukpt)
4. [Impresora Térmica Integrada con Doble Copia y Expulsión Mecánica](#4-impresora-térmica-integrada-con-doble-copia-y-expulsión-mecánica)
5. [Modo Offline y Cola de Almacenamiento Seguro (Store & Forward)](#5-modo-offline-y-cola-de-almacenamiento-seguro-store--forward)
6. [Módulo de Anulaciones y Reversas Financieras (MTI 0400)](#6-módulo-de-anulaciones-y-reversas-financieras-mti-0400)
7. [Cierre de Lote / Arqueo Diario de Caja (MTI 0500)](#7-cierre-de-lote--arqueo-diario-de-caja-mti-0500)
8. [Inspector Profundo de Tramas ISO-8583 y Auditoría Inmutable](#8-inspector-profundo-de-tramas-iso-8583-y-auditoría-inmutable)
9. [Simulador de Smartphone y App Bancaria Móvil (Flujo QR)](#9-simulador-de-smartphone-y-app-bancaria-móvil-flujo-qr)
10. [Laboratorio de Pruebas y Simulación de Fallas (QA Sandbox)](#10-laboratorio-de-pruebas-y-simulación-de-fallas-qa-sandbox)
11. [Sintetizador Acústico de Hardware (Web Audio API)](#11-sintetizador-acústico-de-hardware-web-audio-api)

---

### 1. Emulación Física del Hardware POS (Multi-Interfaz)
En Paraguay, ningún negocio subsiste con una sola modalidad de lectura; conviven plásticos antiguos, tarjetas con chip, pagos sin contacto y teléfonos inteligentes. El sistema emula a nivel de drivers de capa de abstracción (**HAL**):

* **Ranura Inferior para Tarjetas con Chip (ISO-7816):** Emula la inserción física del plástico en el lector de chip. Se comunica mediante comandos APDU y valida el criptograma dinámico (`Tag 9F26`).
* **Zona Superior Contactless / NFC (13.56 MHz):** Permite el pago por aproximación (*Tap to Pay*), leyendo tanto tarjetas con antena integrada como billeteras móviles en relojes inteligentes (*Apple Watch / WearOS*) o celulares.
* **Ranura Lateral de Banda Magnética (MSR Track 2):** Lee la banda magnética lateral como mecanismo de contingencia para plásticos tradicionales o chips desgastados. Para compras a crédito por banda, el sistema exige firma manual obligatoria en el voucher.
* **Teclado Matricial Físico e Interactivo:** Emula el teclado de goma sellado del POS (dígitos `0-9`, tecla amarilla de *Corregir*, roja de *Anular* y verde de *Aceptar*). Además, **está sincronizado con el teclado físico de la computadora** (`0-9`, `Enter`, `Escape`, `Backspace`).
* **Selector Rápido de Tarjetas:** Permite al operador cambiar en un clic la tarjeta que tiene "en la mano" (Visa Crédito, Mastercard Crédito, Visa Débito, Token Digital Apple Pay) para ejecutar pruebas rápidas sin salir de la vista principal.

---

### 2. Motor de Enrutamiento Dual FinTech (El "Cerebro" del Sistema)
Es el núcleo del proyecto, modelando el comportamiento exacto de los canales de pago del sistema financiero:

* **💳 Tarjeta de Crédito (Flujo con Procesadora Adquirente):**
  * *Ruta:* `Terminal POS ➔ Cifrado HSM DUKPT ➔ Red Procesadora (Bancard / Dinelco) ➔ Banco Emisor`
  * *Lógica:* Genera una trama **ISO-8583 (MTI 0200)**. La procesadora adquirente recibe la solicitud y consulta al banco emisor si la tarjeta tiene **línea de crédito / cupo disponible**. Si es suficiente, el banco y la procesadora descuentan el crédito utilizado y retornan la respuesta autorizada (**MTI 0210 / Código 00**) junto al código de autorización de 6 dígitos.
  * **Conmutación por Fallo (*Failover* Automático):** Si la procesadora primaria se desconecta o sufre una caída de red, el Kernel conmuta automáticamente a una procesadora de contingencia sin cancelar la operación.
* **🏧 Tarjeta de Débito (Flujo Directo a Red Bancaria):**
  * *Ruta:* `Terminal POS ➔ Cifrado HSM DUKPT ➔ Switch Interbancario ➔ Banco Emisor Directo`
  * *Lógica:* No pasa por la red adquirente de crédito; viaja directo al switch interbancario hacia el banco de la cuenta (Caja de Ahorro o Cuenta Corriente). El banco valida el PIN y si hay fondos disponibles, **debita la plata inmediatamente de la cuenta del cuentahabiente**.
* **📱 Pago con Código QR Dinámico (Directo al Banco — Sin Procesadora):**
  * *Ruta:* `Terminal POS (Pantalla LCD) ➔ App Móvil Bancaria ➔ Servidor del Banco Emisor`
  * *Lógica:* Réplica de los pagos inmediatos estilo **SIPAP / SPI del Banco Central del Paraguay (BCP)**. El POS proyecta en pantalla un código QR dinámico bajo el estándar internacional **EMVCo** con el monto exacto, comercio y terminal. El cliente lo escanea con la app móvil de su banco (emulada en la pestaña móvil). **La app del banco valida y debita directamente los fondos de la cuenta bancaria sin pasar por la red de tarjetas de crédito**, enviando un Webhook de confirmación instantáneo al POS para imprimir los recibos.

---

### 3. Módulo de Seguridad Criptográfica Hardware (HSM & DUKPT)
Muestra la arquitectura de seguridad requerida por normativas PCI-PTS y bancos internacionales:
* **Algoritmo DUKPT (*Derived Unique Key Per Transaction*):** Cada vez que se pulsa el teclado para ingresar un PIN, el sistema deriva una clave criptográfica única e irrepetible utilizando un contador **KSN (*Key Serial Number*)** incremental.
* **Cifrado de PIN Block AES-128:** El PIN del cliente nunca se expone en texto plano en la memoria RAM del sistema operativo; viaja encapsulado dentro de un bloque de seguridad cifrado que únicamente el switch autorizador puede abrir.

---

### 4. Impresora Térmica Integrada con Doble Copia y Expulsión Mecánica
Simula la impresora térmica de rollo continuo (58mm) en la parte superior del terminal:
* **Doble Comprobante:** Permite alternar instantáneamente entre la **Copia Comercio** (con renglón de firma manuscrita para compras por banda) y la **Copia Cliente**.
* **Acción Mecánica de Arrancar Recibo:** Botón de tijera interactivo que despeja la ranura del rollo con sonido mecánico para preparar la terminal para la siguiente venta.
* **Impresión Especializada:** Capacidad de imprimir vouchers de venta, comprobantes de anulación y reportes de liquidación de lote.

---

### 5. Modo Offline y Cola de Almacenamiento Seguro (*Store & Forward*)
Pensado para contingencias del territorio nacional (cortes de fibra óptica o caídas de señal móvil GPRS/4G en zonas del interior):
* Al desactivar la conexión en el panel de control, el POS entra automáticamente en **Modo Offline**.
* El POS no bloquea las ventas: cifra y guarda las transacciones en una **cola de memoria segura local (*Store & Forward*)**.
* En la barra superior del POS se enciende una alerta ámbar con el contador de operaciones en cola.
* Al recuperar la señal, el cajero puede presionar **"Sincronizar Lote"** en la pestaña de auditoría para transmitir y liquidar todas las transacciones almacenadas de forma automática hacia la procesadora.

---

### 6. Módulo de Anulaciones y Reversas Financieras (MTI 0400)
Si el cajero se equivoca en el importe digitado o el cliente solicita la devolución inmediata:
* En el libro de auditoría se puede presionar el botón **"Anular"** sobre cualquier transacción aprobada del lote activo.
* El kernel emite una trama de **Reversa Financiera (ISO-8583 MTI 0400)**.
* **Restitución Automática de Fondos:** Si la compra fue a crédito, restablece inmediatamente el cupo disponible; si fue con tarjeta de débito o pago QR, reintegra el dinero a la cuenta bancaria.
* La impresora térmica expulsa automáticamente el **Ticket de Anulación** correspondiente.

---

### 7. Cierre de Lote / Arqueo Diario de Caja (MTI 0500)
Operación obligatoria al finalizar el turno o la jornada comercial en cualquier negocio paraguayo:
* El botón **"Cierre de Lote"** procesa y concilia todas las transacciones del turno emitiendo la trama **ISO-8583 MTI 0500**.
* **Balance Cuadrado:** Suma y totaliza:
  * Ventas en Tarjeta de Crédito (cantidad de operaciones e importe acumulado).
  * Ventas en Tarjeta de Débito.
  * Pagos recaudados mediante código QR.
  * Menos el importe de las ventas anuladas durante el día.
  * **Importe Total Neto a Liquidar.**
* Imprime el reporte térmico de cierre de lote, incrementa el número secuencial de lote (*Batch Number*) y limpia el libro activo para la siguiente jornada.

---

### 8. Inspector Profundo de Tramas ISO-8583 y Auditoría Inmutable
Herramienta didáctica para que el profesor pueda auditar el intercambio de mensajes campo por campo:
* Cada transacción registrada cuenta con un botón de inspección (`👁`).
* Abre un analizador que muestra el desglose del estándar ISO-8583:
  * `MTI` (*Message Type Identifier*): 0200 Solicitud, 0210 Respuesta, 0400 Reversa, 0500 Cierre.
  * `Primary Bitmap`: Mapa de bits que indica qué campos están presentes en la trama.
  * `Field 3` (*Processing Code*): `000000` para compras a crédito, `200000` para compras a débito.
  * `Field 4` (*Amount*): Monto exacto expresado en 12 dígitos con ceros a la izquierda.
  * `Field 11` (*STAN*): *System Trace Audit Number* secuencial para rastreo bancario.
  * `Field 22` (*POS Entry Mode*): Código que indica cómo se capturó la tarjeta (`051` Chip, `071` Contactless, `031` QR, `021` Banda).
  * `Field 52` (*PIN Block*): Bloque cifrado del PIN bajo DUKPT.
  * `Field 55` (*EMV Data*): Criptograma de aplicación (`Tag 9F26`), resultados de verificación del terminal (`Tag 9F27`), número impredecible (`Tag 9F37`).

---

### 9. Simulador de Smartphone y App Bancaria Móvil (Flujo QR)
Permite experimentar el circuito completo de cobro QR sin requerir un teléfono celular externo:
* La pestaña **"APP BANCO (QR)"** emula un smartphone completo con marco físico, notch superior y barra de gestos.
* Permite alternar entre bancos emisores y muestra en pantalla el saldo disponible de la cuenta del titular.
* Detecta en tiempo real el código QR proyectado en la pantalla del POS.
* Al presionar **"Pagar desde App Banco"**, valida los fondos en el servidor bancario, debita el dinero y muestra una **notificación push realista** en la parte superior del teléfono confirmando la transferencia.

---

### 10. Laboratorio de Pruebas y Simulación de Fallas (QA Sandbox)
Ubicado en la pestaña **"TARJETAS & BANCOS"**, pensado para que el docente o evaluador pueda poner a prueba la resiliencia del software:
* **Edición en Caliente de Tarjetas:** Permite modificar los saldos de cuenta o los cupos de crédito para provocar y validar el rechazo de **"Fondos Insuficientes" (Código ISO 51)**.
* **Modificación de Clave PIN:** Permite cambiar el PIN de una tarjeta para validar el rechazo por **"Clave Incorrecta" (Código ISO 55)**.
* **Simulación de Caídas de Red:** Selector de latencia para probar el comportamiento con 80ms (fibra/5G), 300ms (POS estándar) o 1500ms (red móvil lenta 3G).
* **Prueba de Failover de Procesadoras:** Permite desactivar procesadoras específicas (ej. apagar Fiserv/Bancard) para verificar cómo el motor conmuta automáticamente hacia la red de contingencia (ej. Transbank/Dinelco).

---

### 11. Sintetizador Acústico de Hardware (Web Audio API)
Implementado con la API de audio nativa del navegador, sin dependencias de archivos `.mp3` pesados:
* *Click electrónico de alta frecuencia (1400 Hz)* al pulsar teclas en el teclado numérico.
* *Tono ascendente de inserción (800 Hz a 1200 Hz)* al colocar la tarjeta en la ranura de chip.
* *Doble pitido armónico (1200 Hz / 1800 Hz)* al aproximar una tarjeta a la antena NFC.
* *Melodía armónica ascendente (E5 ➔ A5 ➔ E6)* al confirmarse una venta aprobada.
* *Doble pulso grave (220 Hz)* al producirse un rechazo o error bancario.
* *Cadencia rítmica térmica* que acompaña la salida del ticket impreso.
* Botón en la cabecera superior para activar o silenciar el sonido en cualquier momento.

---

## 💻 Resumen de Componentes y Archivos del Código

| Módulo | Archivo | Responsabilidad Principal |
| :--- | :--- | :--- |
| **Kernel Engine (Backend)** | [`posKernel.js`](file:///c:/Users/ferna/Documents/pos%20OS/src/services/posKernel.js) | Lógica de enrutamiento dual, tramas ISO-8583, DUKPT, Store&Forward y liquidaciones. |
| **Sintetizador Sonoro** | [`audioService.js`](file:///c:/Users/ferna/Documents/pos%20OS/src/services/audioService.js) | Emulación acústica del hardware mediante Web Audio API. |
| **Base de Datos Mock** | [`posData.js`](file:///c:/Users/ferna/Documents/pos%20OS/src/constants/posData.js) | Catálogo de tarjetas de prueba, códigos de respuesta ISO, procesadoras y bancos. |
| **Terminal Física POS** | [`POSTerminal.jsx`](file:///c:/Users/ferna/Documents/pos%20OS/src/components/POSTerminal.jsx) | Chasis del POS, ranuras físicas (Chip, MSR, NFC), impresora térmica y atajos de teclado. |
| **Pantalla Digital POS** | [`POSScreenGUI.jsx`](file:///c:/Users/ferna/Documents/pos%20OS/src/components/POSScreenGUI.jsx) | Interfaz LCD interactiva, máscara de PIN DUKPT, estados y display de código QR. |
| **Topología de Red** | [`ArchitectureFlow.jsx`](file:///c:/Users/ferna/Documents/pos%20OS/src/components/ArchitectureFlow.jsx) | Diagrama en vivo de los 4 nodos (Terminal ➔ HSM ➔ Procesadora ➔ Banco) con inspector. |
| **Auditoría e Inspector** | [`TransactionAuditHistory.jsx`](file:///c:/Users/ferna/Documents/pos%20OS/src/components/TransactionAuditHistory.jsx) | Libro inmutable, reversas de fondos, sincronización offline, cierre de lote e inspector ISO. |
| **Panel de Control** | [`BankProcessorConfig.jsx`](file:///c:/Users/ferna/Documents/pos%20OS/src/components/BankProcessorConfig.jsx) | Modificación en caliente de saldos, cupos, PINs, latencia y prueba de failover. |
| **Simulador Móvil** | [`BankAppSimulator.jsx`](file:///c:/Users/ferna/Documents/pos%20OS/src/components/BankAppSimulator.jsx) | Smartphone emulado con app bancaria para escanear y pagar con QR directo a cuenta. |
| **Consola Kernel** | [`KernelConsoleLog.jsx`](file:///c:/Users/ferna/Documents/pos%20OS/src/components/KernelConsoleLog.jsx) | Telemetría en tiempo real clasificada por categorías de hardware y red. |
| **Controlador Raíz** | [`App.jsx`](file:///c:/Users/ferna/Documents/pos%20OS/src/App.jsx) | Orquestador central de estados, listeners de teclado y despachador transaccional. |
