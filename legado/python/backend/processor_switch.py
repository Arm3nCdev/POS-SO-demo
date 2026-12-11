"""
processor_switch.py - Switch Transaccional, Enrutamiento Adquirente y Compensación
PayOS v5.0 - Simulador Didáctico de Pagos Electrónicos

CONCEPTOS DIDÁCTICOS CLAVE:
1. AUTORIZACIÓN: Reserva en tiempo real del saldo o línea de crédito. NO liquida dinero líquido.
2. REVERSA (MTI 0420 / 0400): Deshace la retención previa cuando hay un timeout técnico o anulación inmediata.
3. CIERRE OPERATIVO DEL POS (MTI 0500): Corte de lote del comercio que totaliza ventas del turno.
4. COMPENSACIÓN Y LIQUIDACIÓN (Clearing & Settlement): Proceso centralizado posterior donde se cruzan
   cuentas, se aplican comisiones (MDR) y se transfieren fondos interbancarios reales (T+1 / T+2).
5. VALIDACIÓN EMV: El Banco Emisor (no el POS) es quien valida la autenticidad del ARQC (Tag 9F26)
   en su módulo criptográfico HSM.
"""

import time
import random
import hashlib
from datetime import datetime
from backend.models import TransactionStatus, SAMPLE_CARDS, COMMERCE_CONFIG
from backend.iso8583 import build_iso_0210, build_iso_0510, build_iso_0420

class ProcessorSwitch:
    def __init__(self):
        # Base de datos en memoria para el simulador
        self.cards = {c["id"]: dict(c) for c in SAMPLE_CARDS}
        self.processed_requests = {} # Idempotencia: {idempotency_key: response_data}
        self.transactions_history = []
        self.settlement_reports = [] # Reportes de compensación y liquidación
        self.active_holds = {} # Retenciones temporales por STAN:RRN

    def get_cards(self):
        return list(self.cards.values())

    def update_card(self, card_id, balance=None, credit_limit=None, pin=None, is_active=None):
        if card_id in self.cards:
            if balance is not None:
                self.cards[card_id]["balance"] = float(balance)
            if credit_limit is not None:
                self.cards[card_id]["credit_limit"] = float(credit_limit)
            if pin is not None:
                self.cards[card_id]["pin"] = str(pin)
            if is_active is not None:
                self.cards[card_id]["is_active"] = bool(is_active)
            return self.cards[card_id]
        return None

    def route_and_authorize(self, iso_request, card_id, pin_entered, simulated_latency_sec=0.2, force_failure=None):
        """
        Enruta y procesa una solicitud de autorización financiera (MTI 0200).
        Soporta simulación de:
        - Timeout de red (force_failure == 'TIMEOUT')
        - Mensaje duplicado (force_failure == 'DUPLICATE')
        - Fondos insuficientes, PIN erróneo, etc.
        """
        stan = iso_request.get("Field 11 (STAN)")
        rrn = iso_request.get("Field 37 (RRN)")
        terminal_id = iso_request.get("Field 41 (Terminal ID)")
        amount = float(iso_request.get("Field 4 (Amount)")) / 1.0 # Guaraníes
        pan_masked = iso_request.get("Field 2 (PAN Masked)")
        entry_mode = iso_request.get("Field 22 (POS Entry Mode)")
        batch_num = int(iso_request.get("Field 60 (Batch Number)", 1))

        idempotency_key = f"{terminal_id}_{stan}_{rrn}"

        # 1. Detección de Mensajes Duplicados / Idempotencia
        if force_failure == "DUPLICATE" or idempotency_key in self.processed_requests:
            cached_resp = self.processed_requests.get(idempotency_key)
            if cached_resp:
                return cached_resp, "DUPLICATE_CACHED"
            # Si se forzó prueba de duplicado sin previo registro:
            iso_resp = build_iso_0210(iso_request, response_code="94")
            return {
                "success": False,
                "status": TransactionStatus.RECHAZADA,
                "iso_response": iso_resp,
                "reason": "Mensaje duplicado detectado (Código 94)",
                "tx_id": f"TX-{stan}-{rrn}"
            }, "DUPLICATE_REJECTED"

        # Simular latencia de red si aplica
        if simulated_latency_sec > 0:
            time.sleep(simulated_latency_sec)

        # 2. Simulación de Timeout de Red
        if force_failure == "TIMEOUT":
            # El autorizador no responde dentro del tiempo límite
            return {
                "success": False,
                "status": TransactionStatus.TIMEOUT_REVERSADA,
                "reason": "Timeout de comunicación: el switch no recibió respuesta a tiempo",
                "stan": stan,
                "rrn": rrn,
                "is_timeout": True
            }, "TIMEOUT"

        # 3. Enrutamiento según BIN de la Tarjeta
        card = self.cards.get(card_id)
        if not card or not card.get("is_active"):
            iso_resp = build_iso_0210(iso_request, response_code="05")
            res = {
                "success": False,
                "status": TransactionStatus.RECHAZADA,
                "iso_response": iso_resp,
                "reason": "Tarjeta inactiva o rechazada por el emisor (Código 05)",
                "tx_id": f"TX-{stan}-{rrn}"
            }
            self.processed_requests[idempotency_key] = res
            return res, "DECLINED"

        # 4. Validación Criptográfica en el Banco Emisor (NO en el POS)
        # ACLARACIÓN DIDÁCTICA:
        # El POS envía el Tag 9F26 (ARQC) dentro del Campo 55. El Emisor valida el criptograma en su HSM.
        emv_arpc = None
        if "Field 55 (EMV Data)" in iso_request:
            # Emisor genera el ARPC (Tag 91) como confirmación criptográfica
            emv_arpc = hashlib.sha256(f"{card['pan']}{amount}{stan}".encode()).hexdigest()[:16].upper()

        # 5. Validación de PIN (si aplica)
        if pin_entered is not None and str(pin_entered) != str(card.get("pin")):
            iso_resp = build_iso_0210(iso_request, response_code="55")
            res = {
                "success": False,
                "status": TransactionStatus.RECHAZADA,
                "iso_response": iso_resp,
                "reason": "Clave PIN incorrecta (Código 55)",
                "tx_id": f"TX-{stan}-{rrn}"
            }
            self.processed_requests[idempotency_key] = res
            return res, "DECLINED"

        # 6. Validación de Fondos / Límite de Crédito en el Emisor
        card_type = card.get("type")
        auth_approved = False

        if card_type == "CREDIT":
            limit = card.get("credit_limit", 0.0)
            used = card.get("credit_used", 0.0)
            if (used + amount) <= limit:
                card["credit_used"] += amount
                auth_approved = True
            else:
                resp_code = "51" # Fondos insuficientes / Límite excedido
        else: # DEBIT o QR
            bal = card.get("balance", 0.0)
            if bal >= amount:
                card["balance"] -= amount
                auth_approved = True
            else:
                resp_code = "51"

        if not auth_approved:
            iso_resp = build_iso_0210(iso_request, response_code="51")
            res = {
                "success": False,
                "status": TransactionStatus.RECHAZADA,
                "iso_response": iso_resp,
                "reason": "Fondos insuficientes o cupo excedido (Código 51)",
                "tx_id": f"TX-{stan}-{rrn}"
            }
            self.processed_requests[idempotency_key] = res
            return res, "DECLINED"

        # 7. APROBACIÓN FINANCIERA (MTI 0210 / Código 00)
        auth_code = f"{random.randint(100000, 999999)}"
        iso_resp = build_iso_0210(iso_request, response_code="00", auth_code=auth_code, emv_arpc=emv_arpc)

        tx_record = {
            "tx_id": f"TX-{stan}-{rrn}",
            "stan": stan,
            "rrn": rrn,
            "terminal_id": terminal_id,
            "batch_number": batch_num,
            "card_id": card_id,
            "card_label": card.get("label"),
            "masked_pan": pan_masked,
            "card_type": card_type,
            "issuer": card.get("issuer"),
            "amount": amount,
            "status": TransactionStatus.AUTORIZADA,
            "auth_code": auth_code,
            "timestamp": datetime.now().strftime("%Y-%m-%d %H:%M:%S"),
            "iso_request": iso_request,
            "iso_response": iso_resp,
            "emv_arpc": emv_arpc
        }

        # Guardar en retenciones activas para posibles reversas
        self.active_holds[f"{stan}:{rrn}"] = {
            "card_id": card_id,
            "card_type": card_type,
            "amount": amount,
            "tx_record": tx_record
        }

        self.transactions_history.append(tx_record)
        res = {
            "success": True,
            "status": TransactionStatus.AUTORIZADA,
            "auth_code": auth_code,
            "iso_response": iso_resp,
            "tx_record": tx_record,
            "message": "Transacción autorizada con éxito (Código 00)"
        }
        self.processed_requests[idempotency_key] = res
        return res, "APPROVED"

    def process_reversal(self, iso_reversal_request):
        """
        Procesa una reversa técnica por timeout (MTI 0420) o anulación manual (MTI 0400).
        Libera inmediatamente la retención de saldo o cupo en el banco emisor.
        """
        orig_stan = iso_reversal_request.get("Field 11 (Original STAN)")
        orig_rrn = iso_reversal_request.get("Field 37 (Original RRN)")
        mti = iso_reversal_request.get("MTI")

        hold_key = f"{orig_stan}:{orig_rrn}"
        hold = self.active_holds.get(hold_key)

        if hold:
            card_id = hold["card_id"]
            card_type = hold["card_type"]
            amount = hold["amount"]
            card = self.cards.get(card_id)

            # Restituir saldo o cupo crediticio
            if card:
                if card_type == "CREDIT":
                    card["credit_used"] = max(0.0, card.get("credit_used", 0.0) - amount)
                else:
                    card["balance"] = card.get("balance", 0.0) + amount

            # Actualizar estado de la transacción en historial
            new_status = TransactionStatus.TIMEOUT_REVERSADA if mti == "0420" else TransactionStatus.ANULADA_MANUAL
            hold["tx_record"]["status"] = new_status
            del self.active_holds[hold_key]

            return {
                "success": True,
                "reversal_processed": True,
                "status": new_status,
                "message": f"Reversa {'automática por timeout' if mti == '0420' else 'manual'} procesada. Fondos liberados en el emisor.",
                "iso_reversal": iso_reversal_request
            }

        return {
            "success": True,
            "reversal_processed": True,
            "status": TransactionStatus.TIMEOUT_REVERSADA,
            "message": "Reversa registrada (la transacción no había alcanzado a reservar fondos).",
            "iso_reversal": iso_reversal_request
        }

    def process_terminal_batch_close(self, iso_0500_request):
        """
        CIERRE OPERATIVO DEL POS (MTI 0500):
        Recibe los totales de control de la terminal y cierra el lote operativo en el switch.
        """
        batch_num = int(iso_0500_request.get("Field 60 (Batch Number)", 1))
        
        # Marcar las transacciones activas de ese lote como LOTE_CERRADO
        closed_count = 0
        for tx in self.transactions_history:
            if tx.get("batch_number") == batch_num and tx.get("status") == TransactionStatus.AUTORIZADA:
                tx["status"] = TransactionStatus.LOTE_CERRADO
                closed_count += 1

        iso_0510 = build_iso_0510(iso_0500_request, response_code="00")
        return {
            "success": True,
            "batch_number": batch_num,
            "closed_transactions": closed_count,
            "iso_response": iso_0510,
            "message": f"Cierre operativo de lote #{batch_num} confirmado en el procesador."
        }

    def reconcile_and_settle(self, batch_num):
        """
        COMPENSACIÓN Y LIQUIDACIÓN INTERBANCARIA (Clearing & Settlement):
        Proceso centralizado y posterior al cierre operativo de la terminal.
        El procesador:
        1. Cruza las operaciones registradas contra los bancos emisores.
        2. Aplica la tasa de descuento mercantil (MDR: ej. 2.5% crédito, 1.2% débito).
        3. Calcula el importe neto líquido a transferir a la cuenta bancaria del comercio.
        4. Emite el informe de liquidación oficial (Fecha Valor T+1).
        """
        eligible_txs = [
            tx for tx in self.transactions_history
            if tx.get("batch_number") == batch_num and tx.get("status") in [TransactionStatus.LOTE_CERRADO, TransactionStatus.AUTORIZADA]
        ]

        if not eligible_txs:
            return {
                "success": False,
                "message": f"No hay transacciones aprobadas en el lote #{batch_num} para compensar y liquidar."
            }

        total_gross = 0.0
        total_mdr_fee = 0.0
        cleared_items = []

        for tx in eligible_txs:
            amt = tx["amount"]
            # Tasa de descuento: 2.5% crédito, 1.2% débito
            rate = 0.025 if tx["card_type"] == "CREDIT" else 0.012
            fee = round(amt * rate, 2)
            net = amt - fee

            total_gross += amt
            total_mdr_fee += fee

            # Actualizar estado a CONCILIADA
            tx["status"] = TransactionStatus.CONCILIADA

            cleared_items.append({
                "tx_id": tx["tx_id"],
                "card_type": tx["card_type"],
                "issuer": tx["issuer"],
                "gross_amount": amt,
                "mdr_fee": fee,
                "net_amount": net
            })

        total_net = total_gross - total_mdr_fee
        report_id = f"SETTLE-B{batch_num}-{datetime.now().strftime('%Y%m%d%H%M')}"
        settle_report = {
            "settlement_id": report_id,
            "batch_number": batch_num,
            "processed_at": datetime.now().strftime("%Y-%m-%d %H:%M:%S"),
            "value_date": "T+1 (Próximo día hábil)",
            "transactions_count": len(cleared_items),
            "total_gross_amount": total_gross,
            "total_processor_mdr": total_mdr_fee,
            "total_net_payable": total_net,
            "items": cleared_items,
            "clearing_house": "Cámara de Compensación Electrónica / Bancard Clearing"
        }

        self.settlement_reports.append(settle_report)
        return {
            "success": True,
            "settlement_report": settle_report,
            "message": f"Compensación y liquidación completada para el lote #{batch_num}. Importe neto liquidable: {total_net:,.0f} Gs."
        }

