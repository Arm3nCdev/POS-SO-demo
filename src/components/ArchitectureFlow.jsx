import React, { useState } from 'react';
import { 
  Cpu, 
  ShieldCheck, 
  Network, 
  Landmark, 
  Building2, 
  QrCode, 
  CheckCircle2, 
  Zap
} from 'lucide-react';

export default function ArchitectureFlow({ selectedMethod, selectedCard, isProcessing }) {
  const [selectedNode, setSelectedNode] = useState(null);

  const isCredit = selectedCard?.type === 'CREDITO';
  const isDebit = selectedCard?.type === 'DEBITO';
  const isQR = selectedMethod === 'QR';

  const nodeSpecs = {
    pos: {
      title: '1. Hardware Terminal POS (HAL Kernel)',
      role: 'Captura y Digitalización de Datos de Pago',
      tech: 'ARM64 Cortex-A53 / Linux Embedded 4.19 / Drivers HAL',
      protocols: 'ISO-7816 (Chip EMV), ISO-14443 Type A/B (NFC 13.56 MHz), MSR Track 2',
      security: 'Tamper-Detection activo, Borrado de memoria anti-ataque físico',
      isoFields: 'Genera Field 3 (Processing Code), Field 4 (Amount), Field 22 (POS Entry Mode)'
    },
    hsm: {
      title: '2. Módulo de Seguridad HSM / DUKPT',
      role: 'Encriptación Criptográfica Hardware de PIN & PAN',
      tech: 'PCI-PTS 5.x Certified Secure Crypto Processor',
      protocols: 'Algoritmo DUKPT (Derived Unique Key Per Transaction) con AES-128 / Triple DES',
      security: 'Generación de PIN Block cifrado en hardware seguro aislado sin acceso a memoria RAM',
      isoFields: 'Genera Field 52 (PIN Block DUKPT Cifrado) y KSN (Key Serial Number)'
    },
    processor: {
      title: '3. Red Procesadora / Acquirer Switch (Fiserv / Transbank)',
      role: 'Enrutamiento y Compensación Interbancaria para Crédito',
      tech: 'Switch Financiero ISO-8583 / Clúster de Alta Disponibilidad',
      protocols: 'ISO-8583 v87 / v93, TCP/IP con TLS 1.3 Cifrado Punto a Punto',
      security: 'Tokens EMVCo, Detección de Fraude con Red Neuronal en Tiempo Real',
      isoFields: 'Recibe MTI 0200, evalúa reglas de adquirencia y consulta margen al Banco Emisor'
    },
    bank: {
      title: '4. Servidor Core Bancario Emisor (Issuing Bank)',
      role: 'Validación de Fondos, Saldo de Cuenta y Autorización Final',
      tech: 'Mainframe Bancario / REST Open Banking APIs / Motor de Cuentas',
      protocols: 'Validación de Débito en Tiempo Real / Consulta de Línea de Crédito / Webhooks QR',
      security: 'Ledger Contable Inmutable, 3D-Secure 2.2, Verificación de Fondos',
      isoFields: 'Emite MTI 0210 con Field 38 (Código Autorización de 6 dígitos) y Field 39 (00 Aprobada)'
    }
  };

  return (
    <div className="bg-slate-900/90 border border-slate-800 rounded-2xl p-5 shadow-2xl text-white space-y-5">
      
      {/* Header */}
      <div className="flex flex-col sm:flex-row items-start sm:items-center justify-between border-b border-slate-800 pb-3 gap-2">
        <div>
          <h2 className="text-base font-bold text-cyan-400 flex items-center gap-2 font-mono">
            <Network className="w-5 h-5 text-cyan-400" />
            Arquitectura de Red & Enrutamiento Dual FinTech
          </h2>
          <p className="text-xs text-slate-400">
            Topología en tiempo real del flujo de datos entre POS, Criptografía HSM, Red de Procesadoras y Core Bancario
          </p>
        </div>
        
        <div className="flex items-center gap-2">
          <span className="text-xs font-mono bg-slate-950 px-3 py-1 rounded-full border border-slate-800 text-slate-300 flex items-center gap-1.5">
            <span className={`w-2 h-2 rounded-full ${isProcessing ? 'bg-cyan-400 animate-ping' : 'bg-emerald-400'}`} />
            <span>MÉTODO: <strong className="text-cyan-400">{selectedMethod || 'EN ESPERA'}</strong></span>
          </span>
        </div>
      </div>

      {/* Dynamic Animated Pipeline Status */}
      <div className="bg-slate-950/80 p-3 rounded-xl border border-slate-800/80 flex items-center justify-between text-xs font-mono">
        <div className="flex items-center gap-2">
          <Zap className="w-4 h-4 text-amber-400 animate-pulse" />
          <span className="text-slate-300">
            {isQR 
              ? 'Flujo QR Activo: Terminal ➔ App Móvil ➔ Servidor Banco Directo (Procesadora Omitida)' 
              : isDebit 
              ? 'Flujo Débito Activo: Terminal ➔ HSM DUKPT ➔ Red Bancaria Directa (Valida Saldo)' 
              : isCredit 
              ? 'Flujo Crédito Activo: Terminal ➔ HSM DUKPT ➔ Procesadora (Fiserv/Transbank) ➔ Banco Emisor' 
              : 'Seleccione un método o tarjeta en el POS para activar la simulación de ruta'}
          </span>
        </div>
        <span className="text-[10px] text-slate-500 hidden md:inline">
          Haga clic en un nodo para inspección técnica
        </span>
      </div>

      {/* Network Nodes Grid */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4 relative">

        {/* NODE 1: POS HARDWARE TERMINAL */}
        <div 
          onClick={() => setSelectedNode('pos')}
          className={`p-4 rounded-xl border cursor-pointer transition-all hover:scale-[1.02] ${
            selectedNode === 'pos'
              ? 'bg-slate-950 border-cyan-400 ring-2 ring-cyan-500/30 shadow-lg shadow-cyan-500/20'
              : 'bg-slate-950/80 border-slate-800 hover:border-slate-700'
          }`}
        >
          <div className="flex items-center justify-between mb-2">
            <div className="flex items-center gap-1.5 text-cyan-400">
              <Cpu className="w-4 h-4" />
              <span className="font-bold text-xs uppercase font-mono">1. Kernel POS</span>
            </div>
            <span className="text-[9px] bg-cyan-950 text-cyan-300 px-1.5 py-0.5 rounded border border-cyan-800 font-mono">
              HAL
            </span>
          </div>
          <div className="text-[11px] text-slate-300 font-mono space-y-1">
            <div className="font-semibold text-slate-200">Terminal de Cobro</div>
            <div className="text-[10px] text-slate-400">Drivers: Teclado, Pantalla</div>
            <div className="text-[10px] text-cyan-400/90 font-bold">Ranuras: Chip, MSR, NFC</div>
          </div>
        </div>

        {/* NODE 2: SECURITY HSM & DUKPT */}
        <div 
          onClick={() => setSelectedNode('hsm')}
          className={`p-4 rounded-xl border cursor-pointer transition-all hover:scale-[1.02] ${
            isQR ? 'opacity-40 grayscale bg-slate-950/40 border-slate-800' : ''
          } ${
            selectedNode === 'hsm'
              ? 'bg-slate-950 border-emerald-400 ring-2 ring-emerald-500/30 shadow-lg shadow-emerald-500/20'
              : 'bg-slate-950/80 border-slate-800 hover:border-slate-700'
          }`}
        >
          <div className="flex items-center justify-between mb-2">
            <div className="flex items-center gap-1.5 text-emerald-400">
              <ShieldCheck className="w-4 h-4" />
              <span className="font-bold text-xs uppercase font-mono">2. HSM / DUKPT</span>
            </div>
            <span className="text-[9px] bg-emerald-950 text-emerald-300 px-1.5 py-0.5 rounded border border-emerald-800 font-mono">
              AES-128
            </span>
          </div>
          <div className="text-[11px] text-slate-300 font-mono space-y-1">
            <div className="font-semibold text-slate-200">Criptografía Hardware</div>
            <div className="text-[10px] text-slate-400">KSN Derivado Único</div>
            <div className="text-[10px] text-emerald-400/90 font-bold">Cifrado de PIN Block</div>
          </div>
        </div>

        {/* NODE 3: PROCESADORA (CREDIT ONLY - BYPASSED FOR QR & DEBIT SWITCH) */}
        <div 
          onClick={() => setSelectedNode('processor')}
          className={`p-4 rounded-xl border cursor-pointer transition-all hover:scale-[1.02] relative ${
            isQR 
              ? 'bg-slate-950/30 border-rose-950/50 opacity-40 grayscale' 
              : isDebit
              ? 'bg-slate-950/50 border-amber-500/40' 
              : isCredit
              ? 'bg-slate-950 border-purple-500 ring-2 ring-purple-500/30 shadow-lg shadow-purple-500/20'
              : 'bg-slate-950/80 border-slate-800'
          } ${
            selectedNode === 'processor' ? 'ring-2 ring-purple-400 border-purple-400' : ''
          }`}
        >
          <div className="flex items-center justify-between mb-2">
            <div className="flex items-center gap-1.5 text-purple-400">
              <Building2 className="w-4 h-4" />
              <span className="font-bold text-xs uppercase font-mono">3. Procesadora</span>
            </div>
            {isQR ? (
              <span className="text-[9px] bg-rose-950 text-rose-300 px-1.5 py-0.5 rounded font-mono border border-rose-800">
                BYPASS (OMITIDA)
              </span>
            ) : isDebit ? (
              <span className="text-[9px] bg-amber-950 text-amber-300 px-1.5 py-0.5 rounded font-mono border border-amber-800">
                SWITCH DIRECTO
              </span>
            ) : (
              <span className="text-[9px] bg-purple-950 text-purple-300 px-1.5 py-0.5 rounded font-mono border border-purple-800">
                ACQUIRER
              </span>
            )}
          </div>
          <div className="text-[11px] text-slate-300 font-mono space-y-1">
            <div className="font-semibold text-slate-200">Fiserv / Transbank / VisaNet</div>
            <div className="text-[10px] text-slate-400">Tramado ISO-8583 v93</div>
            <div className="text-[10px] text-purple-300 font-bold">
              {isQR ? 'No pasa por procesadora' : isCredit ? '✓ Consulta cupo a banco emisor' : 'Enrutamiento a Switch Bancario'}
            </div>
          </div>
        </div>

        {/* NODE 4: CORE BANCARIO EMISOR */}
        <div 
          onClick={() => setSelectedNode('bank')}
          className={`p-4 rounded-xl border cursor-pointer transition-all hover:scale-[1.02] ${
            selectedNode === 'bank'
              ? 'bg-slate-950 border-amber-400 ring-2 ring-amber-500/30 shadow-lg shadow-amber-500/20'
              : 'bg-slate-950/80 border-slate-800 hover:border-slate-700'
          }`}
        >
          <div className="flex items-center justify-between mb-2">
            <div className="flex items-center gap-1.5 text-amber-400">
              <Landmark className="w-4 h-4" />
              <span className="font-bold text-xs uppercase font-mono">4. Banco Emisor</span>
            </div>
            <span className="text-[9px] bg-amber-950 text-amber-300 px-1.5 py-0.5 rounded border border-amber-800 font-mono">
              ISSUER
            </span>
          </div>
          <div className="text-[11px] text-slate-300 font-mono space-y-1">
            <div className="font-semibold text-slate-200 truncate">{selectedCard?.bankName || 'Banco Santander'}</div>
            <div className="text-[10px] text-slate-400">
              {isCredit ? 'Valida cupo disponible de crédito' : isDebit ? 'Valida saldo de cuenta y débito' : 'Valida transferencia en App Banco'}
            </div>
            <div className="text-[10px] text-amber-300 font-bold">Autorización MTI 0210</div>
          </div>
        </div>

      </div>

      {/* Selected Node Technical Deep Dive Box */}
      {selectedNode && (
        <div className="bg-slate-950 p-4 rounded-xl border border-cyan-500/40 text-xs font-mono space-y-2 animate-in fade-in duration-200">
          <div className="flex justify-between items-center text-cyan-400 font-bold text-sm border-b border-slate-800 pb-1.5">
            <span>{nodeSpecs[selectedNode].title}</span>
            <button onClick={() => setSelectedNode(null)} className="text-slate-400 hover:text-white">✕</button>
          </div>
          <div className="grid grid-cols-1 md:grid-cols-2 gap-3 text-slate-300">
            <div>
              <span className="text-slate-500">Función Principal: </span>
              <span className="font-bold text-white">{nodeSpecs[selectedNode].role}</span>
            </div>
            <div>
              <span className="text-slate-500">Hardware / Arquitectura: </span>
              <span className="text-slate-200">{nodeSpecs[selectedNode].tech}</span>
            </div>
            <div>
              <span className="text-slate-500">Protocolos: </span>
              <span className="text-emerald-400">{nodeSpecs[selectedNode].protocols}</span>
            </div>
            <div>
              <span className="text-slate-500">Seguridad: </span>
              <span className="text-amber-400">{nodeSpecs[selectedNode].security}</span>
            </div>
            <div className="col-span-2">
              <span className="text-slate-500">Campos ISO-8583 Involucrados: </span>
              <span className="text-cyan-300">{nodeSpecs[selectedNode].isoFields}</span>
            </div>
          </div>
        </div>
      )}

      {/* Explanatory Routing Rules Banner */}
      <div className="grid grid-cols-1 md:grid-cols-3 gap-3 text-xs">
        <div className={`p-3 rounded-xl border transition-all ${
          isCredit ? 'bg-purple-950/40 border-purple-500 text-purple-200 shadow-lg shadow-purple-900/20' : 'bg-slate-950/60 border-slate-800 text-slate-400'
        }`}>
          <div className="font-bold mb-1 text-purple-400 flex items-center gap-1.5">
            <CheckCircle2 className="w-4 h-4" /> REGLA 1: TARJETA DE CRÉDITO
          </div>
          <p className="text-[11px] leading-relaxed">
            La transacción viaja del POS ➔ HSM (cifra PIN) ➔ Procesadora (Fiserv/Transbank) ➔ Banco Emisor. 
            <strong className="text-purple-300"> La procesadora consulta si hay cupo de crédito disponible.</strong>
          </p>
        </div>

        <div className={`p-3 rounded-xl border transition-all ${
          isDebit ? 'bg-emerald-950/40 border-emerald-500 text-emerald-200 shadow-lg shadow-emerald-900/20' : 'bg-slate-950/60 border-slate-800 text-slate-400'
        }`}>
          <div className="font-bold mb-1 text-emerald-400 flex items-center gap-1.5">
            <CheckCircle2 className="w-4 h-4" /> REGLA 2: TARJETA DE DÉBITO
          </div>
          <p className="text-[11px] leading-relaxed">
            La transacción viaja del POS ➔ HSM ➔ Switch Interbancario ➔ Banco Emisor Directo. 
            <strong className="text-emerald-300"> El banco emisor valida y debita directamente el saldo de la cuenta corriente o ahorro.</strong>
          </p>
        </div>

        <div className={`p-3 rounded-xl border transition-all ${
          isQR ? 'bg-amber-950/40 border-amber-500 text-amber-200 shadow-lg shadow-amber-900/20' : 'bg-slate-950/60 border-slate-800 text-slate-400'
        }`}>
          <div className="font-bold mb-1 text-amber-400 flex items-center gap-1.5">
            <QrCode className="w-4 h-4" /> REGLA 3: PAGO CON CÓDIGO QR
          </div>
          <p className="text-[11px] leading-relaxed">
            El POS proyecta el QR EMVCo dinámico ➔ Cliente escanea desde la App Móvil del Banco. 
            <strong className="text-amber-300"> La App consulta y valida el saldo directamente con el banco (no pasa por la procesadora).</strong>
          </p>
        </div>
      </div>

    </div>
  );
}
