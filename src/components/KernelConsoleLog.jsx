import React, { useState } from 'react';
import { Terminal, Cpu, Trash2, Filter } from 'lucide-react';

export default function KernelConsoleLog({ logs, onClear }) {
  const [filterCategory, setFilterCategory] = useState('ALL');

  const filteredLogs = logs.filter(log => {
    if (filterCategory === 'ALL') return true;
    return log.category === filterCategory;
  });

  const getCategoryColor = (cat) => {
    switch (cat) {
      case 'HAL_EMV': return 'text-amber-400 border-amber-500/30 bg-amber-950/40';
      case 'HAL_MSR': return 'text-orange-400 border-orange-500/30 bg-orange-950/40';
      case 'HAL_NFC': return 'text-emerald-400 border-emerald-500/30 bg-emerald-950/40';
      case 'SECURITY': return 'text-cyan-400 border-cyan-500/30 bg-cyan-950/40';
      case 'ISO8583': return 'text-purple-400 border-purple-500/30 bg-purple-950/40';
      case 'ROUTER': return 'text-blue-400 border-blue-500/30 bg-blue-950/40';
      case 'PRINTER': return 'text-slate-300 border-slate-700 bg-slate-800';
      default: return 'text-slate-400 border-slate-800 bg-slate-900';
    }
  };

  return (
    <div className="bg-slate-950 border border-slate-800 rounded-2xl p-4 shadow-2xl flex flex-col h-[400px]">
      {/* Console Header */}
      <div className="flex items-center justify-between border-b border-slate-800 pb-3 mb-3">
        <div className="flex items-center gap-2">
          <Terminal className="w-5 h-5 text-emerald-400" />
          <div>
            <h3 className="text-sm font-bold text-slate-100 font-mono">
              PayOS Kernel Terminal & Hardware Telemetry
            </h3>
            <span className="text-[10px] text-slate-500 font-mono">
              Registros en tiempo real de HAL Drivers, DUKPT HSM, tramas ISO-8583 y APDU
            </span>
          </div>
        </div>

        {/* Filters and Controls */}
        <div className="flex items-center gap-2">
          <div className="flex items-center gap-1 bg-slate-900 px-2 py-1 rounded-lg border border-slate-800 text-xs font-mono">
            <Filter className="w-3.5 h-3.5 text-slate-400" />
            <select
              value={filterCategory}
              onChange={(e) => setFilterCategory(e.target.value)}
              className="bg-transparent text-slate-300 border-none outline-none text-xs"
            >
              <option value="ALL">Todas las categorías</option>
              <option value="ROUTER">ROUTER (Flujo de Red)</option>
              <option value="ISO8583">ISO8583 (Tramas Financieras)</option>
              <option value="SECURITY">SECURITY (HSM & DUKPT)</option>
              <option value="HAL_EMV">HAL_EMV (Chip Reader)</option>
              <option value="HAL_NFC">HAL_NFC (Contactless/QR)</option>
              <option value="PRINTER">PRINTER (Térmica)</option>
            </select>
          </div>

          <button
            onClick={onClear}
            className="p-1.5 rounded-lg bg-slate-900 hover:bg-slate-800 text-slate-400 hover:text-rose-400 border border-slate-800 transition"
            title="Limpiar consola"
          >
            <Trash2 className="w-4 h-4" />
          </button>
        </div>
      </div>

      {/* Log Feed Console Box */}
      <div className="flex-1 overflow-y-auto space-y-2 pr-1 font-mono text-xs select-text">
        {filteredLogs.length === 0 ? (
          <div className="flex flex-col items-center justify-center h-full text-slate-600 text-xs">
            <Cpu className="w-8 h-8 mb-2 opacity-50" />
            <span>Esperando eventos de hardware POS...</span>
          </div>
        ) : (
          filteredLogs.map(entry => (
            <div
              key={entry.id}
              className="p-2 rounded-lg bg-slate-900/60 border border-slate-800/80 hover:border-slate-700 transition"
            >
              <div className="flex items-center justify-between text-[10px] text-slate-500 mb-1">
                <div className="flex items-center gap-2">
                  <span className="text-slate-400">{entry.time}</span>
                  <span className={`px-1.5 py-0.5 rounded text-[9px] font-bold border ${getCategoryColor(entry.category)}`}>
                    {entry.category}
                  </span>
                </div>
                <span className="text-[9px] text-slate-600">ID: {entry.id}</span>
              </div>

              <div className="text-slate-200 font-semibold">{entry.message}</div>

              {entry.details && (
                <div className="mt-1 p-2 rounded bg-slate-950 border border-slate-800/50 text-[10px] text-emerald-400 overflow-x-auto">
                  <pre>{JSON.stringify(entry.details, null, 2)}</pre>
                </div>
              )}
            </div>
          ))
        )}
      </div>
    </div>
  );
}
