/**
 * app.js - Lógica Interactiva entre Terminal POS y Smartphone Ficticio
 * PayOS v5.0
 */

document.addEventListener("DOMContentLoaded", () => {
  // Estado local
  let currentMethod = "CHIP";
  let cardsList = [];
  let selectedCard = null;
  let rawAmount = "150000";
  let timeoutModeActive = false;

  // Elementos POS
  const lcdMerchant = document.getElementById("lcdMerchant");
  const lcdClock = document.getElementById("lcdClock");
  const lcdAmountDisplay = document.getElementById("lcdAmountDisplay");
  const lcdStatus = document.getElementById("lcdStatus");
  const lcdBatchInfo = document.getElementById("lcdBatchInfo");
  const lcdEntryMode = document.getElementById("lcdEntryMode");
  const posSelectCard = document.getElementById("posSelectCard");
  const methodTabs = document.querySelectorAll(".pos-method-tab");
  const ticketBody = document.getElementById("ticketBody");
  const btnTearTicket = document.getElementById("btnTearTicket");
  const btnKeyClear = document.getElementById("btnKeyClear");
  const btnKeyCancel = document.getElementById("btnKeyCancel");
  const btnKeyEnter = document.getElementById("btnKeyEnter");
  const btnPosCloseBatch = document.getElementById("btnPosCloseBatch");
  const btnToggleTimeout = document.getElementById("btnToggleTimeout");
  const lblTimeoutStatus = document.getElementById("lblTimeoutStatus");

  // Elementos Smartphone
  const phoneTime = document.getElementById("phoneTime");
  const phonePush = document.getElementById("phonePush");
  const pushMessage = document.getElementById("pushMessage");
  const bankUserName = document.getElementById("bankUserName");
  const bankNameLabel = document.getElementById("bankNameLabel");
  const bankCardBrand = document.getElementById("bankCardBrand");
  const bankAccountBalance = document.getElementById("bankAccountBalance");
  const bankCardMasked = document.getElementById("bankCardMasked");
  const qrIdleContent = document.getElementById("qrIdleContent");
  const qrActiveContent = document.getElementById("qrActiveContent");
  const qrAmountDisplay = document.getElementById("qrAmountDisplay");
  const btnPhoneConfirmPayment = document.getElementById("btnPhoneConfirmPayment");

  // 1. Reloj en tiempo real
  function updateClocks() {
    const now = new Date();
    const timeStr = now.toTimeString().split(" ")[0];
    if (lcdClock) lcdClock.textContent = timeStr;
    if (phoneTime) phoneTime.textContent = timeStr.substring(0, 5);
  }
  setInterval(updateClocks, 1000);
  updateClocks();

  // Formato numérico en Guaraníes (con separadores de miles)
  function formatGs(val) {
    const num = parseInt(val, 10) || 0;
    return num.toLocaleString("es-PY");
  }

  function updateAmountDisplay() {
    lcdAmountDisplay.textContent = formatGs(rawAmount);
    qrAmountDisplay.textContent = `Gs. ${formatGs(rawAmount)}`;
  }

  // 2. Cargar Estado y Tarjetas desde la API
  async function loadInitialData() {
    try {
      const res = await fetch("/api/status");
      const data = await res.json();
      if (data.success) {
        cardsList = data.cards || [];
        renderCardOptions();
        if (data.terminal) {
          lcdBatchInfo.textContent = `LOTE #${String(data.terminal.current_batch).padStart(6, "0")}`;
          if (data.terminal.last_receipt) {
            ticketBody.textContent = data.terminal.last_receipt;
          }
        }
      }
    } catch (err) {
      console.error("Error al conectar con el backend Python:", err);
      lcdStatus.textContent = "ERROR CONEXIÓN";
    }
  }

  function renderCardOptions() {
    posSelectCard.innerHTML = "";
    cardsList.forEach(c => {
      const opt = document.createElement("option");
      opt.value = c.id;
      const typeDesc = c.type === "CREDIT" ? `Límite: Gs. ${c.credit_limit.toLocaleString()}` : `Saldo: Gs. ${c.balance.toLocaleString()}`;
      opt.textContent = `${c.label} (${c.issuer}) - ${typeDesc}`;
      posSelectCard.appendChild(opt);
    });

    if (cardsList.length > 0) {
      posSelectCard.value = cardsList[0].id;
      selectCard(cardsList[0]);
    }
  }

  function selectCard(card) {
    selectedCard = card;
    if (!card) return;

    // Sincronizar con el smartphone ficticio
    bankUserName.textContent = card.holder;
    bankNameLabel.textContent = card.issuer;
    bankCardBrand.textContent = card.network.toUpperCase();
    bankCardMasked.textContent = card.masked_pan.replace(/-/g, " ");

    if (card.type === "CREDIT") {
      const avail = Math.max(0, card.credit_limit - card.credit_used);
      bankAccountBalance.textContent = `Gs. ${avail.toLocaleString()}`;
    } else {
      bankAccountBalance.textContent = `Gs. ${card.balance.toLocaleString()}`;
    }
  }

  posSelectCard.addEventListener("change", (e) => {
    const found = cardsList.find(c => c.id === e.target.value);
    selectCard(found);
  });

  // 3. Selección de Método en el POS
  methodTabs.forEach(tab => {
    tab.addEventListener("click", () => {
      methodTabs.forEach(t => t.classList.remove("active"));
      tab.classList.add("active");
      currentMethod = tab.getAttribute("data-method");
      handleMethodChange(currentMethod);
    });
  });

  function handleMethodChange(method) {
    lcdEntryMode.textContent = `MODALIDAD: ${method}`;
    lcdStatus.textContent = `LISTO (${method})`;

    if (method === "QR") {
      // Activar pantalla QR en el smartphone
      qrIdleContent.classList.add("hidden");
      qrActiveContent.classList.remove("hidden");
      btnPhoneConfirmPayment.classList.remove("hidden");
      updateAmountDisplay();
      lcdStatus.textContent = "ESCANEANDO QR...";
    } else {
      // Regresar el teléfono al estado normal
      qrIdleContent.classList.remove("hidden");
      qrActiveContent.classList.add("hidden");
      btnPhoneConfirmPayment.classList.add("hidden");
    }
  }

  // 4. Teclado Físico del POS
  document.querySelectorAll(".key-digit").forEach(btn => {
    btn.addEventListener("click", () => {
      const key = btn.getAttribute("data-key");
      if (rawAmount === "0" || rawAmount === "") {
        rawAmount = key;
      } else {
        if (rawAmount.length < 9) {
          rawAmount += key;
        }
      }
      updateAmountDisplay();
    });
  });

  btnKeyClear.addEventListener("click", () => {
    if (rawAmount.length > 1) {
      rawAmount = rawAmount.slice(0, -1);
    } else {
      rawAmount = "0";
    }
    updateAmountDisplay();
  });

  btnKeyCancel.addEventListener("click", () => {
    rawAmount = "0";
    updateAmountDisplay();
    lcdStatus.textContent = "CANCELADO";
    setTimeout(() => {
      lcdStatus.textContent = "LISTO PARA COBRAR";
    }, 1200);
  });

  // 5. Procesamiento de Pago
  btnKeyEnter.addEventListener("click", () => executePayment());
  btnPhoneConfirmPayment.addEventListener("click", () => executePayment("QR"));

  async function executePayment(overrideMethod = null) {
    const method = overrideMethod || currentMethod;
    const amountNum = parseInt(rawAmount, 10);

    if (isNaN(amountNum) || amountNum <= 0) {
      lcdStatus.textContent = "MONTO INVÁLIDO";
      return;
    }

    if (!selectedCard) {
      lcdStatus.textContent = "SELECCIONE TARJETA";
      return;
    }

    lcdStatus.textContent = "PROCESANDO (MTI 0200)...";
    btnKeyEnter.disabled = true;
    if (btnPhoneConfirmPayment) btnPhoneConfirmPayment.disabled = true;

    try {
      const res = await fetch("/api/sale", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          amount: amountNum,
          method: method,
          card_id: selectedCard.id,
          pin: selectedCard.pin,
          scenario: timeoutModeActive ? "TIMEOUT" : "NORMAL"
        })
      });

      const data = await res.json();
      btnKeyEnter.disabled = false;
      if (btnPhoneConfirmPayment) btnPhoneConfirmPayment.disabled = false;

      if (data.is_timeout) {
        lcdStatus.textContent = "TIMEOUT: REVERSA ENVIADA";
        if (data.receipt || data.terminal_record) {
          ticketBody.textContent = data.receipt || JSON.stringify(data.terminal_record, null, 2);
        }
        showPushNotification(`⚠️ Error de red en el POS: Reversa automática aplicada.`);
      } else if (data.success) {
        lcdStatus.textContent = `APROBADA AUT:${data.auth_code}`;
        if (data.receipt) {
          ticketBody.textContent = data.receipt;
        }
        showPushNotification(`Compra aprobada por Gs. ${formatGs(amountNum)} en Supermercado Central.`);
      } else {
        lcdStatus.textContent = `RECHAZADA: ${data.message || "DENEGADA"}`;
        if (data.receipt) {
          ticketBody.textContent = data.receipt;
        }
        showPushNotification(`Transacción denegada: ${data.message || "Fondos insuficientes"}`);
      }

      // Refrescar saldos de tarjetas
      await loadInitialData();

    } catch (err) {
      btnKeyEnter.disabled = false;
      if (btnPhoneConfirmPayment) btnPhoneConfirmPayment.disabled = false;
      lcdStatus.textContent = "FALLO DE SISTEMA";
      console.error(err);
    }
  }

  function showPushNotification(text) {
    pushMessage.textContent = text;
    phonePush.classList.remove("hidden");
    setTimeout(() => {
      phonePush.classList.add("hidden");
    }, 4500);
  }

  // 6. Arrancar Recibo Térmico
  btnTearTicket.addEventListener("click", () => {
    ticketBody.textContent = `========================================\n       TERMINAL DE COBRO LISTA\n========================================\nRecibo arrancado. Listo para el siguiente cobro.`;
  });

  // 7. Cierre de Lote del POS (MTI 0500)
  btnPosCloseBatch.addEventListener("click", async () => {
    lcdStatus.textContent = "CERRANDO LOTE (0500)...";
    try {
      const res = await fetch("/api/batch/close", { method: "POST" });
      const data = await res.json();
      if (data.success) {
        lcdStatus.textContent = `LOTE #${data.closed_batch_number} CERRADO`;
        if (data.receipt) {
          ticketBody.textContent = data.receipt;
        }
        await loadInitialData();
      } else {
        lcdStatus.textContent = "ERROR AL CERRAR LOTE";
      }
    } catch (err) {
      lcdStatus.textContent = "ERROR CONEXIÓN";
      console.error(err);
    }
  });

  // 8. Toggle Modo Timeout
  btnToggleTimeout.addEventListener("click", () => {
    timeoutModeActive = !timeoutModeActive;
    if (timeoutModeActive) {
      lblTimeoutStatus.textContent = "ON (420)";
      lblTimeoutStatus.style.color = "#f59e0b";
      btnToggleTimeout.style.borderColor = "#f59e0b";
      lcdStatus.textContent = "MODO: FORZAR TIMEOUT";
    } else {
      lblTimeoutStatus.textContent = "OFF";
      lblTimeoutStatus.style.color = "#94a3b8";
      btnToggleTimeout.style.borderColor = "#334155";
      lcdStatus.textContent = "MODO NORMAL";
    }
  });

  // Inicio
  updateAmountDisplay();
  loadInitialData();
});
