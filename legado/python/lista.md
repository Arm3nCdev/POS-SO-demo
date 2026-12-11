# 📋 Guía Técnica y Funcionalidades del Sistema PayOS v5.0 (Python + Web)
### *Documento Didáctico de Arquitectura FinTech para Presentación Académica*
*Contextualizado para el ecosistema de pagos electrónicos e ISO-8583*

---

## 🎯 Resumen Ejecutivo para la Presentación
> *"Este proyecto es un **simulador didáctico de terminal de cobro (POS) y switch transaccional** implementado en Python y tecnologías web ligeras (HTML/CSS). Su propósito no es simular hardware físico a nivel de drivers de bajo nivel, sino modelar con rigor conceptual la **máquina de estados de una transacción**, el estándar internacional de mensajería **ISO-8583**, el ciclo de vida de los pagos (Autorización ➔ Reversa ➔ Cierre de Lote ➔ Compensación/Liquidación) y los mecanismos de resiliencia ante contingencias de red (Timeouts con reversa técnica automática y detección de duplicados)."*

---

## 📑 Índice de Funcionalidades y Conceptos Rigurosos

1. [Delimitación del Alcance del Simulador](#1-delimitación-del-alcance-del-simulador)
2. [Aclaración Crítica sobre Criptografía EMV (Tag 9F26)](#2-aclaración-crítica-sobre-criptografía-emv-tag-9f26)
3. [El Ciclo de Vida Transaccional (Los 4 Procesos Financieros)](#3-el-ciclo-de-vida-transaccional-los-4-procesos-financieros)
4. [Manejo de Fallos: Timeouts y Reversa Automática (MTI 0420)](#4-manejo-de-fallos-timeouts-y-reversa-automática-mti-0420)
5. [Detección de Duplicados e Idempotencia (STAN + RRN)](#5-detección-de-duplicados-e-idempotencia-stan--rrn)
6. [Separación: Cierre de Terminal vs Liquidación Interbancaria](#6-separación-cierre-de-terminal-vs-liquidación-interbancaria)
7. [Enrutamiento Realista de Tarjetas y Código QR](#7-enrutamiento-realista-de-tarjetas-y-código-qr)
8. [Arquitectura del Código Fuente (Python + Web)](#8-arquitectura-del-código-fuente-python--web)

---

### 1. Delimitación del Alcance del Simulador
* **Qué SÍ hace:**
  * Modela la lógica de negocio de la terminal POS y del autorizador/switch.
  * Genera, transmite e interpreta tramas normalizadas **ISO-8583** (MTI `0200`, `0210`, `0400`, `0420`, `0500`, `0510`).
  * Administra la máquina de estados formal de cada operación.
  * Ejecuta reversas técnicas automáticas ante falta de respuesta oportuna de la red.
  * Realiza el arqueo local de lote de la terminal y demuestra la posterior compensación bancaria.
* **Qué NO hace:**
  * No interactúa con microcontroladores físicos reales ni sustituye una terminal certificada PCI-PTS nivel 1.
  * No efectúa compensaciones masivas de fondos reales en cuentas del Banco Central.

---

### 2. Aclaración Crítica sobre Criptografía EMV (Tag 9F26)
* **Error conceptual común:** Creer que la terminal POS "valida" la autenticidad del criptograma financiero simplemente por leer el chip.
* **Realidad de la industria:**
  * El chip de la tarjeta genera el **ARQC** (*Application Request Cryptogram*, Tag `9F26`) usando su clave secreta interna.
  * **El POS NO PUEDE validar la autenticidad financiera del ARQC**, ya que no cuenta con la Clave Maestra del Emisor (IMK).
  * La terminal simplemente lee el tag y lo empaqueta en el **Campo 55** de la trama ISO-8583.
  * Es el **Banco Emisor**, a través de su Hardware Security Module (**HSM**), quien valida el ARQC y responde con un **ARPC** (*Application Response Cryptogram*, Tag `91`).

---

### 3. El Ciclo de Vida Transaccional (Los 4 Procesos Financieros)
Para evitar confusiones conceptuales, el sistema distingue con total claridad las cuatro fases:

1. **Autorización (MTI 0200 / 0210):**
   * Consulta en tiempo real al emisor.
   * Valida línea de crédito o saldo y bloquea temporalmente los fondos (*hold*).
   * **No transfiere dinero real entre cuentas en ese instante.**
2. **Reversa (MTI 0420 / 0400):**
   * Deshace la retención previa de fondos.
   * Se produce por causas técnicas (timeout de red, atasco de ticket) o por solicitud manual inmediata del cajero dentro del turno activo.
3. **Cierre Operativo de la Terminal (MTI 0500):**
   * Arqueo local que realiza el comercio al culminar la jornada.
   * Corta el lote en el POS y transmite los totales de control acumulados al procesador adquirente.
4. **Compensación y Liquidación (Clearing & Settlement):**
   * Proceso centralizado del procesador adquirente y la cámara de compensación.
   * Cruza las transacciones de todas las terminales contra los bancos emisores, descuenta la tasa de descuento mercantil (**MDR**) y programa la transferencia bancaria real al comercio (Fecha Valor T+1).

---

### 4. Manejo de Fallos: Timeouts y Reversa Automática (MTI 0420)
Si la terminal transmite una solicitud de compra (`MTI 0200`) y la conexión sufre una interrupción o demora excesiva:
* La terminal dispara su temporizador de espera (*response timeout*).
* Si el tiempo expira sin recibir la respuesta `MTI 0210`, la terminal declara la operación en estado `TIMEOUT_REVERSADA`.
* Inmediatamente, la terminal emite una trama de **Reversal Advice (`MTI 0420`)** al switch con los mismos identificadores (STAN, RRN, Monto).
* El switch y el emisor procesan el aviso y **liberan cualquier retención de saldo**, protegiendo al tarjetahabiente de cobros duplicados.

---

### 5. Detección de Duplicados e Idempotencia (STAN + RRN)
Cada transacción posee una clave de idempotencia única: `TerminalID + BatchNumber + STAN + RRN`.
* Si un reintento de red genera el envío de un mensaje duplicado, el switch transaccional lo detecta.
* Retorna la respuesta registrada previamente o el código de rechazo `94 (Transacción Duplicada)`, impidiendo débitos dobles.

---

### 6. Separación: Cierre de Terminal vs Liquidación Interbancaria
* **Cierre de Lote del POS:**
  * Ocurre en el punto de venta.
  * Totaliza compras aprobadas y anulaciones del lote.
  * Cambia el estado a `LOTE_CERRADO` e incrementa el número de lote para el siguiente turno.
* **Liquidación del Procesador:**
  * Ocurre en el backend bancario.
  * Aplica las comisiones MDR (ej. 2.5% crédito, 1.2% débito).
  * Calcula el monto líquido transferible a la cuenta del comercio.
  * Cambia el estado de las transacciones a `CONCILIADA`.

---

### 7. Enrutamiento Realista de Tarjetas y Código QR
* **Tarjetas de Débito y Crédito:** Ambas son procesadas por la red adquirente y conmutadas según el BIN (los primeros dígitos del PAN) hacia las marcas o el switch interbancario correspondiente. El débito no "se salta" la infraestructura de procesamiento; cumple con los estándares de enrutamiento y compensación adquirente.
* **Cobro con QR Dinámico:** Emula la proyección de códigos estándar EMVCo con débito directo desde la app móvil del cliente (estilo SIPAP / SPI), con confirmación y webhook en tiempo real al terminal.

---

### 8. Arquitectura del Código Fuente (Python + Web)

| Archivo | Responsabilidad |
| :--- | :--- |
| **[`app.py`](file:///c:/Users/ferna/Documents/pos%20OS/app.py)** | Servidor Flask y API REST para comunicar la web con los módulos Python. |
| **[`backend/models.py`](file:///c:/Users/ferna/Documents/pos%20OS/backend/models.py)** | Definición de la máquina de estados (`TransactionStatus`), catálogos y modelos. |
| **[`backend/iso8583.py`](file:///c:/Users/ferna/Documents/pos%20OS/backend/iso8583.py)** | Constructor y analizador didáctico de tramas ISO-8583 (`0200`, `0210`, `0400`, `0420`, `0500`, `0510`). |
| **[`backend/pos_terminal.py`](file:///c:/Users/ferna/Documents/pos%20OS/backend/pos_terminal.py)** | Lógica de la terminal comercial (captura, timeouts, emisión de reversa 0420 y corte de lote). |
| **[`backend/processor_switch.py`](file:///c:/Users/ferna/Documents/pos%20OS/backend/processor_switch.py)** | Switch transaccional, validación emisor, deduplicación y motor de compensación y liquidación. |
| **[`templates/index.html`](file:///c:/Users/ferna/Documents/pos%20OS/templates/index.html)** | Interfaz web en HTML5 dividida en POS, Smartphone QR, Laboratorio QA y Auditoría ISO. |
| **[`static/css/style.css`](file:///c:/Users/ferna/Documents/pos%20OS/static/css/style.css)** | Estilos CSS modernos, responsivos y limpios. |
| **[`static/js/app.js`](file:///c:/Users/ferna/Documents/pos%20OS/static/js/app.js)** | JavaScript ligero para interactividad, llamadas fetch y visor modal ISO. |
| **[`run.bat`](file:///c:/Users/ferna/Documents/pos%20OS/run.bat)** | Lanzador ejecutable con un solo clic en Windows. |
| **[`test_flows.py`](file:///c:/Users/ferna/Documents/pos%20OS/test_flows.py)** | Suite automatizada de verificación de flujos financieros. |
