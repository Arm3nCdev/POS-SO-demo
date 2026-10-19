import React, { useState } from 'react';
import { 
  Smartphone, 
  QrCode, 
  ShieldCheck, 
  Landmark,
  Bell,
  Send,
  Zap
} from 'lucide-react';
import { BANKS } from '../constants/posData';
import { posAudio } from '../services/audioService';

export default function BankAppSimulator({ 
  qrData, 
  onConfirmQRPayment, 
  isProcessingQR,
  cards = []
}) {
  const [selectedBankId, setSelectedBankId] = useState('santander');
  const [scanned, setScanned] = useState(false);
  const [notification, setNotification] = useState(null);

  // Find corresponding bank and test account balance
  const activeBank = BANKS.find(b => b.id === selectedBankId) || BANKS[0];
  
  // Find card linked to this bank if any
  const linkedCard = cards.find(c => c.bankId === selectedBankId && c.type === 'DEBITO') || cards[2] || {
    accountBalance: 12500.00,
    cardholder: 'ANDRES P. SILVA'
  };

  const handleScanAndPay = () => {
    setScanned(true);
    posAudio.playNfcTap();

    setTimeout(() => {
      onConfirmQRPayment();
      setScanned(false);
      
      // Trigger mobile app push notification
      setNotification({
        title: `${activeBank.name} Notificación`,
        text: `Pago QR aprobado por $${qrData.amount.toFixed(2)} en SUPERMERCADO CENTRAL POS. Saldo restante: $${((linkedCard.accountBalance || 12500) - qrData.amount).toFixed(2)}`,
        time: 'Ahora'
      });
      setTimeout(() => setNotification(null), 6000);
    }, 1200);
  };

  return (
    <div className="bg-slate-900/90 border border-slate-800 rounded-2xl p-5 shadow-2xl text-white space-y-6">
      
      {/* Header */}
      <div className="flex flex-col sm:flex-row items-start sm:items-center justify-between border-b border-slate-800 pb-3 gap-2">
        <div className="flex items-center gap-2 text-purple-400">
          <Smartphone className="w-5 h-5" />
          <div>
            <h3 className="text-base font-bold text-slate-100 font-mono">
              Simulador de Smartphone & App Móvil Bancaria
            </h3>
            <p className="text-xs text-slate-400">
              Emula la lectura del código QR del POS y la validación directa en el backend del banco emisor
            </p>
          </div>
        </div>
        <span className="text-[10px] font-mono bg-purple-950 text-purple-300 px-2.5 py-1 rounded-full border border-purple-800 font-bold">
          CONEXIÓN DIRECTA APP ➔ BANCO (SIN PROCESADORA)
        </span>
      </div>

      <div className="flex flex-col lg:flex-row items-center lg:items-start justify-center gap-8">

        {/* Smartphone Hardware Shell */}
        <div className="w-72 bg-slate-950 rounded-[38px] border-4 border-slate-800 p-3.5 shadow-2xl relative flex flex-col justify-between h-[480px] overflow-hidden flex-shrink-0">
          
          {/* Phone Speaker Notch */}
          <div className="w-24 h-3.5 bg-slate-900 rounded-full mx-auto mb-2 flex justify-center items-center shadow-inner">
            <div className="w-2.5 h-2.5 rounded-full bg-slate-800 mr-2" />
            <div className="w-1.5 h-1.5 rounded-full bg-cyan-900" />
          </div>

          {/* In-app Push Notification Banner */}
          {notification && (
            <div className="absolute top-8 left-3 right-3 bg-slate-900/95 border border-purple-500 rounded-xl p-2.5 text-xs z-50 shadow-2xl animate-in slide-in-from-top-4 duration-300">
              <div className="flex items-center gap-1.5 text-purple-400 font-bold text-[10px] mb-0.5">
                <Bell className="w-3 h-3 text-purple-400 animate-bounce" />
                <span>{notification.title}</span>
                <span className="text-slate-500 ml-auto">{notification.time}</span>
              </div>
              <p className="text-[10px] text-slate-200 leading-tight">
                {notification.text}
              </p>
            </div>
          )}

          {/* App Header & Bank Selector */}
          <div 
            className="rounded-2xl p-3 shadow-md mb-2 text-white transition-all"
            style={{ background: `linear-gradient(135deg, ${activeBank.color} 0%, #111827 100%)` }}
          >
            <div className="flex justify-between items-center text-[10px] opacity-90 font-mono mb-1">
              <span className="font-bold flex items-center gap-1">
                <Landmark className="w-3 h-3" /> {activeBank.name.slice(0, 16)}
              </span>
              <span className="bg-black/30 px-1.5 py-0.5 rounded text-[9px]">ONLINE</span>
            </div>
            <div className="text-xs font-bold">{linkedCard.cardholder}</div>
            <div className="text-[11px] font-mono opacity-90 flex justify-between items-center mt-1">
              <span>Saldo disponible:</span>
              <span className="font-bold text-white text-xs">${(linkedCard.accountBalance || 12500).toFixed(2)}</span>
            </div>
          </div>

          {/* Quick Bank App Switcher */}
          <div className="flex justify-between gap-1 mb-2">
            {BANKS.map(b => (
              <button
                key={b.id}
                onClick={() => setSelectedBankId(b.id)}
                className={`flex-1 py-1 rounded text-[9px] font-mono font-bold transition border ${
                  selectedBankId === b.id 
                    ? 'bg-slate-800 text-white border-purple-500 shadow' 
                    : 'bg-slate-950 text-slate-500 border-slate-800'
                }`}
              >
                {b.id.toUpperCase()}
              </button>
            ))}
          </div>

          {/* App Main Body: QR Scanner & Confirmation Container */}
          <div className="flex-1 bg-slate-900 rounded-2xl p-3 flex flex-col items-center justify-center text-center space-y-2.5 border border-slate-800 relative">
            {!qrData ? (
              <div className="text-slate-500 text-xs flex flex-col items-center space-y-2 p-2">
                <div className="w-16 h-16 rounded-2xl bg-slate-950 border border-slate-800 flex items-center justify-center text-slate-600">
                  <QrCode className="w-8 h-8 opacity-40 animate-pulse" />
                </div>
                <div className="font-bold text-slate-400">Escáner QR Bancario en Espera</div>
                <p className="text-[10px] text-slate-500 leading-tight">
                  En la pantalla del POS presione <strong>[ENTER]</strong> y seleccione <strong>"Pago QR"</strong> para proyectar el código dinámico.
                </p>
              </div>
            ) : (
              <div className="flex flex-col items-center space-y-2 w-full animate-in fade-in duration-300">
                <div className="text-[10px] text-emerald-400 font-bold uppercase tracking-wider flex items-center gap-1 font-mono">
                  <span className="w-2 h-2 rounded-full bg-emerald-400 animate-ping" />
                  <span>¡CÓDIGO QR CAPTURADO!</span>
                </div>
                
                <div className="bg-slate-950 p-2 rounded-xl border border-slate-800 w-full text-left font-mono space-y-0.5 text-[10px]">
                  <div className="flex justify-between text-slate-400">
                    <span>Comercio:</span>
                    <span className="text-white font-bold truncate max-w-[120px]">Supermercado POS</span>
                  </div>
                  <div className="flex justify-between text-slate-400">
                    <span>Identificador:</span>
                    <span className="text-cyan-400">{qrData.txId}</span>
                  </div>
                  <div className="flex justify-between text-slate-400 pt-1 border-t border-slate-800/80">
                    <span>Monto a debitar:</span>
                    <span className="text-emerald-400 font-bold text-sm">${qrData.amount.toFixed(2)}</span>
                  </div>
                </div>

                <div className="text-[9px] text-slate-400 font-mono">
                  El débito se autorizará directamente en su cuenta de {activeBank.name}.
                </div>

                <button
                  onClick={handleScanAndPay}
                  disabled={isProcessingQR || scanned}
                  className="w-full bg-gradient-to-r from-emerald-600 to-emerald-500 hover:from-emerald-500 hover:to-emerald-400 disabled:opacity-50 text-white font-extrabold text-xs py-2.5 rounded-xl shadow-lg shadow-emerald-900/50 transition active:scale-95 flex items-center justify-center gap-1.5 font-mono"
                >
                  {scanned || isProcessingQR ? (
                    <span className="flex items-center gap-1.5">
                      <Zap className="w-4 h-4 animate-spin text-amber-300" /> Validando con Servidor...
                    </span>
                  ) : (
                    <>
                      <Send className="w-3.5 h-3.5" /> PAGAR DESDE APP BANCO
                    </>
                  )}
                </button>
              </div>
            )}
          </div>

          {/* Phone Bottom Gesture Bar */}
          <div className="w-24 h-1 bg-slate-700 rounded-full mx-auto mt-2" />
        </div>

        {/* Detailed Explanation Panel */}
        <div className="flex-1 space-y-4 text-xs text-slate-300 max-w-lg">
          <div className="bg-slate-950 p-5 rounded-2xl border border-slate-800 space-y-3 shadow-lg">
            <h4 className="font-bold text-purple-400 flex items-center gap-1.5 text-sm font-mono">
              <ShieldCheck className="w-5 h-5 text-purple-400" />
              ¿Por qué el Pago QR omite a la procesadora de tarjetas?
            </h4>
            
            <p className="text-slate-300 leading-relaxed text-[11px]">
              En la arquitectura moderna de pagos QR (como CoDi, PIX o Redes de Transferencia Inmediata), el POS genera un código que representa una <strong className="text-white">solicitud de cobro entre cuentas bancarias directas</strong>.
            </p>

            <div className="space-y-2 border-t border-slate-800 pt-2 text-[11px]">
              <div className="flex items-start gap-2">
                <span className="w-4 h-4 rounded-full bg-purple-950 text-purple-300 border border-purple-800 flex items-center justify-center font-bold text-[9px] flex-shrink-0 mt-0.5">1</span>
                <div>
                  <strong className="text-white">Generación EMVCo en POS:</strong> El POS proyecta el payload dinámico con el Merchant ID y el monto exacto.
                </div>
              </div>

              <div className="flex items-start gap-2">
                <span className="w-4 h-4 rounded-full bg-purple-950 text-purple-300 border border-purple-800 flex items-center justify-center font-bold text-[9px] flex-shrink-0 mt-0.5">2</span>
                <div>
                  <strong className="text-white">Escaneo en App Bancaria:</strong> La cámara del smartphone captura la solicitud y se conecta directamente mediante HTTPS al servidor del banco emisor.
                </div>
              </div>

              <div className="flex items-start gap-2">
                <span className="w-4 h-4 rounded-full bg-purple-950 text-purple-300 border border-purple-800 flex items-center justify-center font-bold text-[9px] flex-shrink-0 mt-0.5">3</span>
                <div>
                  <strong className="text-amber-300">Validación de Saldo Directa:</strong> El banco emisor valida y debita inmediatamente los fondos de la cuenta del cliente sin pasar por Fiserv, Transbank ni VisaNet.
                </div>
              </div>

              <div className="flex items-start gap-2">
                <span className="w-4 h-4 rounded-full bg-purple-950 text-purple-300 border border-purple-800 flex items-center justify-center font-bold text-[9px] flex-shrink-0 mt-0.5">4</span>
                <div>
                  <strong className="text-emerald-400">Notificación al POS:</strong> El switch emite un Webhook en tiempo real al terminal POS, aprobando la venta y detonando la impresión térmica de recibos.
                </div>
              </div>
            </div>
          </div>
        </div>

      </div>
    </div>
  );
}
