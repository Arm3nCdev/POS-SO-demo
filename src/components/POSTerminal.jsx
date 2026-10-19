import React, { useState, useEffect } from 'react';
import POSScreenGUI from './POSScreenGUI';
import { 
  Radio, 
  CreditCard, 
  Delete, 
  XCircle, 
  CheckCircle, 
  Printer, 
  Scissors,
  ChevronDown
} from 'lucide-react';
import { posAudio } from '../services/audioService';

export default function POSTerminal({
  screenState,
  amount,
  selectedCard,
  selectedMethod,
  pinInput,
  txResult,
  qrData,
  merchant,
  isOnline,
  offlineCount = 0,
  receipts,
  cards = [],
  onSelectCard,
  onKeyPress,
  onMethodSelect,
  onResetCard,
  onSwipeCard,
  onInsertChipCard,
  onTapNFC,
  onDismissReceipt
}) {
  const [activeReceiptTab, setActiveReceiptTab] = useState('MERCHANT'); // 'MERCHANT', 'CUSTOMER'
  const [showCardMenu, setShowCardMenu] = useState(false);

  // Physical Computer Keyboard Event Listener (0-9, Enter, Backspace, Esc)
  useEffect(() => {
    const handlePhysicalKeyDown = (e) => {
      // Don't intercept if user is typing in an input
      if (e.target.tagName === 'INPUT' || e.target.tagName === 'TEXTAREA' || e.target.tagName === 'SELECT') {
        return;
      }

      if (e.key >= '0' && e.key <= '9') {
        posAudio.playKeypadBeep();
        onKeyPress(e.key);
      } else if (e.key === 'Enter') {
        posAudio.playKeypadBeep();
        onKeyPress('ENTER');
      } else if (e.key === 'Backspace' || e.key === 'Delete') {
        posAudio.playKeypadBeep();
        onKeyPress('CLEAR');
      } else if (e.key === 'Escape') {
        posAudio.playKeypadBeep();
        onKeyPress('CANCEL');
      }
    };

    window.addEventListener('keydown', handlePhysicalKeyDown);
    return () => window.removeEventListener('keydown', handlePhysicalKeyDown);
  }, [onKeyPress]);

  const handleKeyClick = (key) => {
    posAudio.playKeypadBeep();
    onKeyPress(key);
  };

  const handleChipClick = () => {
    posAudio.playCardInsert();
    onInsertChipCard();
  };

  const handleSwipeClick = () => {
    posAudio.playCardInsert();
    onSwipeCard();
  };

  const handleNfcClick = () => {
    posAudio.playNfcTap();
    onTapNFC();
  };

  // Determine current receipt to display
  const currentReceipt = receipts?.settlementReceipt
    ? receipts.settlementReceipt
    : receipts?.voidReceipt
    ? receipts.voidReceipt
    : activeReceiptTab === 'CUSTOMER' && receipts?.customerCopy
    ? receipts.customerCopy
    : receipts?.merchantCopy;

  return (
    <div className="flex flex-col items-center justify-start w-full max-w-[430px] mx-auto relative select-none">
      
      {/* 1. PHYSICAL THERMAL PRINTER SLOT (TOP EMISSION) */}
      <div className="w-full flex flex-col items-center relative z-20">
        <div className="w-52 h-3.5 bg-slate-900 rounded-t-lg border-t border-x border-slate-700 shadow-inner flex justify-center items-center">
          <div className="w-40 h-1 bg-slate-950 rounded-full" />
        </div>

        {/* Emerged Thermal Receipt Paper */}
        {receipts && currentReceipt && (
          <div className="receipt-paper w-76 p-4 text-[11px] font-mono rounded-b-md shadow-2xl relative my-1 z-30 transition-all border-x border-b border-slate-300">
            
            {/* Paper Header / Tabs / Tear off action */}
            <div className="flex justify-between items-center text-[10px] text-slate-600 border-b border-dashed border-slate-400 pb-1.5 mb-2">
              <span className="flex items-center gap-1 font-bold text-slate-800">
                <Printer className="w-3.5 h-3.5 text-cyan-700" /> 
                {receipts.settlementReceipt ? 'CIERRE LOTE' : receipts.voidReceipt ? 'ANULACIÓN' : 'IMPRESIÓN TÉRMICA'}
              </span>

              {/* Toggle Merchant / Customer Copy if sales receipt */}
              {receipts.merchantCopy && receipts.customerCopy && (
                <div className="flex items-center bg-slate-200 p-0.5 rounded text-[9px] font-bold">
                  <button
                    onClick={() => setActiveReceiptTab('MERCHANT')}
                    className={`px-1.5 py-0.5 rounded transition ${activeReceiptTab === 'MERCHANT' ? 'bg-white shadow text-slate-900' : 'text-slate-600'}`}
                  >
                    Comercio
                  </button>
                  <button
                    onClick={() => setActiveReceiptTab('CUSTOMER')}
                    className={`px-1.5 py-0.5 rounded transition ${activeReceiptTab === 'CUSTOMER' ? 'bg-white shadow text-slate-900' : 'text-slate-600'}`}
                  >
                    Cliente
                  </button>
                </div>
              )}

              {/* Tear off receipt */}
              {onDismissReceipt && (
                <button
                  onClick={onDismissReceipt}
                  className="flex items-center gap-1 bg-slate-200 hover:bg-rose-100 text-slate-700 hover:text-rose-700 px-1.5 py-0.5 rounded text-[9px] font-bold transition"
                  title="Arrancar comprobante térmico"
                >
                  <Scissors className="w-3 h-3" /> Arrancar
                </button>
              )}
            </div>

            {/* Receipt Content */}
            <div className="text-center font-bold text-slate-950 uppercase tracking-wide text-xs mb-0.5">
              {currentReceipt.merchantName || merchant.name}
            </div>
            <div className="text-center text-[9px] text-slate-600 mb-2">
              RUT: {merchant.rut} | TID: {merchant.terminalId}
              <div>{currentReceipt.dateTime}</div>
            </div>

            {/* Standard Sales Receipt Fields */}
            {receipts.merchantCopy && (
              <>
                <div className="border-t border-b border-dashed border-slate-300 py-1.5 my-1.5 space-y-0.5 text-slate-800">
                  <div className="flex justify-between">
                    <span>TIPO INSTRUMENTO:</span>
                    <span className="font-bold">{currentReceipt.cardType}</span>
                  </div>
                  <div className="flex justify-between">
                    <span>MARCA / RED:</span>
                    <span>{currentReceipt.cardBrand}</span>
                  </div>
                  <div className="flex justify-between">
                    <span>NUMERO CUENTA:</span>
                    <span>{currentReceipt.maskedPan}</span>
                  </div>
                  <div className="flex justify-between">
                    <span>TITULAR:</span>
                    <span className="truncate max-w-[150px]">{currentReceipt.cardholder}</span>
                  </div>
                </div>

                <div className="flex justify-between items-center py-1 font-bold text-slate-950 text-sm">
                  <span>TOTAL COBRADO:</span>
                  <span className="text-base text-slate-950 font-black">{currentReceipt.amount}</span>
                </div>

                <div className="bg-slate-100 p-1.5 rounded text-[9px] text-slate-700 mt-1 border border-slate-200 space-y-0.5">
                  <div className="flex justify-between font-mono">
                    <span>CÓDIGO AUTORIZACIÓN:</span>
                    <span className="font-bold text-slate-950">{currentReceipt.authCode}</span>
                  </div>
                  <div className="flex justify-between font-mono text-[8px] text-slate-500">
                    <span>ENRUTAMIENTO:</span>
                    <span className="truncate max-w-[150px]">{currentReceipt.routingInfo}</span>
                  </div>
                </div>

                <div className="text-center text-[9px] font-bold mt-2 pt-1 border-t border-slate-300 text-slate-800">
                  {currentReceipt.title}
                </div>

                {currentReceipt.requiresSignature && (
                  <div className="mt-3 pt-3 border-t border-slate-400 text-center text-[9px] text-slate-600">
                    ___________________________________
                    <div>FIRMA CLIENTE (COMPROBANTE COMERCIO)</div>
                  </div>
                )}
              </>
            )}

            {/* Void / Anulación Receipt Fields */}
            {receipts.voidReceipt && (
              <div className="space-y-1 text-slate-800 border-t border-b border-dashed border-slate-300 py-2 my-1">
                <div className="text-center font-bold text-rose-700 text-xs">{receipts.voidReceipt.title}</div>
                <div className="flex justify-between text-[10px]">
                  <span>ORIGINAL TxID:</span>
                  <span className="font-bold">{receipts.voidReceipt.originalTxId}</span>
                </div>
                <div className="flex justify-between text-[10px]">
                  <span>AUTORIZACION ANULADA:</span>
                  <span className="font-bold">{receipts.voidReceipt.originalAuthCode}</span>
                </div>
                <div className="flex justify-between text-[10px]">
                  <span>MONTO DEVUELTO:</span>
                  <span className="font-bold text-rose-700">{receipts.voidReceipt.amount}</span>
                </div>
                <div className="text-center text-[9px] font-bold text-emerald-800 bg-emerald-50 p-1 rounded mt-1">
                  {receipts.voidReceipt.status}
                </div>
              </div>
            )}

            {/* Batch Settlement Report Receipt Fields */}
            {receipts.settlementReceipt && (
              <div className="space-y-1 text-slate-800 border-t border-b border-dashed border-slate-300 py-2 my-1">
                <div className="text-center font-bold text-slate-900 text-xs">{receipts.settlementReceipt.title}</div>
                <div className="text-center text-[10px] text-slate-500 font-bold mb-1">
                  LOTE N° {receipts.settlementReceipt.batchNumber}
                </div>
                <div className="flex justify-between text-[10px]">
                  <span>VENTAS CRÉDITO ({receipts.settlementReceipt.creditCount}):</span>
                  <span className="font-bold">{receipts.settlementReceipt.creditTotal}</span>
                </div>
                <div className="flex justify-between text-[10px]">
                  <span>VENTAS DÉBITO ({receipts.settlementReceipt.debitCount}):</span>
                  <span className="font-bold">{receipts.settlementReceipt.debitTotal}</span>
                </div>
                <div className="flex justify-between text-[10px]">
                  <span>PAGOS QR ({receipts.settlementReceipt.qrCount}):</span>
                  <span className="font-bold">{receipts.settlementReceipt.qrTotal}</span>
                </div>
                <div className="flex justify-between text-[10px] text-rose-700">
                  <span>ANULACIONES ({receipts.settlementReceipt.voidCount}):</span>
                  <span className="font-bold">-{receipts.settlementReceipt.voidTotal}</span>
                </div>
                <div className="flex justify-between text-xs font-black border-t border-slate-400 pt-1 mt-1 text-slate-950">
                  <span>TOTAL NETO CONCILIADO:</span>
                  <span>{receipts.settlementReceipt.netTotal}</span>
                </div>
                <div className="text-center text-[9px] font-bold text-emerald-800 bg-emerald-50 p-1 rounded mt-1">
                  {receipts.settlementReceipt.status}
                </div>
              </div>
            )}

          </div>
        )}
      </div>

      {/* 2. MAIN POS HARDWARE CASING */}
      <div className="pos-terminal-frame w-full flex flex-col items-center space-y-3.5 shadow-2xl">
        
        {/* Top NFC Sensor Area */}
        <div 
          onClick={handleNfcClick}
          className="w-full bg-slate-900/90 rounded-xl p-2.5 border border-slate-800 flex items-center justify-between cursor-pointer hover:border-emerald-500/60 hover:bg-slate-900 transition group relative"
          title="Haga clic aquí para simular pago NFC Contactless / Reloj Smartwatch"
        >
          <div className="flex items-center gap-2.5">
            <div className="w-8 h-8 rounded-lg bg-emerald-950 border border-emerald-500/40 flex items-center justify-center text-emerald-400 group-hover:scale-110 transition shadow-lg shadow-emerald-500/20">
              <Radio className="w-4 h-4 animate-pulse" />
            </div>
            <div className="text-left">
              <div className="text-[11px] font-bold text-slate-100 flex items-center gap-1.5">
                <span>ZONA TAP NFC / CONTACTLESS</span>
                <span className="w-1.5 h-1.5 rounded-full bg-emerald-400 animate-ping" />
              </div>
              <div className="text-[9px] text-slate-400">Aproxime Tarjeta o Reloj Smartwatch aquí</div>
            </div>
          </div>
          <span className="text-[9px] font-mono bg-emerald-500/20 text-emerald-300 px-2 py-0.5 rounded border border-emerald-500/40 font-bold group-hover:bg-emerald-500/30 transition">
            TAP NFC
          </span>
        </div>

        {/* 3. TOUCHSCREEN DISPLAY CONTAINER */}
        <div className="w-full h-[335px] rounded-2xl overflow-hidden border-2 border-slate-800 shadow-2xl relative">
          <POSScreenGUI
            screenState={screenState}
            amount={amount}
            selectedCard={selectedCard}
            selectedMethod={selectedMethod}
            pinInput={pinInput}
            txResult={txResult}
            qrData={qrData}
            merchant={merchant}
            isOnline={isOnline}
            offlineCount={offlineCount}
            onMethodSelect={onMethodSelect}
            onReset={onResetCard}
          />
        </div>

        {/* Magnetic Swipe Slot Indicator on the side */}
        <div 
          onClick={handleSwipeClick}
          className="w-full bg-slate-900/80 hover:bg-amber-950/40 p-2.5 rounded-xl border border-dashed border-amber-500/40 cursor-pointer flex items-center justify-between text-amber-400 hover:border-amber-400 transition group"
          title="Haga clic para deslizar banda magnética Track 2"
        >
          <div className="flex items-center gap-2">
            <CreditCard className="w-4 h-4 text-amber-400 group-hover:rotate-12 transition" />
            <div className="text-left">
              <span className="text-[11px] font-mono font-bold text-slate-200 group-hover:text-amber-300">
                RANURA BANDA MAGNÉTICA
              </span>
              <div className="text-[9px] text-slate-400">Lectura cabezal MSR Track 2</div>
            </div>
          </div>
          <span className="text-[9px] font-mono bg-amber-500/20 text-amber-300 px-2 py-0.5 rounded border border-amber-500/40 font-bold">
            DESLIZAR
          </span>
        </div>

        {/* 4. PHYSICAL KEYPAD MATRIX */}
        <div className="w-full grid grid-cols-3 gap-2.5 p-2 bg-slate-900/60 rounded-2xl border border-slate-800/80 shadow-inner">
          {['1', '2', '3', '4', '5', '6', '7', '8', '9'].map(num => (
            <button
              key={num}
              onClick={() => handleKeyClick(num)}
              className="pos-keypad-btn py-3 rounded-xl text-lg font-bold text-slate-100 font-mono active:scale-95 transition"
            >
              {num}
            </button>
          ))}

          {/* Yellow CLEAR button */}
          <button
            onClick={() => handleKeyClick('CLEAR')}
            className="pos-keypad-btn pos-btn-clear py-3 rounded-xl flex items-center justify-center text-xs font-bold active:scale-95 transition"
            title="Limpiar / Corregir dígito (o presione Backspace)"
          >
            <Delete className="w-4 h-4 mr-1" /> CORREGIR
          </button>

          {/* 0 Button */}
          <button
            onClick={() => handleKeyClick('0')}
            className="pos-keypad-btn py-3 rounded-xl text-lg font-bold text-slate-100 font-mono active:scale-95 transition"
          >
            0
          </button>

          {/* Red CANCEL button */}
          <button
            onClick={() => handleKeyClick('CANCEL')}
            className="pos-keypad-btn pos-btn-cancel py-3 rounded-xl flex items-center justify-center text-xs font-bold active:scale-95 transition"
            title="Cancelar operación (o presione Esc)"
          >
            <XCircle className="w-4 h-4 mr-1" /> ANULAR
          </button>

          {/* Full-width GREEN ACCEPT button */}
          <button
            onClick={() => handleKeyClick('ENTER')}
            className="col-span-3 pos-keypad-btn pos-btn-enter py-3.5 rounded-xl flex items-center justify-center text-sm font-extrabold tracking-wider active:scale-95 transition shadow-lg shadow-emerald-900/40 text-white"
            title="Aceptar monto o confirmar PIN (o presione Enter)"
          >
            <CheckCircle className="w-5 h-5 mr-2" /> ACEPTAR / ENTER
          </button>
        </div>

        {/* 5. BOTTOM EMV CHIP SLOT & CARD SELECTION QUICK BADGE */}
        <div className="w-full space-y-1.5">
          <div 
            onClick={handleChipClick}
            className="w-full bg-slate-900/90 border border-slate-700 hover:border-cyan-400 p-2.5 rounded-xl cursor-pointer flex items-center justify-between text-cyan-400 transition group"
            title="Haga clic para insertar tarjeta en ranura ISO-7816"
          >
            <div className="flex items-center gap-2">
              <div className="w-4 h-3 bg-amber-400 rounded-sm border border-amber-600 shadow-sm" />
              <div className="text-left">
                <span className="text-[11px] font-bold text-slate-200 group-hover:text-cyan-300">
                  RANURA INFERIOR CHIP EMV
                </span>
                <div className="text-[9px] text-slate-400">Lectura APDU ISO-7816</div>
              </div>
            </div>
            <span className="text-[9px] font-mono bg-cyan-500/20 text-cyan-300 px-2 py-0.5 rounded border border-cyan-500/30 font-bold">
              INSERTAR CHIP
            </span>
          </div>

          {/* Currently selected card in hand */}
          {selectedCard && (
            <div className="relative">
              <div 
                onClick={() => setShowCardMenu(!showCardMenu)}
                className="flex items-center justify-between px-3 py-1.5 bg-slate-950 hover:bg-slate-900 rounded-lg border border-slate-800 hover:border-slate-700 text-[10px] font-mono text-slate-400 cursor-pointer transition"
                title="Haga clic para cambiar de tarjeta"
              >
                <span className="flex items-center gap-1.5 truncate max-w-[260px]">
                  <span className="text-slate-500">Tarjeta:</span>
                  <span className="font-bold text-slate-200">{selectedCard.brand} ({selectedCard.type})</span>
                  <span className="text-cyan-400">**** {selectedCard.pan.slice(-4)}</span>
                </span>
                <span className="flex items-center gap-1 text-amber-400 font-bold">
                  <span>PIN: {selectedCard.pin}</span>
                  <ChevronDown className="w-3 h-3 text-slate-500" />
                </span>
              </div>

              {/* Quick Card Switcher Menu */}
              {showCardMenu && cards.length > 0 && (
                <div className="absolute bottom-full left-0 right-0 mb-1 bg-slate-900 border border-slate-700 rounded-xl shadow-2xl p-1.5 z-40 space-y-1">
                  <div className="text-[9px] font-bold text-slate-400 px-2 py-0.5 uppercase">
                    Seleccionar tarjeta en mano:
                  </div>
                  {cards.map(c => (
                    <div
                      key={c.id}
                      onClick={() => {
                        if (onSelectCard) onSelectCard(c);
                        setShowCardMenu(false);
                      }}
                      className={`px-2 py-1.5 rounded-lg text-[10px] font-mono cursor-pointer flex items-center justify-between transition ${
                        c.id === selectedCard.id ? 'bg-cyan-950 text-cyan-300 font-bold' : 'hover:bg-slate-800 text-slate-300'
                      }`}
                    >
                      <span>{c.brand} ({c.type}) **** {c.pan.slice(-4)}</span>
                      <span className="text-amber-400 font-bold">PIN: {c.pin}</span>
                    </div>
                  ))}
                </div>
              )}
            </div>
          )}
        </div>

        {/* Quick Keyboard Helper Footer */}
        <div className="text-[9px] text-slate-500 font-mono text-center flex items-center justify-center gap-2 pt-1 border-t border-slate-900 w-full">
          <span>⌨️ Atajos:</span>
          <kbd className="px-1 py-0.5 bg-slate-800 rounded text-slate-300">0-9</kbd>
          <kbd className="px-1 py-0.5 bg-slate-800 rounded text-slate-300">Enter</kbd>
          <kbd className="px-1 py-0.5 bg-slate-800 rounded text-slate-300">Esc</kbd>
          <kbd className="px-1 py-0.5 bg-slate-800 rounded text-slate-300">Backspace</kbd>
        </div>

      </div>
    </div>
  );
}
