import React, { useState } from 'react';
import { 
  Sliders, 
  CreditCard, 
  Landmark, 
  Building2, 
  Wifi, 
  WifiOff, 
  Edit3, 
  Save, 
  KeyRound
} from 'lucide-react';
import { BANKS } from '../constants/posData';

export default function BankProcessorConfig({
  cards,
  selectedCard,
  processors,
  isOnline,
  latencyMs,
  onSelectCard,
  onUpdateCard,
  onToggleOnline,
  onChangeLatency,
  onToggleProcessor
}) {
  const [editingCardId, setEditingCardId] = useState(null);
  const [editLimit, setEditLimit] = useState('');
  const [editBalance, setEditBalance] = useState('');
  const [editPin, setEditPin] = useState('');

  const startEdit = (card) => {
    setEditingCardId(card.id);
    setEditLimit(card.creditLimit ? card.creditLimit.toString() : '');
    setEditBalance(card.accountBalance ? card.accountBalance.toString() : '');
    setEditPin(card.pin || '1234');
  };

  const saveEdit = (card) => {
    if (onUpdateCard) {
      onUpdateCard(card.id, {
        creditLimit: editLimit ? parseFloat(editLimit) : card.creditLimit,
        accountBalance: editBalance ? parseFloat(editBalance) : card.accountBalance,
        pin: editPin || card.pin
      });
    }
    setEditingCardId(null);
  };

  return (
    <div className="bg-slate-900/90 border border-slate-800 rounded-2xl p-5 shadow-2xl text-white space-y-6">
      
      {/* Header and Network Telemetry Controls */}
      <div className="flex flex-col md:flex-row items-start md:items-center justify-between border-b border-slate-800 pb-4 gap-4">
        <div className="flex items-center gap-2 text-cyan-400">
          <Sliders className="w-5 h-5" />
          <div>
            <h3 className="text-base font-bold text-slate-100 font-mono">
              Configuración de Tarjetas, Bancos Emisores & Procesadoras
            </h3>
            <p className="text-xs text-slate-400">
              Modifique saldos, cupos de crédito, PINs y simule caídas de red o de procesadoras en vivo
            </p>
          </div>
        </div>
        
        {/* Connection & Latency Quick Toggles */}
        <div className="flex items-center gap-3 w-full md:w-auto">
          <div className="flex items-center gap-1.5 bg-slate-950 px-2.5 py-1.5 rounded-xl border border-slate-800 text-xs font-mono">
            <span className="text-slate-400">LATENCIA:</span>
            <select
              value={latencyMs}
              onChange={(e) => onChangeLatency(Number(e.target.value))}
              className="bg-transparent text-cyan-400 font-bold outline-none cursor-pointer"
            >
              <option value={80} className="bg-slate-900">80ms (Fibra 5G)</option>
              <option value={300} className="bg-slate-900">300ms (Estándar POS)</option>
              <option value={1500} className="bg-slate-900">1500ms (Red Móvil 3G)</option>
            </select>
          </div>

          <button
            onClick={onToggleOnline}
            className={`flex items-center gap-1.5 px-3 py-1.5 rounded-xl text-xs font-bold font-mono transition border active:scale-95 shadow-md ${
              isOnline
                ? 'bg-emerald-950/80 text-emerald-300 border-emerald-500/50 hover:bg-emerald-900'
                : 'bg-rose-950/80 text-rose-300 border-rose-500/50 hover:bg-rose-900 animate-pulse'
            }`}
          >
            {isOnline ? <Wifi className="w-4 h-4" /> : <WifiOff className="w-4 h-4" />}
            <span>{isOnline ? 'CONEXIÓN ONLINE' : 'MODO OFFLINE'}</span>
          </button>
        </div>
      </div>

      {/* 1. CARDS MATRIX & LIVE BALANCES */}
      <div>
        <div className="flex items-center justify-between text-xs font-bold text-slate-300 uppercase tracking-wider mb-3">
          <span className="flex items-center gap-1.5 text-amber-400 font-mono">
            <CreditCard className="w-4 h-4" /> TARJETAS Y DISPOSITIVOS EMULADOS (HARDWARE EMV / MSR / NFC)
          </span>
          <span className="text-[10px] text-slate-500 font-normal">Haga clic en una tarjeta para cargarla en el POS</span>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-3">
          {cards.map(card => {
            const isSelected = selectedCard?.id === card.id;
            const isEditing = editingCardId === card.id;
            const availableCredit = card.creditLimit ? (card.creditLimit - card.creditUsed) : 0;

            return (
              <div
                key={card.id}
                className={`p-3.5 rounded-2xl border transition relative flex flex-col justify-between ${
                  isSelected
                    ? 'bg-slate-950 border-cyan-400 ring-2 ring-cyan-500/30 shadow-xl'
                    : 'bg-slate-950/70 border-slate-800 hover:border-slate-700'
                }`}
              >
                <div>
                  {/* Card Header */}
                  <div className="flex justify-between items-start mb-2">
                    <span className={`text-[10px] font-bold px-2 py-0.5 rounded border font-mono ${
                      card.type === 'CREDITO' ? 'bg-purple-950 text-purple-300 border-purple-800' : 'bg-emerald-950 text-emerald-300 border-emerald-800'
                    }`}>
                      {card.type}
                    </span>
                    
                    <div className="flex items-center gap-2">
                      <span className="text-xs font-bold text-slate-200">{card.brand}</span>
                      <button
                        onClick={(e) => {
                          e.stopPropagation();
                          if (isEditing) saveEdit(card);
                          else startEdit(card);
                        }}
                        className="p-1 rounded bg-slate-900 hover:bg-slate-800 text-slate-400 hover:text-cyan-400 border border-slate-800 transition"
                        title={isEditing ? 'Guardar cambios' : 'Editar saldo / PIN para pruebas'}
                      >
                        {isEditing ? <Save className="w-3.5 h-3.5 text-emerald-400" /> : <Edit3 className="w-3.5 h-3.5" />}
                      </button>
                    </div>
                  </div>

                  {/* Card Number & Holder */}
                  <div 
                    onClick={() => onSelectCard(card)}
                    className="cursor-pointer"
                  >
                    <div className="text-sm font-mono font-bold text-white tracking-wider mb-0.5 flex items-center justify-between">
                      <span>{card.pan}</span>
                      {isSelected && (
                        <span className="text-[9px] bg-cyan-500/20 text-cyan-300 px-1.5 py-0.5 rounded font-mono border border-cyan-500/40 font-bold">
                          CARGADA EN POS
                        </span>
                      )}
                    </div>
                    <div className="text-[11px] text-slate-400 truncate mb-2">
                      {card.cardholder}
                    </div>
                  </div>
                </div>

                {/* Balances, Limits & PIN */}
                <div className="border-t border-slate-800/80 pt-2 text-[10px] font-mono space-y-1.5 bg-slate-900/60 p-2.5 rounded-xl">
                  <div className="flex justify-between text-slate-400">
                    <span>BANCO EMISOR:</span>
                    <span className="text-slate-200 font-bold">{card.bankName}</span>
                  </div>

                  {/* PIN Display/Edit */}
                  <div className="flex justify-between items-center text-slate-400">
                    <span className="flex items-center gap-1">
                      <KeyRound className="w-3 h-3 text-amber-400" /> PIN VALIDACIÓN:
                    </span>
                    {isEditing ? (
                      <input
                        type="text"
                        maxLength={4}
                        value={editPin}
                        onChange={(e) => setEditPin(e.target.value)}
                        className="w-16 bg-slate-950 border border-amber-500 rounded px-1 text-center font-bold text-amber-400 text-xs"
                      />
                    ) : (
                      <span className="text-amber-400 font-bold text-xs">{card.pin}</span>
                    )}
                  </div>

                  {/* Credit or Debit Balances */}
                  {card.type === 'CREDITO' ? (
                    <div className="space-y-1">
                      <div className="flex justify-between text-slate-400">
                        <span>LÍNEA DE CRÉDITO:</span>
                        {isEditing ? (
                          <input
                            type="number"
                            value={editLimit}
                            onChange={(e) => setEditLimit(e.target.value)}
                            className="w-20 bg-slate-950 border border-purple-500 rounded px-1 text-right font-bold text-purple-300 text-xs"
                          />
                        ) : (
                          <span className="text-slate-300 font-bold">${card.creditLimit.toFixed(2)}</span>
                        )}
                      </div>
                      <div className="flex justify-between text-slate-400">
                        <span>CUPO DISPONIBLE:</span>
                        <span className={`font-bold ${availableCredit < 300 ? 'text-rose-400' : 'text-emerald-400'}`}>
                          ${availableCredit.toFixed(2)}
                        </span>
                      </div>
                    </div>
                  ) : (
                    <div className="flex justify-between items-center text-slate-400">
                      <span>SALDO EN CUENTA:</span>
                      {isEditing ? (
                        <input
                          type="number"
                          value={editBalance}
                          onChange={(e) => setEditBalance(e.target.value)}
                          className="w-24 bg-slate-950 border border-cyan-500 rounded px-1 text-right font-bold text-cyan-300 text-xs"
                        />
                      ) : (
                        <span className={`font-bold text-xs ${card.accountBalance < 500 ? 'text-rose-400' : 'text-cyan-400'}`}>
                          ${card.accountBalance?.toFixed(2)}
                        </span>
                      )}
                    </div>
                  )}

                  <button
                    onClick={() => onSelectCard(card)}
                    className="w-full mt-1 py-1 rounded bg-slate-800 hover:bg-slate-700 text-slate-200 text-[10px] font-bold font-mono transition"
                  >
                    {isSelected ? '✓ Tarjeta Seleccionada' : 'Seleccionar para Cobro'}
                  </button>
                </div>
              </div>
            );
          })}
        </div>
      </div>

      {/* 2. PROCESSORS & BANKING SWITCHES */}
      <div className="grid grid-cols-1 md:grid-cols-2 gap-4 pt-2">

        {/* Processors */}
        <div className="bg-slate-950 p-4 rounded-xl border border-slate-800">
          <div className="text-xs font-bold text-purple-400 mb-2.5 flex items-center justify-between font-mono">
            <span className="flex items-center gap-1.5">
              <Building2 className="w-4 h-4" /> PROCESADORAS (REDES DE CRÉDITO)
            </span>
            <span className="text-[10px] text-slate-500 font-normal">Soporta Conmutación / Failover</span>
          </div>

          <div className="space-y-2">
            {processors.map(proc => (
              <div key={proc.id} className="flex items-center justify-between text-xs font-mono bg-slate-900/80 p-2.5 rounded-xl border border-slate-800">
                <div>
                  <div className="font-bold text-slate-200">{proc.name}</div>
                  <div className="text-[10px] text-slate-500">{proc.protocol} • Latencia: {proc.speed}</div>
                </div>

                <button
                  onClick={() => onToggleProcessor(proc.id)}
                  className={`px-2.5 py-1 rounded-lg text-[10px] font-bold border transition ${
                    proc.active 
                      ? 'bg-purple-950 text-purple-300 border-purple-800 hover:bg-purple-900' 
                      : 'bg-slate-800 text-slate-500 border-slate-700'
                  }`}
                >
                  {proc.active ? 'ACTIVA' : 'INACTIVA'}
                </button>
              </div>
            ))}
          </div>
        </div>

        {/* Bank Network Endpoints */}
        <div className="bg-slate-950 p-4 rounded-xl border border-slate-800">
          <div className="text-xs font-bold text-amber-400 mb-2.5 flex items-center justify-between font-mono">
            <span className="flex items-center gap-1.5">
              <Landmark className="w-4 h-4" /> REDES BANCARIAS EMISORAS DIRECTAS
            </span>
            <span className="text-[10px] text-slate-500 font-normal">Core Bancario & Switch</span>
          </div>

          <div className="space-y-2">
            {BANKS.map(bank => (
              <div key={bank.id} className="flex items-center justify-between text-xs font-mono bg-slate-900/80 p-2.5 rounded-xl border border-slate-800">
                <div className="flex items-center gap-2.5">
                  <div className="w-3 h-3 rounded-full shadow" style={{ backgroundColor: bank.color }} />
                  <div>
                    <div className="font-bold text-slate-200">{bank.name}</div>
                    <div className="text-[10px] text-slate-500">{bank.code} • {bank.apiEndpoint}</div>
                  </div>
                </div>

                <span className="text-[10px] text-emerald-400 font-bold bg-emerald-950/60 px-2 py-0.5 rounded border border-emerald-800/60 font-mono">
                  ONLINE API
                </span>
              </div>
            ))}
          </div>
        </div>

      </div>

    </div>
  );
}
