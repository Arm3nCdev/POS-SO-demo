import React, { useEffect } from 'react';
import { 
  CreditCard, 
  QrCode, 
  Wifi, 
  ShieldCheck, 
  CheckCircle2, 
  XCircle, 
  RefreshCw, 
  Smartphone, 
  Hash, 
  CloudOff
} from 'lucide-react';
import QRCode from 'qrcode';

export default function POSScreenGUI({
  screenState, // 'IDLE', 'PAYMENT_SELECT', 'PIN_ENTRY', 'PROCESSING', 'SUCCESS', 'FAILED', 'QR_DISPLAY', 'SIGNATURE'
  amount,
  selectedCard,
  selectedMethod, // 'CHIP', 'SWIPE', 'NFC', 'QR'
  pinInput,
  txResult,
  qrData,
  merchant,
  isOnline,
  offlineCount = 0,
  onMethodSelect,
  onReset
}) {
  const [qrCanvasUrl, setQrCanvasUrl] = React.useState('');

  // Generate QR Canvas Data URL when QR state is active
  useEffect(() => {
    if (screenState === 'QR_DISPLAY' && qrData) {
      QRCode.toDataURL(qrData.payload, { width: 220, margin: 1, color: { dark: '#000000', light: '#ffffff' } })
        .then(url => setQrCanvasUrl(url))
        .catch(err => console.error(err));
    }
  }, [screenState, qrData]);

  return (
    <div className="w-full h-full bg-slate-950 text-white rounded-xl p-3.5 flex flex-col justify-between select-none relative overflow-hidden border border-slate-800 shadow-inner">
      
      {/* Top Status Bar of PayOS Embedded Kernel */}
      <div className="flex items-center justify-between text-xs text-slate-400 pb-2 border-b border-slate-800 font-mono">
        <div className="flex items-center gap-1.5">
          <span className="w-2 h-2 rounded-full bg-emerald-500 animate-pulse" />
          <span className="font-semibold text-slate-200">PayOS 4.2</span>
        </div>
        
        <div className="flex items-center gap-2">
          {offlineCount > 0 && (
            <div className="flex items-center gap-1 text-[9px] bg-amber-950 text-amber-300 px-1.5 py-0.5 rounded border border-amber-800 animate-pulse">
              <CloudOff className="w-3 h-3" />
              <span>{offlineCount} OFFLINE</span>
            </div>
          )}

          <div className="flex items-center gap-1 text-[10px] bg-slate-900 px-1.5 py-0.5 rounded border border-slate-800">
            <ShieldCheck className="w-3 h-3 text-cyan-400" />
            <span>DUKPT</span>
          </div>

          <div className="flex items-center gap-1">
            <Wifi className={`w-3.5 h-3.5 ${isOnline ? 'text-emerald-400' : 'text-amber-500 animate-pulse'}`} />
            <span className="text-[10px] font-bold">{isOnline ? '4G/WIFI' : 'OFFLINE'}</span>
          </div>
        </div>
      </div>

      {/* Main Screen Body Dynamic Content */}
      <div className="flex-1 flex flex-col justify-center items-center my-1 relative z-10 text-center">

        {/* 1. IDLE STATE: ENTER AMOUNT */}
        {screenState === 'IDLE' && (
          <div className="flex flex-col items-center justify-center w-full space-y-2.5">
            <span className="text-[11px] uppercase tracking-wider text-slate-400 font-semibold truncate max-w-[240px]">
              {merchant.name}
            </span>
            <div className="text-slate-400 text-xs font-mono">INGRESE MONTO DE VENTA</div>
            <div className="text-4xl font-extrabold tracking-tight text-cyan-400 font-mono bg-slate-900/90 px-6 py-2.5 rounded-2xl border border-cyan-500/30 glow-cyan w-full max-w-[260px]">
              {merchant.currencySymbol} {amount || '0.00'}
            </div>
            <p className="text-[11px] text-slate-400 animate-pulse">
              Presione [ENTER / ACEPTAR] para cobrar
            </p>
          </div>
        )}

        {/* 2. PAYMENT METHOD SELECTION */}
        {screenState === 'PAYMENT_SELECT' && (
          <div className="w-full flex flex-col items-center space-y-2">
            <div className="text-[10px] text-slate-400 font-mono uppercase tracking-wider">TOTAL A COBRAR</div>
            <div className="text-3xl font-extrabold text-white font-mono">
              {merchant.currencySymbol} {amount}
            </div>
            <div className="text-[10px] text-cyan-400 uppercase font-semibold tracking-wider">
              SELECCIONE O USE RANURA FÍSICA
            </div>

            <div className="grid grid-cols-2 gap-2 w-full mt-1">
              <button
                onClick={() => onMethodSelect('CHIP')}
                className="flex flex-col items-center justify-center p-2.5 rounded-xl bg-slate-900 border border-slate-700 hover:border-cyan-500 hover:bg-slate-800 transition active:scale-95 text-left"
              >
                <CreditCard className="w-5 h-5 text-cyan-400 mb-0.5" />
                <span className="text-xs font-bold">Tarjeta Chip</span>
                <span className="text-[9px] text-slate-400">Ranura ISO-7816</span>
              </button>

              <button
                onClick={() => onMethodSelect('SWIPE')}
                className="flex flex-col items-center justify-center p-2.5 rounded-xl bg-slate-900 border border-slate-700 hover:border-amber-500 hover:bg-slate-800 transition active:scale-95 text-left"
              >
                <CreditCard className="w-5 h-5 text-amber-400 mb-0.5" />
                <span className="text-xs font-bold">Deslizar Banda</span>
                <span className="text-[9px] text-slate-400">Cabezal MSR Track 2</span>
              </button>

              <button
                onClick={() => onMethodSelect('NFC')}
                className="flex flex-col items-center justify-center p-2.5 rounded-xl bg-slate-900 border border-slate-700 hover:border-emerald-500 hover:bg-slate-800 transition active:scale-95 text-left"
              >
                <Smartphone className="w-5 h-5 text-emerald-400 mb-0.5" />
                <span className="text-xs font-bold">Contactless / NFC</span>
                <span className="text-[9px] text-slate-400">Tarjetas / Relojes</span>
              </button>

              <button
                onClick={() => onMethodSelect('QR')}
                className="flex flex-col items-center justify-center p-2.5 rounded-xl bg-slate-900 border border-slate-700 hover:border-purple-500 hover:bg-slate-800 transition active:scale-95 text-left"
              >
                <QrCode className="w-5 h-5 text-purple-400 mb-0.5" />
                <span className="text-xs font-bold">Pago QR</span>
                <span className="text-[9px] text-purple-300">App Banco Directo</span>
              </button>
            </div>
          </div>
        )}

        {/* 3. PIN ENTRY STATE */}
        {screenState === 'PIN_ENTRY' && (
          <div className="flex flex-col items-center space-y-3 w-full">
            <div className="flex items-center gap-1.5 text-xs text-amber-400 font-semibold font-mono">
              <Hash className="w-4 h-4" />
              <span>INGRESE CLAVE / PIN SECRETO</span>
            </div>
            
            <div className="text-xs text-slate-300">
              Instrumento: <span className="font-bold text-white">{selectedCard?.brand} ({selectedCard?.type})</span>
            </div>

            {/* PIN Masked Bullets */}
            <div className="flex justify-center gap-3 my-2 bg-slate-900 p-3 rounded-xl border border-slate-800 w-full max-w-[220px]">
              {[0, 1, 2, 3].map(i => (
                <div
                  key={i}
                  className={`w-4 h-4 rounded-full border-2 transition-all ${
                    pinInput.length > i
                      ? 'bg-emerald-400 border-emerald-400 scale-110 shadow-lg shadow-emerald-500/50'
                      : 'border-slate-600 bg-transparent'
                  }`}
                />
              ))}
            </div>

            <div className="text-[10px] text-slate-400 font-mono">
              Presione [ENTER] en teclado al completar
            </div>
          </div>
        )}

        {/* 4. DYNAMIC QR DISPLAY STATE */}
        {screenState === 'QR_DISPLAY' && (
          <div className="flex flex-col items-center space-y-1.5 w-full">
            <div className="text-xs font-bold text-purple-400 uppercase tracking-wider flex items-center gap-1.5">
              <QrCode className="w-4 h-4" />
              <span>PAGO QR BANCO DIRECTO</span>
            </div>
            
            <div className="bg-white p-1.5 rounded-xl shadow-lg border border-purple-500/50">
              {qrCanvasUrl ? (
                <img src={qrCanvasUrl} alt="POS QR" className="w-32 h-32" />
              ) : (
                <div className="w-32 h-32 flex items-center justify-center text-slate-900 font-mono text-xs">
                  Generando QR...
                </div>
              )}
            </div>

            <div className="text-[11px] text-slate-200">
              Escanee en la pestaña <span className="font-bold text-purple-300">"APP BANCO (QR)"</span>
            </div>
            <div className="text-[9px] text-amber-300/90 font-mono bg-purple-950/60 px-2 py-0.5 rounded border border-purple-800">
              Directo a Servidor Banco (Sin Procesadora)
            </div>
          </div>
        )}

        {/* 5. PROCESSING STATE */}
        {screenState === 'PROCESSING' && (
          <div className="flex flex-col items-center space-y-3">
            <RefreshCw className="w-10 h-10 text-cyan-400 animate-spin" />
            <div className="text-sm font-bold text-white tracking-wide">PROCESANDO TRANSACCIÓN...</div>
            <div className="text-[11px] text-slate-400 font-mono">
              {selectedMethod === 'CREDITO' ? 'Consultando Procesadora y Banco Emisor...' : 'Validando con Red Bancaria Emisora...'}
            </div>
          </div>
        )}

        {/* 6. SUCCESS RESULT STATE */}
        {screenState === 'SUCCESS' && txResult && (
          <div className="flex flex-col items-center space-y-2 w-full animate-in fade-in zoom-in duration-300">
            <CheckCircle2 className="w-11 h-11 text-emerald-400" />
            <div className="text-base font-black text-emerald-400 uppercase tracking-wide">
              {txResult.message}
            </div>
            <div className="text-2xl font-bold font-mono text-white">
              {merchant.currencySymbol} {amount}
            </div>

            <div className="bg-slate-900/90 rounded-lg p-2 w-full border border-slate-800 text-left text-[10px] font-mono space-y-0.5">
              <div className="flex justify-between text-slate-400">
                <span>CÓDIGO AUTORIZACIÓN:</span>
                <span className="font-bold text-emerald-400">{txResult.authCode}</span>
              </div>
              <div className="flex justify-between text-slate-400">
                <span>BANCO EMISOR:</span>
                <span className="text-slate-200 font-bold">{txResult.bankName}</span>
              </div>
              <div className="flex justify-between text-slate-400">
                <span>RUTA RED:</span>
                <span className="text-cyan-400 truncate max-w-[150px]">{txResult.routingPath}</span>
              </div>
            </div>

            <div className="text-[10px] text-slate-400 pt-0.5">
              Presione <kbd className="px-1 py-0.5 bg-slate-800 rounded text-slate-300 font-mono font-bold">ENTER</kbd> para nueva venta
            </div>
          </div>
        )}

        {/* 7. FAILED RESULT STATE */}
        {screenState === 'FAILED' && txResult && (
          <div className="flex flex-col items-center space-y-2 w-full animate-in fade-in zoom-in duration-300">
            <XCircle className="w-11 h-11 text-rose-500" />
            <div className="text-sm font-extrabold text-rose-400 uppercase tracking-wide">
              {txResult.message}
            </div>
            
            <p className="text-[11px] text-slate-300 text-center bg-rose-950/40 p-2 rounded-lg border border-rose-800/50 max-w-[260px]">
              {txResult.description}
            </p>

            <div className="text-[10px] font-mono text-slate-400">
              CÓDIGO ERROR ISO: <span className="font-bold text-rose-400">{txResult.responseCode}</span>
            </div>

            <button
              onClick={onReset}
              className="mt-1 text-xs bg-slate-800 hover:bg-slate-700 px-4 py-1.5 rounded-lg border border-slate-600 text-slate-200 transition active:scale-95 font-bold"
            >
              Reintentar
            </button>
          </div>
        )}

      </div>

      {/* Bottom Display Footer */}
      <div className="text-[10px] text-slate-500 pt-1.5 border-t border-slate-900 flex justify-between font-mono">
        <span>TID: {merchant.terminalId}</span>
        <span>MID: {merchant.merchantId}</span>
      </div>
    </div>
  );
}
