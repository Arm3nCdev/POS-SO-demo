// Embedded POS Operating System Kernel Core (PayOS v4.2)
// Simulates HAL Drivers, DUKPT Security Module, ISO 8583 Packets, EMV APDU Commands, and Dual Routing Engine

import { ISO_RESPONSE_CODES } from '../constants/posData';

class POSKernelEngine {
  constructor() {
    this.bootTimestamp = new Date().toISOString();
    this.osVersion = 'PayOS Linux Embedded 4.19.230-ARM64';
    this.halStatus = {
      display: 'ONLINE',
      keypad: 'ONLINE',
      emvChipReader: 'READY',
      magStripeReader: 'READY',
      nfcReader: 'ACTIVE_13.56MHZ',
      thermalPrinter: 'PAPER_OK',
      hsmSecurityModule: 'DUKPT_ARMED',
      wifi: true,
      cellular4G: true,
      ethernet: false,
      latencyMs: 120,
    };
    
    // DUKPT Security State
    this.dukptKSN = '98765432100000000001';
    this.transactionCounter = 1042;
    this.batchNumber = 1;
    this.offlineQueue = [];
    this.transactions = [];
    this.logs = [];
  }

  log(category, message, details = null) {
    const entry = {
      id: Math.random().toString(36).substring(2, 9),
      time: new Date().toLocaleTimeString('es-ES', { hour12: false }) + '.' + Math.floor(Math.random() * 900 + 100),
      category, // HAL_KEY, HAL_EMV, HAL_MSR, HAL_NFC, SECURITY, ROUTER, ISO8583, PRINTER, HAL_NET
      message,
      details,
    };
    this.logs.unshift(entry);
    if (this.logs.length > 300) this.logs.pop();
    return entry;
  }

  // Generate Hex DUKPT KSN
  getNextKSN() {
    this.transactionCounter++;
    const countHex = this.transactionCounter.toString(16).padStart(5, '0');
    this.dukptKSN = `98765432100000${countHex}`;
    return this.dukptKSN;
  }

  // Build ISO-8583 Bitmap & Message Payload
  buildISO8583Message(mti, cardData, amount, pinBlock, authCode = '') {
    const pan = cardData?.pan ? cardData.pan.replace(/\s+/g, '') : '9999999999999999';
    const timestamp = new Date().toISOString().replace(/[-:T output.Z]/g, '').slice(4, 14);
    const stan = (this.transactionCounter % 999999).toString().padStart(6, '0');

    return {
      MTI: mti, // 0200 = Auth Request, 0210 = Auth Response, 0400 = Reversal, 0500 = Settlement
      PrimaryBitmap: '7224000000C00000',
      Field3_ProcessingCode: cardData?.type === 'CREDITO' ? '000000' : '200000',
      Field4_Amount: Math.round(amount * 100).toString().padStart(12, '0'),
      Field7_TransmissionTime: timestamp,
      Field11_STAN: stan,
      Field14_ExpirationDate: cardData?.exp ? cardData.exp.replace('/', '') : '1228',
      Field22_POS_EntryMode: cardData?.entryMethod === 'CHIP' ? '051' : cardData?.entryMethod === 'NFC' ? '071' : cardData?.entryMethod === 'QR' ? '031' : '021',
      Field35_Track2: `${pan}=${(cardData?.exp || '12/28').replace('/', '')}20100000`,
      Field41_TerminalID: 'POS-774921',
      Field42_MerchantID: 'MER-8894102',
      Field52_PINBlock: pinBlock ? `DUKPT:${pinBlock}` : 'NO_PIN',
      Field55_EMVData: cardData?.entryMethod === 'CHIP' ? '9F2608A1B2C3D4E5F678909F2701809F100706010A03A000009F370411223344' : null,
      Field39_ResponseCode: authCode ? '00' : null,
    };
  }

  // Dynamic QR Generator according to EMVCo Standard (bypasses acquirer/processor)
  generateDynamicQRPayload(amount, merchantInfo) {
    const txId = 'QR-' + Date.now().toString(36).toUpperCase();
    const emvQrString = `00020101021226580016COM.BANK.DIRECT0115MER-${merchantInfo.merchantId}520454115303840540${amount.toFixed(2)}5802CL5916${merchantInfo.name.slice(0,16)}6007SANTIAGO62150511${txId}6304`;
    
    this.log('HAL_NFC', 'Generando código QR dinámico estándar EMVCo', { txId, amount, emvQrString });
    return {
      txId,
      amount,
      payload: emvQrString,
      createdAt: new Date().toISOString(),
      expiresAt: new Date(Date.now() + 5 * 60 * 1000).toISOString(),
    };
  }

  // Primary Router Executing Business Requirements
  async processTransaction({
    amount,
    cardData,
    entryMethod, // 'CHIP', 'SWIPE', 'NFC', 'QR'
    pinEntered,
    processorConfig,
    bankDatabase,
    isOnline,
    latencyMs
  }) {
    this.log('ROUTER', `Iniciando transacción $${amount.toFixed(2)} vía [${entryMethod}]`);

    // Simulate Network Latency
    await new Promise(res => setTimeout(res, latencyMs));

    // Handle Network Offline (Store & Forward)
    if (!isOnline && entryMethod !== 'OFFLINE_STORE') {
      const queueItem = {
        id: 'OFF-' + Math.random().toString(36).substring(2, 8).toUpperCase(),
        amount,
        cardData: { ...cardData },
        entryMethod,
        timestamp: new Date().toISOString()
      };
      this.log('HAL_NET', 'Conexión a Internet ausente. Transacción enviada a cola Offline (Store & Forward)', { amount, pan: cardData?.pan });
      this.offlineQueue.push(queueItem);
      return {
        success: false,
        responseCode: '91',
        message: 'MODO OFFLINE (GUARDADA)',
        description: 'Transacción guardada en memoria segura del POS (Store & Forward). Se sincronizará automáticamente al volver la conexión.',
        authCode: null,
        isOfflineQueued: true,
      };
    }

    // 1. PAGO CON CÓDIGO QR (BANCO DIRECTO - NO VA A LA PROCESADORA)
    if (entryMethod === 'QR') {
      this.log('ROUTER', 'Ruta QR: Comunicación directa APP BANCO <-> SERVIDOR BANCO (Bypassing Procesadora)', {
        protocol: 'Direct HTTPS WebSocket',
        processorBypassed: true
      });

      // Find issuing bank directly
      const bank = bankDatabase.find(b => b.id === cardData?.bankId) || bankDatabase[0];
      
      this.log('HAL_NET', `Mensaje enviado directamente a servidor de ${bank.name} para validación en App Móvil`, {
        bankEndpoint: bank.apiEndpoint,
        amount
      });

      // Check balance (debit or bank account balance)
      const currentBalance = (cardData?.accountBalance !== null && cardData?.accountBalance !== undefined)
        ? cardData.accountBalance
        : 12500.00;

      if (currentBalance < amount) {
        this.log('ROUTER', `Rechazado por ${bank.name}: Saldo en App Banco insuficiente`, { saldo: currentBalance, monto: amount });
        const failResult = {
          id: 'TX-' + this.transactionCounter,
          stan: (this.transactionCounter % 999999).toString().padStart(6, '0'),
          timestamp: new Date().toISOString(),
          amount,
          entryMethod: 'QR',
          type: 'QR',
          card: { ...cardData },
          success: false,
          responseCode: '51',
          message: ISO_RESPONSE_CODES['51'].message,
          description: `El banco ${bank.name} reporta saldo insuficiente en la App móvil`,
          routingPath: 'POS ➔ APP BANCO ➔ SERVIDOR BANCO (Sin Procesadora)',
          processorName: 'NINGUNA (Directo al Banco)',
          bankName: bank.name,
          authCode: null,
          isVoided: false,
        };
        this.transactions.unshift(failResult);
        return failResult;
      }

      // Deduct balance directly from bank account
      if (cardData && cardData.accountBalance !== null && cardData.accountBalance !== undefined) {
        cardData.accountBalance -= amount;
      }

      const authCode = Math.floor(100000 + Math.random() * 900000).toString();
      this.log('ROUTER', `Aprobación en tiempo real recibida desde App de ${bank.name}`, { authCode });

      const txRecord = {
        id: 'TX-' + this.transactionCounter,
        stan: (this.transactionCounter % 999999).toString().padStart(6, '0'),
        timestamp: new Date().toISOString(),
        amount,
        entryMethod: 'QR',
        type: 'QR',
        card: { ...cardData },
        success: true,
        responseCode: '00',
        message: 'APROBADA (PAGO QR)',
        description: `Transacción confirmada por la App de ${bank.name}`,
        authCode,
        routingPath: 'POS ➔ BANCO APP (Directo, sin procesadora)',
        processorName: 'NINGUNA (Directo al Banco)',
        bankName: bank.name,
        isVoided: false,
      };

      this.transactions.unshift(txRecord);
      return txRecord;
    }

    // 2. VALIDAR PINPAD Y DUKPT ENCRIPTACIÓN (PARA CHIP Y DEBITO)
    let encryptedPinBlock = null;
    if (pinEntered) {
      const ksn = this.getNextKSN();
      this.log('SECURITY', `Módulo HSM: Encriptando PIN con algoritmo DUKPT / AES-128`, { KSN: ksn, pinLength: pinEntered.length });
      
      // Validate PIN against Card PIN
      if (pinEntered !== cardData.pin) {
        this.log('SECURITY', 'HSM Reject: Fallo de verificación de PIN', { inputPin: '****', cardPin: '****' });
        const pinFailResult = {
          id: 'TX-' + this.transactionCounter,
          stan: (this.transactionCounter % 999999).toString().padStart(6, '0'),
          timestamp: new Date().toISOString(),
          amount,
          entryMethod,
          type: cardData.type,
          card: { ...cardData },
          success: false,
          responseCode: '55',
          message: ISO_RESPONSE_CODES['55'].message,
          description: 'El PIN ingresado en el teclado numérico es incorrecto',
          authCode: null,
          routingPath: cardData.type === 'CREDITO' ? 'POS ➔ PROCESADORA ➔ BANCO' : 'POS ➔ BANCO DIRECTO',
          isVoided: false,
        };
        this.transactions.unshift(pinFailResult);
        return pinFailResult;
      }
      encryptedPinBlock = `E_PIN_${Math.random().toString(36).substring(2, 8).toUpperCase()}`;
    }

    // 3. TARJETA DE CREDITO: VA A LA PROCESADORA Y ESTA CONSULTA SI HAY CUPO/SALDO DISPONIBLE AL BANCO
    if (cardData.type === 'CREDITO') {
      // Automatic Multi-Processor Failover Logic
      let processor = processorConfig.find(p => p.active);
      let isFailover = false;

      if (!processor) {
        this.log('ROUTER', 'ALERTA: Todas las procesadoras principales estaban inactivas. Activando failover de contingencia.');
        processor = processorConfig[0];
        isFailover = true;
      }

      const bank = bankDatabase.find(b => b.id === cardData.bankId) || bankDatabase[0];

      this.log('ROUTER', `Flujo CRÉDITO: Enviando ISO-8583 a Procesadora [${processor.name}]${isFailover ? ' (Failover)' : ''}`, {
        processor: processor.name,
        bankTarget: bank.name
      });

      const isoReq = this.buildISO8583Message('0200', { ...cardData, entryMethod }, amount, encryptedPinBlock);
      this.log('ISO8583', `TRAMA OUT MTI 0200 (Solicitud de Autorización de Crédito)`, isoReq);

      this.log('HAL_NET', `Procesadora [${processor.name}] consulta margen de crédito con ${bank.name}`, {
        creditLimit: cardData.creditLimit,
        creditUsed: cardData.creditUsed,
        available: cardData.creditLimit - cardData.creditUsed
      });

      const availableCredit = cardData.creditLimit - cardData.creditUsed;
      if (availableCredit < amount) {
        this.log('ROUTER', `Procesadora [${processor.name}] notifica rechazo de ${bank.name}: Cupo insuficiente`, { availableCredit, amount });
        const failRecord = {
          id: 'TX-' + this.transactionCounter,
          stan: (this.transactionCounter % 999999).toString().padStart(6, '0'),
          timestamp: new Date().toISOString(),
          amount,
          entryMethod,
          type: 'CREDITO',
          card: { ...cardData },
          success: false,
          responseCode: '51',
          message: ISO_RESPONSE_CODES['51'].message,
          description: `El Banco Emisor (${bank.name}) rechazó la transacción por cupo de crédito insuficiente (Disponible: $${availableCredit.toFixed(2)})`,
          authCode: null,
          routingPath: `POS ➔ PROCESADORA (${processor.name}) ➔ BANCO (${bank.name})`,
          processorName: processor.name,
          bankName: bank.name,
          isoReq,
          isVoided: false,
        };
        this.transactions.unshift(failRecord);
        return failRecord;
      }

      // Deduct credit limit on test card
      cardData.creditUsed += amount;

      const authCode = Math.floor(100000 + Math.random() * 900000).toString();
      const isoResp = this.buildISO8583Message('0210', { ...cardData, entryMethod }, amount, encryptedPinBlock, authCode);
      this.log('ISO8583', `TRAMA IN MTI 0210 (Respuesta Autorizada de Procesadora)`, isoResp);

      const successRecord = {
        id: 'TX-' + this.transactionCounter,
        stan: (this.transactionCounter % 999999).toString().padStart(6, '0'),
        timestamp: new Date().toISOString(),
        amount,
        entryMethod,
        type: 'CREDITO',
        card: { ...cardData },
        success: true,
        responseCode: '00',
        message: 'APROBADA (CRÉDITO)',
        description: `Transacción de Crédito autorizada por ${processor.name} previa validación en ${bank.name}`,
        authCode,
        routingPath: `POS ➔ PROCESADORA (${processor.name}) ➔ BANCO (${bank.name})`,
        processorName: processor.name,
        bankName: bank.name,
        isoReq,
        isoResp,
        isVoided: false,
      };

      this.transactions.unshift(successRecord);
      return successRecord;
    }

    // 4. TARJETA DE DEBITO: EL BANCO DIRECTO ES EL QUE VALIDA SI TIENE DISPONIBLE EN SU CUENTA
    if (cardData.type === 'DEBITO') {
      const bank = bankDatabase.find(b => b.id === cardData.bankId) || bankDatabase[0];

      this.log('ROUTER', `Flujo DÉBITO: Conexión Directa POS ➔ Red Interbancaria ➔ ${bank.name}`, {
        processorBypassed: 'Conexión Directa al Switch del Banco',
        bank: bank.name
      });

      const isoReq = this.buildISO8583Message('0200', { ...cardData, entryMethod }, amount, encryptedPinBlock);
      this.log('ISO8583', `TRAMA OUT MTI 0200 (Consulta Directa a Banco de Débito)`, isoReq);

      this.log('HAL_NET', `Banco [${bank.name}] valida saldo de cuenta en tiempo real`, {
        accountBalance: cardData.accountBalance,
        amount
      });

      if (cardData.accountBalance < amount) {
        this.log('ROUTER', `Banco [${bank.name}] rechaza: Saldo en cuenta corriente/ahorro insuficiente`, { balance: cardData.accountBalance, amount });
        const failRecord = {
          id: 'TX-' + this.transactionCounter,
          stan: (this.transactionCounter % 999999).toString().padStart(6, '0'),
          timestamp: new Date().toISOString(),
          amount,
          entryMethod,
          type: 'DEBITO',
          card: { ...cardData },
          success: false,
          responseCode: '51',
          message: ISO_RESPONSE_CODES['51'].message,
          description: `El Banco ${bank.name} verificó directamente el saldo de la cuenta y es insuficiente (Saldo: $${cardData.accountBalance.toFixed(2)})`,
          authCode: null,
          routingPath: `POS ➔ BANCO DIRECTO (${bank.name})`,
          processorName: 'RED INTERBANCARIA / DIRECTO BANCO',
          bankName: bank.name,
          isoReq,
          isVoided: false,
        };
        this.transactions.unshift(failRecord);
        return failRecord;
      }

      // Deduct balance on test card
      cardData.accountBalance -= amount;

      const authCode = Math.floor(100000 + Math.random() * 900000).toString();
      const isoResp = this.buildISO8583Message('0210', { ...cardData, entryMethod }, amount, encryptedPinBlock, authCode);
      this.log('ROUTER', `Banco [${bank.name}] aprobó y debitó $${amount.toFixed(2)} de la cuenta`, { authCode });

      const successRecord = {
        id: 'TX-' + this.transactionCounter,
        stan: (this.transactionCounter % 999999).toString().padStart(6, '0'),
        timestamp: new Date().toISOString(),
        amount,
        entryMethod,
        type: 'DEBITO',
        card: { ...cardData },
        success: true,
        responseCode: '00',
        message: 'APROBADA (DÉBITO)',
        description: `Transacción de Débito validada y debitada directamente por ${bank.name}`,
        authCode,
        routingPath: `POS ➔ BANCO DIRECTO (${bank.name})`,
        processorName: 'DIRECTO A BANCO (Switch Interbancario)',
        bankName: bank.name,
        isoReq,
        isoResp,
        isVoided: false,
      };

      this.transactions.unshift(successRecord);
      return successRecord;
    }

    return {
      success: false,
      responseCode: '96',
      message: 'ERROR SISTEMA POS',
      description: 'Tipo de instrumento de pago no soportado por el Kernel POS',
      authCode: null
    };
  }

  // Void (Anulación de Transacción)
  voidTransaction(txId, cardsDatabase) {
    const tx = this.transactions.find(t => t.id === txId);
    if (!tx) {
      return { success: false, message: 'Transacción no encontrada' };
    }
    if (tx.isVoided) {
      return { success: false, message: 'La transacción ya fue anulada previamente' };
    }
    if (!tx.success) {
      return { success: false, message: 'Solo se pueden anular transacciones aprobadas' };
    }

    this.log('ROUTER', `Iniciando ANULACIÓN de transacción [${tx.id}] por $${tx.amount.toFixed(2)}`);

    // Reverse funds on card
    if (cardsDatabase && tx.card) {
      const liveCard = cardsDatabase.find(c => c.id === tx.card.id);
      if (liveCard) {
        if (tx.type === 'CREDITO') {
          liveCard.creditUsed = Math.max(0, liveCard.creditUsed - tx.amount);
          this.log('ROUTER', `Cupo de crédito devuelto a la tarjeta: +$${tx.amount.toFixed(2)}`, { nuevoDisponible: liveCard.creditLimit - liveCard.creditUsed });
        } else if (tx.type === 'DEBITO' || tx.type === 'QR') {
          if (liveCard.accountBalance !== null) {
            liveCard.accountBalance += tx.amount;
            this.log('ROUTER', `Saldo devuelto a la cuenta bancaria: +$${tx.amount.toFixed(2)}`, { nuevoSaldo: liveCard.accountBalance });
          }
        }
      }
    }

    const isoReversal = {
      MTI: '0400', // Reversal Message Request
      Field3_ProcessingCode: '020000',
      Field4_Amount: Math.round(tx.amount * 100).toString().padStart(12, '0'),
      Field11_STAN: tx.stan,
      Field38_AuthCodeOriginal: tx.authCode,
      Field39_ResponseCode: '00',
    };
    this.log('ISO8583', `TRAMA OUT MTI 0400 (Reversal / Anulación de Cargo)`, isoReversal);

    tx.isVoided = true;
    tx.voidedAt = new Date().toISOString();

    const voidReceipt = this.generateVoidReceipt(tx);
    return {
      success: true,
      message: 'ANULACIÓN EXITOSA',
      voidReceipt,
      transaction: tx
    };
  }

  // Synchronize Offline Queue (Store & Forward)
  async syncOfflineQueue(processorConfig, bankDatabase) {
    this.log('HAL_NET', `Sincronizando ${this.offlineQueue.length} transacciones almacenadas en cola offline...`);
    let processed = 0;
    const items = [...this.offlineQueue];
    this.offlineQueue = [];

    for (const item of items) {
      await this.processTransaction({
        amount: item.amount,
        cardData: item.cardData,
        entryMethod: item.entryMethod,
        pinEntered: item.cardData.pin,
        processorConfig,
        bankDatabase,
        isOnline: true,
        latencyMs: 150
      });
      processed++;
    }

    this.log('HAL_NET', `Sincronización completada. ${processed} transacciones liquidadas.`);
    return { count: processed };
  }

  // Batch Settlement / Arqueo Diario (Cierre de Lote)
  executeBatchSettlement(merchantInfo) {
    this.log('ROUTER', `Ejecutando CIERRE DE LOTE #${this.batchNumber.toString().padStart(4, '0')} (Arqueo y Liquidación)`);

    const activeTxs = this.transactions.filter(t => t.success && !t.isVoided);
    const voidedTxs = this.transactions.filter(t => t.isVoided);

    const creditTxs = activeTxs.filter(t => t.type === 'CREDITO');
    const debitTxs = activeTxs.filter(t => t.type === 'DEBITO');
    const qrTxs = activeTxs.filter(t => t.type === 'QR');

    const totalCredit = creditTxs.reduce((sum, t) => sum + t.amount, 0);
    const totalDebit = debitTxs.reduce((sum, t) => sum + t.amount, 0);
    const totalQR = qrTxs.reduce((sum, t) => sum + t.amount, 0);
    const totalVoided = voidedTxs.reduce((sum, t) => sum + t.amount, 0);
    const netTotal = totalCredit + totalDebit + totalQR;

    const isoSettlement = {
      MTI: '0500', // Settlement Request
      Field3_ProcessingCode: '920000',
      Field4_BatchTotal: Math.round(netTotal * 100).toString().padStart(12, '0'),
      Field60_BatchNumber: this.batchNumber.toString().padStart(4, '0'),
      Field62_TxCount: activeTxs.length.toString(),
      Field39_ResponseCode: '00',
    };
    this.log('ISO8583', `TRAMA OUT MTI 0500 (Batch Settlement / Cierre de Lote)`, isoSettlement);

    const now = new Date();
    const dateStr = now.toLocaleDateString('es-ES') + ' ' + now.toLocaleTimeString('es-ES');

    const settlementReceipt = {
      title: '*** CIERRE DE LOTE / ARQUEO ***',
      batchNumber: this.batchNumber.toString().padStart(4, '0'),
      merchantName: merchantInfo.name,
      terminalId: merchantInfo.terminalId,
      merchantId: merchantInfo.merchantId,
      dateTime: dateStr,
      creditCount: creditTxs.length,
      creditTotal: `$ ${totalCredit.toFixed(2)}`,
      debitCount: debitTxs.length,
      debitTotal: `$ ${totalDebit.toFixed(2)}`,
      qrCount: qrTxs.length,
      qrTotal: `$ ${totalQR.toFixed(2)}`,
      voidCount: voidedTxs.length,
      voidTotal: `$ ${totalVoided.toFixed(2)}`,
      totalCount: activeTxs.length,
      netTotal: `$ ${netTotal.toFixed(2)}`,
      status: 'LOTE CUADRADO Y CONCILIADO (STATUS 00)'
    };

    this.batchNumber++;
    return {
      batchNumber: this.batchNumber - 1,
      settlementReceipt,
      netTotal,
      activeCount: activeTxs.length
    };
  }

  // Thermal Printer Output Generator (Generates Merchant Copy and Customer Copy)
  generateThermalReceipts(txResult, merchantInfo, cardData, amount) {
    this.log('PRINTER', 'Generando buffers para Impresora Térmica (Copia Comercio & Copia Cliente)');
    
    const now = new Date();
    const dateStr = now.toLocaleDateString('es-ES') + ' ' + now.toLocaleTimeString('es-ES');
    const maskedPan = cardData ? cardData.pan.slice(0, 4) + ' **** **** ' + cardData.pan.slice(-4) : 'PAY-QR-TOKEN';
    const cardholder = cardData ? cardData.cardholder : 'CLIENTE BANCO APP';
    const cardType = cardData ? cardData.type : 'PAGO DIGITAL QR';

    const merchantCopy = {
      title: '*** COPIA COMERCIO ***',
      merchantName: merchantInfo.name,
      merchantRut: merchantInfo.rut,
      terminalId: merchantInfo.terminalId,
      merchantId: merchantInfo.merchantId,
      dateTime: dateStr,
      cardType: cardType,
      cardBrand: cardData?.brand || 'EMV QR',
      maskedPan: maskedPan,
      cardholder: cardholder,
      entryMethod: cardData?.entryMethod || 'QR',
      aid: cardData?.aid || 'A0000000031010',
      authCode: txResult.authCode,
      responseCode: txResult.responseCode,
      routingInfo: txResult.routingPath,
      amount: `$ ${amount.toFixed(2)}`,
      requiresSignature: cardData?.type === 'CREDITO' && cardData?.entryMethod === 'SWIPE',
      isCustomerCopy: false,
    };

    const customerCopy = {
      title: '*** COPIA CLIENTE ***',
      merchantName: merchantInfo.name,
      merchantRut: merchantInfo.rut,
      terminalId: merchantInfo.terminalId,
      dateTime: dateStr,
      cardType: cardType,
      cardBrand: cardData?.brand || 'EMV QR',
      maskedPan: maskedPan,
      cardholder: cardholder,
      authCode: txResult.authCode,
      responseCode: txResult.responseCode,
      amount: `$ ${amount.toFixed(2)}`,
      requiresSignature: false,
      isCustomerCopy: true,
    };

    return { merchantCopy, customerCopy };
  }

  generateVoidReceipt(tx) {
    this.log('PRINTER', 'Generando ticket térmico de Anulación / Devolución');
    const now = new Date();
    const dateStr = now.toLocaleDateString('es-ES') + ' ' + now.toLocaleTimeString('es-ES');
    return {
      title: '*** TICKET DE ANULACIÓN ***',
      dateTime: dateStr,
      originalTxId: tx.id,
      originalStan: tx.stan,
      originalAuthCode: tx.authCode,
      cardBrand: tx.card?.brand || 'TARJETA',
      maskedPan: tx.card?.pan ? tx.card.pan.slice(0, 4) + ' **** **** ' + tx.card.pan.slice(-4) : 'PAY-TOKEN',
      amount: `$ ${tx.amount.toFixed(2)}`,
      status: 'ANULADA / FONDOS REVERSADOS (MTI 0400)',
      isCustomerCopy: false,
    };
  }
}

export const posKernel = new POSKernelEngine();
