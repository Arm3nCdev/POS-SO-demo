import React, { useState } from 'react';
import { 
  History, 
  RotateCcw, 
  Layers, 
  CheckCircle2, 
  XCircle, 
  Eye, 
  FileText, 
  Cpu, 
  CloudOff, 
  RefreshCw,
  Search
} from 'lucide-react';

export default function TransactionAuditHistory({
  transactions,
  offlineQueue,
  batchNumber,
  isOnline,
  onVoidTransaction,
  onSyncOfflineQueue,
  onExecuteSettlement
}) {
  const [selectedTx, setSelectedTx] = useState(null);
  const [searchFilter, setSearchFilter] = useState('');
  const [isSettling, setIsSettling] = useState(false);
  const [isSyncing, setIsSyncing] = useState(false);

  const filteredTxs = transactions.filter(t => {
    if (!searchFilter) return true;
    const term = searchFilter.toLowerCase();
    return (
      t.id.toLowerCase().includes(term) ||
      t.stan.includes(term) ||
      (t.authCode && t.authCode.includes(term)) ||
      (t.card?.cardholder && t.card.cardholder.toLowerCase().includes(term)) ||
      t.type.toLowerCase().includes(term)
    );
  });

  const handleSyncClick = async () => {
    setIsSyncing(true);
    await onSyncOfflineQueue();
    setIsSyncing(false);
  };

  const handleSettlementClick = async () => {
    setIsSettling(true);
    await onExecuteSettlement();
    setIsSettling(false);
  };

  return (
    <div className="bg-slate-900/90 border border-slate-800 rounded-2xl p-5 shadow-2xl text-white space-y-6">
      
      {/* Top Header & Batch Info */}
      <div className="flex flex-col md:flex-row items-start md:items-center justify-between border-b border-slate-800 pb-4 gap-4">
        <div>
          <div className="flex items-center gap-2 text-cyan-400">
            <History className="w-5 h-5" />
            <h3 className="text-base font-bold text-slate-100 font-mono">
              Auditoría de Transacciones, ISO-8583 & Cierre de Lote
            </h3>
          </div>
          <p className="text-xs text-slate-400">
            Registro transaccional inmutable del Kernel POS, tramado financiero y reversas (MTI 0400)
          </p>
        </div>

        {/* Batch & Settlement Action Controls */}
        <div className="flex items-center gap-2 w-full md:w-auto">
          <div className="bg-slate-950 px-3 py-1.5 rounded-xl border border-slate-800 text-xs font-mono">
            <span className="text-slate-500">LOTE ACTIVO: </span>
            <span className="font-bold text-cyan-400">#{batchNumber.toString().padStart(4, '0')}</span>
          </div>

          <button
            onClick={handleSettlementClick}
            disabled={isSettling || transactions.length === 0}
            className="flex-1 md:flex-none flex items-center justify-center gap-1.5 bg-gradient-to-r from-amber-600 to-amber-500 hover:from-amber-500 hover:to-amber-400 disabled:opacity-50 text-slate-950 font-extrabold text-xs px-3.5 py-1.5 rounded-xl transition shadow-lg shadow-amber-900/30 active:scale-95"
            title="Realizar Cierre de Lote (Batch Settlement) e imprimir reporte"
          >
            <Layers className="w-4 h-4" />
            <span>{isSettling ? 'Liquidando...' : 'Cierre de Lote'}</span>
          </button>
        </div>
      </div>

      {/* Offline Store & Forward Queue Alert Banner */}
      {offlineQueue.length > 0 && (
        <div className="bg-amber-950/40 border border-amber-500/40 rounded-xl p-3.5 flex flex-col sm:flex-row items-start sm:items-center justify-between gap-3 text-xs">
          <div className="flex items-center gap-2.5 text-amber-300">
            <CloudOff className="w-5 h-5 text-amber-400 animate-pulse flex-shrink-0" />
            <div>
              <span className="font-bold">{offlineQueue.length} transacciones en Cola Offline (Store & Forward)</span>
              <p className="text-[11px] text-amber-200/80">
                Guardadas localmente debido a caída de red. Listas para sincronizar con la procesadora.
              </p>
            </div>
          </div>

          <button
            onClick={handleSyncClick}
            disabled={!isOnline || isSyncing}
            className={`px-3 py-1.5 rounded-lg font-bold font-mono text-xs flex items-center gap-1.5 transition ${
              isOnline 
                ? 'bg-amber-500 text-slate-950 hover:bg-amber-400 active:scale-95 shadow-lg shadow-amber-500/20' 
                : 'bg-slate-800 text-slate-500 cursor-not-allowed border border-slate-700'
            }`}
          >
            <RefreshCw className={`w-3.5 h-3.5 ${isSyncing ? 'animate-spin' : ''}`} />
            <span>{isOnline ? 'Sincronizar Lote' : 'Requiere Internet'}</span>
          </button>
        </div>
      )}

      {/* Search Filter & Summary Stats */}
      <div className="flex flex-col sm:flex-row items-stretch sm:items-center justify-between gap-3">
        <div className="relative flex-1 max-w-sm">
          <Search className="w-4 h-4 text-slate-500 absolute left-3 top-2.5" />
          <input
            type="text"
            placeholder="Buscar por TxID, STAN, Titular o Código..."
            value={searchFilter}
            onChange={(e) => setSearchFilter(e.target.value)}
            className="w-full bg-slate-950 border border-slate-800 rounded-xl pl-9 pr-3 py-1.5 text-xs text-slate-200 placeholder-slate-500 outline-none focus:border-cyan-500 font-mono transition"
          />
        </div>

        <div className="flex items-center gap-2 text-xs font-mono">
          <span className="bg-slate-950 px-2.5 py-1 rounded-lg border border-slate-800 text-slate-400">
            Total: <strong className="text-white">{transactions.length}</strong>
          </span>
          <span className="bg-emerald-950/60 text-emerald-400 px-2.5 py-1 rounded-lg border border-emerald-800/60">
            Aprobadas: <strong>{transactions.filter(t => t.success && !t.isVoided).length}</strong>
          </span>
          <span className="bg-rose-950/60 text-rose-400 px-2.5 py-1 rounded-lg border border-rose-800/60">
            Anuladas: <strong>{transactions.filter(t => t.isVoided).length}</strong>
          </span>
        </div>
      </div>

      {/* Transaction Table */}
      <div className="overflow-x-auto border border-slate-800 rounded-xl bg-slate-950">
        <table className="w-full text-left text-xs font-mono">
          <thead className="bg-slate-900/90 text-slate-400 uppercase text-[10px] border-b border-slate-800">
            <tr>
              <th className="py-2.5 px-3">TxID / STAN</th>
              <th className="py-2.5 px-3">Hora</th>
              <th className="py-2.5 px-3">Instrumento / Tarjeta</th>
              <th className="py-2.5 px-3">Monto</th>
              <th className="py-2.5 px-3">Estado / Código</th>
              <th className="py-2.5 px-3">Ruta Enrutada</th>
              <th className="py-2.5 px-3 text-right">Acciones</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-800/60">
            {filteredTxs.length === 0 ? (
              <tr>
                <td colSpan="7" className="py-8 text-center text-slate-500">
                  No hay transacciones registradas en este lote. Realice un cobro en el POS para comenzar.
                </td>
              </tr>
            ) : (
              filteredTxs.map((tx) => (
                <tr 
                  key={tx.id} 
                  className={`hover:bg-slate-900/40 transition ${
                    tx.isVoided ? 'opacity-60 bg-rose-950/10' : ''
                  }`}
                >
                  <td className="py-2.5 px-3">
                    <div className="font-bold text-slate-200">{tx.id}</div>
                    <div className="text-[10px] text-slate-500">STAN: {tx.stan}</div>
                  </td>
                  <td className="py-2.5 px-3 text-slate-400 text-[11px]">
                    {new Date(tx.timestamp).toLocaleTimeString('es-ES', { hour12: false })}
                  </td>
                  <td className="py-2.5 px-3">
                    <div className="flex items-center gap-1.5">
                      <span className={`text-[9px] px-1.5 py-0.2 rounded font-bold border ${
                        tx.type === 'CREDITO' ? 'bg-purple-950 text-purple-300 border-purple-800' :
                        tx.type === 'DEBITO' ? 'bg-emerald-950 text-emerald-300 border-emerald-800' :
                        'bg-amber-950 text-amber-300 border-amber-800'
                      }`}>
                        {tx.type}
                      </span>
                      <span className="font-bold text-slate-300">{tx.card?.brand || 'QR'}</span>
                    </div>
                    <div className="text-[10px] text-slate-500 truncate max-w-[130px]">
                      {tx.card?.cardholder || 'CLIENTE DIRECTO'}
                    </div>
                  </td>
                  <td className="py-2.5 px-3 font-bold text-white text-sm">
                    ${tx.amount.toFixed(2)}
                  </td>
                  <td className="py-2.5 px-3">
                    {tx.isVoided ? (
                      <span className="inline-flex items-center gap-1 text-[10px] font-bold text-rose-400 bg-rose-950/60 px-2 py-0.5 rounded border border-rose-800">
                        <RotateCcw className="w-3 h-3" /> ANULADA
                      </span>
                    ) : tx.success ? (
                      <span className="inline-flex items-center gap-1 text-[10px] font-bold text-emerald-400 bg-emerald-950/60 px-2 py-0.5 rounded border border-emerald-800">
                        <CheckCircle2 className="w-3 h-3" /> AUT: {tx.authCode}
                      </span>
                    ) : (
                      <span className="inline-flex items-center gap-1 text-[10px] font-bold text-rose-400 bg-rose-950/60 px-2 py-0.5 rounded border border-rose-800">
                        <XCircle className="w-3 h-3" /> ERR {tx.responseCode}
                      </span>
                    )}
                  </td>
                  <td className="py-2.5 px-3 text-[10px] text-slate-400 truncate max-w-[150px]">
                    {tx.routingPath}
                  </td>
                  <td className="py-2.5 px-3 text-right">
                    <div className="flex items-center justify-end gap-1.5">
                      <button
                        onClick={() => setSelectedTx(tx)}
                        className="p-1 rounded bg-slate-800 hover:bg-slate-700 text-cyan-400 hover:text-cyan-300 transition"
                        title="Ver trama ISO-8583 completa"
                      >
                        <Eye className="w-3.5 h-3.5" />
                      </button>

                      {tx.success && !tx.isVoided && (
                        <button
                          onClick={() => onVoidTransaction(tx.id)}
                          className="px-2 py-0.5 rounded text-[10px] font-bold bg-rose-950 hover:bg-rose-900 text-rose-300 border border-rose-800 transition active:scale-95"
                          title="Anular venta y devolver cupo/saldo"
                        >
                          Anular
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>

      {/* ISO-8583 Deep Packet Inspector Modal */}
      {selectedTx && (
        <div className="fixed inset-0 z-50 bg-black/80 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="bg-slate-900 border border-slate-700 rounded-2xl w-full max-w-2xl max-h-[85vh] overflow-hidden flex flex-col shadow-2xl">
            <div className="p-4 border-b border-slate-800 flex items-center justify-between">
              <div className="flex items-center gap-2">
                <FileText className="w-5 h-5 text-cyan-400" />
                <h4 className="font-bold text-sm text-white font-mono">
                  Inspector de Tramas Financieras ISO-8583 [{selectedTx.id}]
                </h4>
              </div>
              <button
                onClick={() => setSelectedTx(null)}
                className="text-slate-400 hover:text-white text-sm font-mono px-2 py-1 rounded bg-slate-800"
              >
                Cerrar ✕
              </button>
            </div>

            <div className="p-4 overflow-y-auto space-y-4 font-mono text-xs select-text">
              <div className="grid grid-cols-2 gap-3 bg-slate-950 p-3 rounded-xl border border-slate-800">
                <div>
                  <span className="text-slate-500">MTI Primario: </span>
                  <span className="text-cyan-400 font-bold">{selectedTx.isoReq?.MTI || '0200'} (Financial Request)</span>
                </div>
                <div>
                  <span className="text-slate-500">Código Respuesta (F39): </span>
                  <span className="text-emerald-400 font-bold">{selectedTx.responseCode}</span>
                </div>
                <div>
                  <span className="text-slate-500">Monto (Field 4): </span>
                  <span className="text-white font-bold">${selectedTx.amount.toFixed(2)}</span>
                </div>
                <div>
                  <span className="text-slate-500">STAN (Field 11): </span>
                  <span className="text-white font-bold">{selectedTx.stan}</span>
                </div>
              </div>

              <div>
                <h5 className="font-bold text-slate-300 mb-1.5 flex items-center gap-1.5 text-xs">
                  <Cpu className="w-3.5 h-3.5 text-purple-400" /> TRAMA OUTGOING ISO-8583 (MTI 0200)
                </h5>
                <pre className="bg-slate-950 p-3 rounded-xl border border-slate-800/80 text-[11px] text-emerald-400 overflow-x-auto">
                  {JSON.stringify(selectedTx.isoReq || {
                    MTI: '0200',
                    Field3_ProcessingCode: selectedTx.type === 'CREDITO' ? '000000' : '200000',
                    Field4_Amount: Math.round(selectedTx.amount * 100).toString().padStart(12, '0'),
                    Field11_STAN: selectedTx.stan,
                    Field22_EntryMode: selectedTx.entryMethod === 'CHIP' ? '051' : '071',
                    Field41_TerminalID: 'POS-774921',
                    Field52_PINBlock: 'DUKPT_ENCRYPTED_AES128',
                    Field55_EMVData: selectedTx.entryMethod === 'CHIP' ? '9F2608A1B2C3D4E5F678909F2701809F100706010A03A000009F370411223344' : null
                  }, null, 2)}
                </pre>
              </div>

              {selectedTx.isoResp && (
                <div>
                  <h5 className="font-bold text-slate-300 mb-1.5 flex items-center gap-1.5 text-xs">
                    <CheckCircle2 className="w-3.5 h-3.5 text-emerald-400" /> TRAMA INCOMING ISO-8583 (MTI 0210 AUTORIZADA)
                  </h5>
                  <pre className="bg-slate-950 p-3 rounded-xl border border-slate-800/80 text-[11px] text-cyan-400 overflow-x-auto">
                    {JSON.stringify(selectedTx.isoResp, null, 2)}
                  </pre>
                </div>
              )}
            </div>
          </div>
        </div>
      )}

    </div>
  );
}
