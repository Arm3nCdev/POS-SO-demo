import React, { useState, useEffect, useCallback } from 'react';
import confetti from 'canvas-confetti';
import { posKernel } from './services/posKernel';
import { posAudio } from './services/audioService';
import { MOCK_CARDS, PROCESSORS, BANKS, INITIAL_MERCHANT } from './constants/posData';

import POSTerminal from './components/POSTerminal';
import ArchitectureFlow from './components/ArchitectureFlow';
import KernelConsoleLog from './components/KernelConsoleLog';
import BankProcessorConfig from './components/BankProcessorConfig';
import BankAppSimulator from './components/BankAppSimulator';
import TransactionAuditHistory from './components/TransactionAuditHistory';

import { 
  Cpu, 
  Terminal, 
  Network, 
  Sliders, 
  Smartphone, 
  History, 
  Volume2, 
  VolumeX, 
  CloudOff
} from 'lucide-react';

export default function App() {
  // POS System State
  const [screenState, setScreenState] = useState('IDLE'); // 'IDLE', 'PAYMENT_SELECT', 'PIN_ENTRY', 'PROCESSING', 'SUCCESS', 'FAILED', 'QR_DISPLAY'
  const [amount, setAmount] = useState('150.00');
  const [cards, setCards] = useState(MOCK_CARDS);
  const [selectedCard, setSelectedCard] = useState(MOCK_CARDS[0]); // Visa Credit
  const [processors, setProcessors] = useState(PROCESSORS);
  const [selectedMethod, setSelectedMethod] = useState(null); // 'CHIP', 'SWIPE', 'NFC', 'QR'
  const [pinInput, setPinInput] = useState('');
  const [txResult, setTxResult] = useState(null);
  const [receipts, setReceipts] = useState(null);
  const [qrData, setQrData] = useState(null);

  // Telecom & Latency Configuration
  const [isOnline, setIsOnline] = useState(true);
  const [latencyMs, setLatencyMs] = useState(300);
  const [soundEnabled, setSoundEnabled] = useState(true);

  // Kernel Logs & Audit Sync
  const [logs, setLogs] = useState([...posKernel.logs]);
  const [transactions, setTransactions] = useState([...posKernel.transactions]);
  const [offlineQueue, setOfflineQueue] = useState([...posKernel.offlineQueue]);
  const [batchNumber, setBatchNumber] = useState(posKernel.batchNumber);

  // Navigation Tabs: 'ARCHITECTURE', 'CONSOLE', 'HISTORY', 'BANK_CONFIG', 'BANK_APP'
  const [activeTab, setActiveTab] = useState('ARCHITECTURE');

  // Sync state with kernel periodically
  useEffect(() => {
    const interval = setInterval(() => {
      setLogs([...posKernel.logs]);
      setTransactions([...posKernel.transactions]);
      setOfflineQueue([...posKernel.offlineQueue]);
      setBatchNumber(posKernel.batchNumber);
    }, 400);
    return () => clearInterval(interval);
  }, []);

  // Update card attributes (balances, credit limits, PINs)
  const handleUpdateCard = (cardId, updates) => {
    setCards(prevCards => {
      const updated = prevCards.map(c => c.id === cardId ? { ...c, ...updates } : c);
      if (selectedCard?.id === cardId) {
        setSelectedCard(prev => ({ ...prev, ...updates }));
      }
      return updated;
    });
    posKernel.log('ROUTER', `Parámetros de tarjeta [${cardId}] actualizados en memoria`, updates);
  };

  // Reset POS to IDLE
  const resetPOS = useCallback(() => {
    setScreenState('IDLE');
    setSelectedMethod(null);
    setPinInput('');
    setTxResult(null);
    setQrData(null);
  }, []);

  // Primary Transaction Dispatcher
  const executeTransaction = useCallback(async (method, pin) => {
    setScreenState('PROCESSING');
    
    const numAmount = parseFloat(amount);
    const cardWithMethod = { ...selectedCard, entryMethod: method };

    const result = await posKernel.processTransaction({
      amount: numAmount,
      cardData: cardWithMethod,
      entryMethod: method,
      pinEntered: pin,
      processorConfig: processors,
      bankDatabase: BANKS,
      isOnline,
      latencyMs
    });

    setTxResult(result);
    setTransactions([...posKernel.transactions]);
    setOfflineQueue([...posKernel.offlineQueue]);

    if (result.success) {
      setScreenState('SUCCESS');
      posAudio.playSuccess();
      posAudio.playPrintTicket();

      // Generate Receipts
      const rec = posKernel.generateThermalReceipts(result, INITIAL_MERCHANT, cardWithMethod, numAmount);
      setReceipts(rec);
      
      // Trigger Confetti
      confetti({
        particleCount: 70,
        spread: 60,
        origin: { y: 0.6 }
      });
    } else {
      setScreenState('FAILED');
      posAudio.playError();
      if (result.isOfflineQueued) {
        setReceipts(null);
      }
    }
  }, [amount, selectedCard, processors, isOnline, latencyMs]);

  // 1. Keypad Handler (0-9, CLEAR, CANCEL, ENTER)
  const handleKeyPress = useCallback((key) => {
    posKernel.log('HAL_KEY', `Tecla presionada en Teclado POS: [${key}]`);

    // IDLE State: Inputting amount
    if (screenState === 'IDLE') {
      if (key === 'CLEAR') {
        setAmount('0.00');
      } else if (key === 'CANCEL') {
        setAmount('0.00');
      } else if (key === 'ENTER') {
        if (parseFloat(amount) > 0) {
          setScreenState('PAYMENT_SELECT');
        }
      } else {
        // Append digits
        if (amount === '0.00' || amount === '') {
          setAmount(key);
        } else {
          if (amount.length < 8) {
            setAmount(amount + key);
          }
        }
      }
      return;
    }

    // PIN Entry State
    if (screenState === 'PIN_ENTRY') {
      if (key === 'CLEAR') {
        setPinInput('');
      } else if (key === 'CANCEL') {
        setScreenState('PAYMENT_SELECT');
        setPinInput('');
      } else if (key === 'ENTER') {
        if (pinInput.length >= 4) {
          executeTransaction(selectedMethod, pinInput);
        }
      } else if (pinInput.length < 4 && !isNaN(key)) {
        setPinInput(prev => prev + key);
      }
      return;
    }

    // Payment Selection State
    if (screenState === 'PAYMENT_SELECT') {
      if (key === 'CANCEL') {
        setScreenState('IDLE');
      }
      return;
    }

    // Result or QR display state
    if (screenState === 'SUCCESS' || screenState === 'FAILED') {
      if (key === 'ENTER' || key === 'CANCEL' || key === 'CLEAR') {
        resetPOS();
      }
    }
  }, [screenState, amount, pinInput, selectedMethod, executeTransaction, resetPOS]);

  // 2. Select Payment Method
  const handleMethodSelect = (method) => {
    setSelectedMethod(method);
    posKernel.log('HAL_KEY', `Método de pago seleccionado: ${method}`);

    if (method === 'QR') {
      // Generate Dynamic QR Payload immediately
      const numAmount = parseFloat(amount);
      const qrPayload = posKernel.generateDynamicQRPayload(numAmount, INITIAL_MERCHANT);
      setQrData(qrPayload);
      setScreenState('QR_DISPLAY');
      setActiveTab('BANK_APP'); // Switch automatically to smartphone simulator
    } else if (method === 'CHIP' || method === 'SWIPE') {
      // Require PIN entry
      setScreenState('PIN_ENTRY');
      setPinInput('');
    } else if (method === 'NFC') {
      // Contactless: auto PIN validation
      setPinInput(selectedCard.pin);
      executeTransaction('NFC', selectedCard.pin);
    }
  };

  // 3. Hardware Interactions: Direct Tap/Insert/Swipe
  const handleInsertChip = () => {
    posKernel.log('HAL_EMV', 'Tarjeta con chip insertada en ranura ISO-7816', { AID: selectedCard.aid, PAN: selectedCard.pan });
    setSelectedMethod('CHIP');
    setScreenState('PIN_ENTRY');
    setPinInput('');
  };

  const handleSwipe = () => {
    posKernel.log('HAL_MSR', 'Banda magnética deslizada en cabezal MSR Track 2', { PAN: selectedCard.pan });
    setSelectedMethod('SWIPE');
    setScreenState('PIN_ENTRY');
    setPinInput('');
  };

  const handleTapNFC = () => {
    posKernel.log('HAL_NFC', 'Aproximación NFC detectada a 13.56 MHz', { Device: selectedCard.isSmartwatch ? 'Apple Watch' : 'Tarjeta Contactless' });
    setSelectedMethod('NFC');
    executeTransaction('NFC', selectedCard.pin);
  };

  // Confirm QR Payment from Bank App Simulator
  const handleConfirmQRPayment = () => {
    executeTransaction('QR', null);
  };

  // Anulación / Void Transaction
  const handleVoidTransaction = (txId) => {
    const res = posKernel.voidTransaction(txId, cards);
    if (res.success) {
      posAudio.playSuccess();
      posAudio.playPrintTicket();
      setTransactions([...posKernel.transactions]);
      setReceipts({ voidReceipt: res.voidReceipt });
      confetti({
        particleCount: 40,
        spread: 45,
        origin: { y: 0.5 }
      });
    } else {
      posAudio.playError();
      alert(res.message);
    }
  };

  // Sync Offline Queue
  const handleSyncOfflineQueue = async () => {
    await posKernel.syncOfflineQueue(processors, BANKS);
    setTransactions([...posKernel.transactions]);
    setOfflineQueue([...posKernel.offlineQueue]);
    posAudio.playSuccess();
    posAudio.playPrintTicket();
    confetti({
      particleCount: 50,
      spread: 50
    });
  };

  // Batch Settlement (Cierre de Lote / Arqueo Diario)
  const handleExecuteSettlement = async () => {
    const res = posKernel.executeBatchSettlement(INITIAL_MERCHANT);
    setBatchNumber(posKernel.batchNumber);
    setReceipts({ settlementReceipt: res.settlementReceipt });
    posAudio.playSuccess();
    posAudio.playPrintTicket();
    confetti({
      particleCount: 80,
      spread: 70,
      origin: { y: 0.6 }
    });
  };

  return (
    <div className="min-h-screen bg-slate-950 text-slate-100 flex flex-col justify-between selection:bg-cyan-500 selection:text-slate-950 font-sans">
      
      {/* Top Application Header */}
      <header className="border-b border-slate-800 bg-slate-900/90 backdrop-blur-md sticky top-0 z-50 px-6 py-3 shadow-lg">
        <div className="max-w-7xl mx-auto flex items-center justify-between">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-2xl bg-gradient-to-tr from-cyan-500 to-blue-600 flex items-center justify-center text-slate-950 shadow-lg shadow-cyan-500/25 font-bold">
              <Cpu className="w-6 h-6" />
            </div>
            <div>
              <h1 className="text-lg font-black tracking-tight text-white flex items-center gap-2">
                PayOS Embedded Kernel 
                <span className="text-xs px-2 py-0.5 rounded-full bg-cyan-950 text-cyan-400 border border-cyan-800 font-mono font-normal">
                  v4.2 POS Simulator
                </span>
              </h1>
              <p className="text-xs text-slate-400">
                Sistema Operativo Empotrado de Cobranza FinTech • DUKPT, ISO-8583 & Enrutamiento Dual
              </p>
            </div>
          </div>

          {/* Header Quick Metrics & Sound Toggle */}
          <div className="flex items-center gap-3 text-xs font-mono">
            {offlineQueue.length > 0 && (
              <div className="bg-amber-950/80 text-amber-300 px-3 py-1.5 rounded-xl border border-amber-500/40 flex items-center gap-1.5 font-bold animate-pulse">
                <CloudOff className="w-4 h-4" />
                <span>{offlineQueue.length} EN COLA OFFLINE</span>
              </div>
            )}

            <button
              onClick={() => {
                const newState = posAudio.toggleSound();
                setSoundEnabled(newState);
              }}
              className="p-2 rounded-xl bg-slate-950 hover:bg-slate-800 text-slate-300 border border-slate-800 transition"
              title={soundEnabled ? 'Silenciar sonidos POS' : 'Activar sonidos POS'}
            >
              {soundEnabled ? <Volume2 className="w-4 h-4 text-cyan-400" /> : <VolumeX className="w-4 h-4 text-slate-500" />}
            </button>

            <div className="hidden md:flex bg-slate-950 px-3 py-1.5 rounded-xl border border-slate-800 items-center gap-2">
              <span className="w-2 h-2 rounded-full bg-emerald-400 animate-ping" />
              <span className="text-slate-300 truncate max-w-[150px]">{INITIAL_MERCHANT.name}</span>
            </div>

            <div className="hidden sm:block bg-slate-950 px-3 py-1.5 rounded-xl border border-slate-800 text-cyan-400 font-bold">
              TID: {INITIAL_MERCHANT.terminalId}
            </div>
          </div>
        </div>
      </header>

      {/* Main Grid Workspace */}
      <main className="max-w-7xl mx-auto w-full p-4 md:p-6 flex-1 grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        
        {/* LEFT COLUMN: Physical POS Hardware Terminal (5 cols) */}
        <section className="lg:col-span-5 flex flex-col items-center">
          <POSTerminal
            screenState={screenState}
            amount={amount}
            selectedCard={selectedCard}
            selectedMethod={selectedMethod}
            pinInput={pinInput}
            txResult={txResult}
            qrData={qrData}
            merchant={INITIAL_MERCHANT}
            isOnline={isOnline}
            offlineCount={offlineQueue.length}
            receipts={receipts}
            cards={cards}
            onSelectCard={(c) => setSelectedCard(c)}
            onKeyPress={handleKeyPress}
            onMethodSelect={handleMethodSelect}
            onResetCard={resetPOS}
            onSwipeCard={handleSwipe}
            onInsertChipCard={handleInsertChip}
            onTapNFC={handleTapNFC}
            onDismissReceipt={() => setReceipts(null)}
          />
        </section>

        {/* RIGHT COLUMN: OS Dashboard & Architecture Telemetry (7 cols) */}
        <section className="lg:col-span-7 flex flex-col space-y-4 w-full">
          
          {/* Dashboard Navigation Tabs */}
          <div className="flex items-center gap-2 border-b border-slate-800 pb-2 overflow-x-auto text-xs font-bold font-mono">
            <button
              onClick={() => setActiveTab('ARCHITECTURE')}
              className={`flex items-center gap-1.5 px-3.5 py-2 rounded-xl transition ${
                activeTab === 'ARCHITECTURE'
                  ? 'bg-cyan-500 text-slate-950 font-black shadow-lg shadow-cyan-500/20'
                  : 'bg-slate-900 text-slate-400 hover:text-white border border-slate-800'
              }`}
            >
              <Network className="w-4 h-4" /> FLUJO DE RED
            </button>

            <button
              onClick={() => setActiveTab('HISTORY')}
              className={`flex items-center gap-1.5 px-3.5 py-2 rounded-xl transition ${
                activeTab === 'HISTORY'
                  ? 'bg-cyan-500 text-slate-950 font-black shadow-lg shadow-cyan-500/20'
                  : 'bg-slate-900 text-slate-400 hover:text-white border border-slate-800'
              }`}
            >
              <History className="w-4 h-4" /> AUDITORÍA & CIERRE
            </button>

            <button
              onClick={() => setActiveTab('CONSOLE')}
              className={`flex items-center gap-1.5 px-3.5 py-2 rounded-xl transition ${
                activeTab === 'CONSOLE'
                  ? 'bg-cyan-500 text-slate-950 font-black shadow-lg shadow-cyan-500/20'
                  : 'bg-slate-900 text-slate-400 hover:text-white border border-slate-800'
              }`}
            >
              <Terminal className="w-4 h-4" /> KERNEL TELEMETRÍA
            </button>

            <button
              onClick={() => setActiveTab('BANK_CONFIG')}
              className={`flex items-center gap-1.5 px-3.5 py-2 rounded-xl transition ${
                activeTab === 'BANK_CONFIG'
                  ? 'bg-cyan-500 text-slate-950 font-black shadow-lg shadow-cyan-500/20'
                  : 'bg-slate-900 text-slate-400 hover:text-white border border-slate-800'
              }`}
            >
              <Sliders className="w-4 h-4" /> TARJETAS & BANCOS
            </button>

            <button
              onClick={() => setActiveTab('BANK_APP')}
              className={`flex items-center gap-1.5 px-3.5 py-2 rounded-xl transition ${
                activeTab === 'BANK_APP'
                  ? 'bg-purple-500 text-slate-950 font-black shadow-lg shadow-purple-500/20'
                  : 'bg-slate-900 text-slate-400 hover:text-white border border-slate-800'
              }`}
            >
              <Smartphone className="w-4 h-4" /> APP BANCO (QR)
            </button>
          </div>

          {/* Tab 1: Architecture & Flow Diagram */}
          {activeTab === 'ARCHITECTURE' && (
            <ArchitectureFlow
              selectedMethod={selectedMethod}
              selectedCard={selectedCard}
              isProcessing={screenState === 'PROCESSING'}
            />
          )}

          {/* Tab 2: Transaction Audit History, ISO-8583 Inspector & Settlement */}
          {activeTab === 'HISTORY' && (
            <TransactionAuditHistory
              transactions={transactions}
              offlineQueue={offlineQueue}
              batchNumber={batchNumber}
              isOnline={isOnline}
              onVoidTransaction={handleVoidTransaction}
              onSyncOfflineQueue={handleSyncOfflineQueue}
              onExecuteSettlement={handleExecuteSettlement}
            />
          )}

          {/* Tab 3: Kernel Console Logs */}
          {activeTab === 'CONSOLE' && (
            <KernelConsoleLog
              logs={logs}
              onClear={() => {
                posKernel.logs = [];
                setLogs([]);
              }}
            />
          )}

          {/* Tab 4: Bank & Processor Config Panel */}
          {activeTab === 'BANK_CONFIG' && (
            <BankProcessorConfig
              cards={cards}
              selectedCard={selectedCard}
              processors={processors}
              isOnline={isOnline}
              latencyMs={latencyMs}
              onSelectCard={(c) => setSelectedCard(c)}
              onUpdateCard={handleUpdateCard}
              onToggleOnline={() => setIsOnline(!isOnline)}
              onChangeLatency={(lat) => setLatencyMs(lat)}
              onToggleProcessor={(id) => {
                setProcessors(prev => prev.map(p => p.id === id ? { ...p, active: !p.active } : p));
              }}
            />
          )}

          {/* Tab 5: Smartphone Bank App Simulator for QR Payments */}
          {activeTab === 'BANK_APP' && (
            <BankAppSimulator
              qrData={qrData}
              cards={cards}
              selectedCard={selectedCard}
              onConfirmQRPayment={handleConfirmQRPayment}
              isProcessingQR={screenState === 'PROCESSING'}
            />
          )}

        </section>
      </main>

      {/* Footer */}
      <footer className="border-t border-slate-900 bg-slate-950 px-6 py-4 text-center text-xs text-slate-500 font-mono">
        PayOS Embedded Architecture • Simulación de Hardware POS de Cobranza FinTech con DUKPT, ISO-8583, Reversas MTI 0400 y Cierre de Lote
      </footer>

    </div>
  );
}
