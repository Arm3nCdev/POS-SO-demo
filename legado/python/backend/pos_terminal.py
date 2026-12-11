"""
pos_terminal.py - Lógica de Negocio de la Terminal de Cobro (POS)
PayOS v5.0 - Simulador Didáctico de Pagos Electrónicos

ALCANCE DEL SIMULADOR:
Este módulo simula la lógica de aplicación de un terminal POS comercial:
- Captura de importes y selección de medio de cobro.
- Empaquetado de tramas ISO-8583 (MTI 0200, 0400, 0420, 0500).
- Manejo formal de Timeouts mediante Reversas Automáticas (MTI 0420).
- Cierre operativo de lote (separado de la conciliación bancaria).
- Generación de comprobantes térmicos para el cliente y el comercio.
"""

import time
import random
from datetime import datetime
from backend.models import TransactionStatus, PaymentMethod, BatchStatus, COMMERCE_CONFIG
from backend.iso8583 import (
    build_iso_0200,
    build_iso_0420,
    build_iso_0400,
    build_iso_0500,
    format_amount_iso
)

class POSTerminal:
    def __init__(self, processor_switch):
        self.switch = processor_switch
        self.terminal_id = COMMERCE_CONFIG["terminal_id"]
        self.merchant_id = COMMERCE_CONFIG["merchant_id"]
        self.merchant_name = COMMERCE_CONFIG["merchant_name"]
        self.currency_symbol = COMMERCE_CONFIG["currency_symbol"]
        
        self.current_batch = 1
        self.stan_counter = 100
        self.batch_status = BatchStatus.ABIERTO
        self.terminal_transactions = []
        self.last_receipt = None

    def _next_stan(self):
        self.stan_counter += 1
        if self.stan_counter > 999999:
            self.stan_counter = 1
        return self.stan_counter

    def _generate_rrn(self, stan):
        # Retrieval Reference Number: 12 caracteres basados en fecha juliana y STAN
        now = datetime.now()
        julian_day = now.strftime("%j")[-1] # Último dígito del día del año
        hour = now.strftime("%H")
        return f"{julian_day}{hour}{stan:06d}{random.randint(10, 99)}"

    def get_terminal_status(self):
        """Retorna el estado operativo actual de la terminal."""
        active_txs = [tx for tx in self.terminal_transactions if tx.get("batch_number") == self.current_batch]
        sales = [tx for tx in active_txs if tx.get("status") == TransactionStatus.AUTORIZADA]
        voids = [tx for tx in active_txs if tx.get("status") == TransactionStatus.ANULADA_MANUAL]

        total_sales_amt = sum(tx["amount"] for tx in sales)
        total_voids_amt = sum(tx["amount"] for tx in voids)

        return {
            "terminal_id": self.terminal_id,
            "merchant_name": self.merchant_name,
            "current_batch": self.current_batch,
            "batch_status": self.batch_status,
            "current_stan": self.stan_counter,
            "active_batch_summary": {
                "sales_count": len(sales),
                "sales_amount": total_sales_amt,
                "voids_count": len(voids),
                "voids_amount": total_voids_amt,
                "net_amount": total_sales_amt - total_voids_amt
            },
            "last_receipt": self.last_receipt
        }

    def process_sale(self, amount, method, card_data, pin=None, test_scenario="NORMAL"):
        """
        Ejecuta el flujo completo de una venta en la terminal.
        test_scenario puede ser:
        - 'NORMAL': Proceso estándar
        - 'TIMEOUT': Simula caída de comunicación y genera reversa técnica automática MTI 0420
        - 'DUPLICATE': Simula reintento con mensaje duplicado
        """
        if amount <= 0:
            return {"success": False, "message": "El importe debe ser mayor a 0"}

        stan = self._next_stan()
        rrn = self._generate_rrn(stan)

        # Mapeo de POS Entry Mode
        entry_modes = {
            PaymentMethod.CHIP: "051", # Chip EMV con PIN
            PaymentMethod.CONTACTLESS: "071", # NFC Contactless
            PaymentMethod.BANDA: "021", # Banda magnética
            PaymentMethod.QR: "031" # Código QR dinámico
        }
        pos_entry_mode = entry_modes.get(method, "051")

        # Mapeo de Processing Code
        is_credit = card_data.get("type") == "CREDIT"
        if method == PaymentMethod.QR:
            proc_code = "280000" # Pago QR Directo Cuenta
        elif is_credit:
            proc_code = "000000" # Compra Crédito
        else:
            proc_code = "200000" # Compra Débito

        # Datos EMV simulados (ARQC Tag 9F26)
        # ACLARACIÓN DIDÁCTICA:
        # El POS empaqueta el Tag 9F26 pero NO puede validar si es auténtico; lo delega al emisor.
        emv_tags = None
        if method in [PaymentMethod.CHIP, PaymentMethod.CONTACTLESS]:
            emv_tags = {
                "9F26": f"{random.randint(10000000, 99999999):X}{random.randint(10000000, 99999999):X}", # ARQC
                "9F27": "80",
                "9F37": f"{random.randint(10000000, 99999999):X}", # Unpredictable Number
                "95": "0000000000",
                "9B": "E800"
            }

        # Cifrado de PIN Block simulado (AES-128 / DUKPT)
        pin_block = None
        if pin:
            pin_block = f"DUKPT-PINBLOCK-{hash(str(pin) + str(stan)) % 100000000:08d}"

        # 1. Construir Trama ISO-8583 MTI 0200
        iso_0200 = build_iso_0200(
            pan_masked=card_data.get("masked_pan"),
            processing_code=proc_code,
            amount=amount,
            stan=stan,
            rrn=rrn,
            pos_entry_mode=pos_entry_mode,
            terminal_id=self.terminal_id,
            merchant_id=self.merchant_id,
            batch_num=self.current_batch,
            emv_tags=emv_tags,
            pin_block=pin_block
        )

        # Registro preliminar en la terminal
        terminal_record = {
            "tx_id": f"TX-{stan}-{rrn}",
            "stan": stan,
            "rrn": rrn,
            "batch_number": self.current_batch,
            "amount": amount,
            "method": method,
            "card_id": card_data.get("id"),
            "card_label": card_data.get("label"),
            "masked_pan": card_data.get("masked_pan"),
            "card_type": card_data.get("type"),
            "issuer": card_data.get("issuer"),
            "status": TransactionStatus.ENVIADA,
            "timestamp": datetime.now().strftime("%Y-%m-%d %H:%M:%S"),
            "iso_request": iso_0200,
            "iso_response": None
        }

        # 2. Transmisión al Switch / Procesador
        force_fail = None
        if test_scenario == "TIMEOUT":
            force_fail = "TIMEOUT"
        elif test_scenario == "DUPLICATE":
            force_fail = "DUPLICATE"

        result, reason_tag = self.switch.route_and_authorize(
            iso_request=iso_0200,
            card_id=card_data.get("id"),
            pin_entered=pin,
            simulated_latency_sec=0.15,
            force_failure=force_fail
        )

        # 3. MANEJO DE TIMEOUT CON REVERSA AUTOMÁTICA (MTI 0420)
        if reason_tag == "TIMEOUT" or result.get("is_timeout"):
            # Ocurrió un timeout: la terminal no recibió respuesta a tiempo
            terminal_record["status"] = TransactionStatus.TIMEOUT_REVERSADA
            
            # Emitir Reversal Advice MTI 0420
            iso_0420 = build_iso_0420(iso_0200, reversal_reason="TIMEOUT_COMMUNICATION")
            reversal_res = self.switch.process_reversal(iso_0420)

            terminal_record["iso_reversal"] = iso_0420
            terminal_record["reversal_message"] = reversal_res.get("message")
            self.terminal_transactions.append(terminal_record)

            # Generar comprobante de aviso de reversa técnica
            self.last_receipt = self._build_ticket(terminal_record, title="COMPROBANTE DE REVERSA POR TIMEOUT", approved=False)

            return {
                "success": False,
                "is_timeout": True,
                "status": TransactionStatus.TIMEOUT_REVERSADA,
                "message": "ERROR DE COMUNICACIÓN (TIMEOUT): La terminal no recibió respuesta en el tiempo límite. Se emitió automáticamente una Reversa Técnica (ISO-8583 MTI 0420) al procesador para liberar cualquier retención indebida.",
                "iso_request": iso_0200,
                "iso_reversal": iso_0420,
                "terminal_record": terminal_record
            }

        # 4. MANEJO DE RESPUESTA APROBADA O RECHAZADA
        terminal_record["iso_response"] = result.get("iso_response")
        terminal_record["status"] = result.get("status")
        terminal_record["auth_code"] = result.get("auth_code")

        self.terminal_transactions.append(terminal_record)

        if result.get("success"):
            # Generar voucher térmico
            self.last_receipt = self._build_ticket(terminal_record, title="COMPROBANTE DE VENTA", approved=True)
            return {
                "success": True,
                "status": TransactionStatus.AUTORIZADA,
                "auth_code": result.get("auth_code"),
                "message": result.get("message"),
                "iso_request": iso_0200,
                "iso_response": result.get("iso_response"),
                "terminal_record": terminal_record,
                "receipt": self.last_receipt
            }
        else:
            self.last_receipt = self._build_ticket(terminal_record, title="TRANSACCIÓN DENEGADA", approved=False)
            return {
                "success": False,
                "status": TransactionStatus.RECHAZADA,
                "message": result.get("reason", "Transacción rechazada"),
                "iso_request": iso_0200,
                "iso_response": result.get("iso_response"),
                "terminal_record": terminal_record,
                "receipt": self.last_receipt
            }

    def void_transaction(self, stan, rrn, reason="ANULACION_MANUAL_CAJERO"):
        """
        Ejecuta una anulación manual solicitada por el cajero dentro del lote activo (MTI 0400).
        """
        # Buscar transacción en el lote activo
        tx = next((t for t in self.terminal_transactions if str(t.get("stan")) == str(stan) and str(t.get("rrn")) == str(rrn)), None)
        
        if not tx:
            return {"success": False, "message": "Transacción no encontrada en el registro de la terminal"}

        if tx.get("batch_number") != self.current_batch:
            return {"success": False, "message": "No se puede anular: la transacción pertenece a un lote anterior ya cerrado"}

        if tx.get("status") != TransactionStatus.AUTORIZADA:
            return {"success": False, "message": f"Solo se pueden anular transacciones con estado AUTORIZADA (Estado actual: {tx.get('status')})"}

        # Construir y enviar trama MTI 0400
        iso_0400 = build_iso_0400(tx, reason=reason)
        rev_res = self.switch.process_reversal(iso_0400)

        tx["status"] = TransactionStatus.ANULADA_MANUAL
        tx["iso_void_request"] = iso_0400

        self.last_receipt = self._build_ticket(tx, title="COMPROBANTE DE ANULACIÓN", approved=True, is_void=True)

        return {
            "success": True,
            "status": TransactionStatus.ANULADA_MANUAL,
            "message": "Transacción anulada exitosamente en el procesador. Fondos restituidos.",
            "iso_void_request": iso_0400,
            "receipt": self.last_receipt
        }

    def close_batch(self):
        """
        CIERRE OPERATIVO DE LA TERMINAL POS (MTI 0500):
        Corta el lote en la terminal, totaliza las compras y anulaciones y transmite el MTI 0500.
        
        NOTA DIDÁCTICA:
        Este proceso cierra el turno en el comercio. La liquidación monetaria a la cuenta bancaria
        la ejecuta el procesador de forma independiente mediante su ciclo de compensación (Settlement).
        """
        active_txs = [tx for tx in self.terminal_transactions if tx.get("batch_number") == self.current_batch]
        sales = [tx for tx in active_txs if tx.get("status") == TransactionStatus.AUTORIZADA]
        voids = [tx for tx in active_txs if tx.get("status") == TransactionStatus.ANULADA_MANUAL]

        sales_amt = sum(tx["amount"] for tx in sales)
        voids_amt = sum(tx["amount"] for tx in voids)

        # Construir trama ISO MTI 0500
        iso_0500 = build_iso_0500(
            terminal_id=self.terminal_id,
            merchant_id=self.merchant_id,
            batch_num=self.current_batch,
            total_sales_count=len(sales),
            total_sales_amount=sales_amt,
            total_voids_count=len(voids),
            total_voids_amount=voids_amt
        )

        # Enviar al switch
        res_switch = self.switch.process_terminal_batch_close(iso_0500)

        batch_closed_num = self.current_batch
        self.current_batch += 1 # Incrementar para el siguiente turno

        # Generar comprobante impreso de cierre de lote
        receipt_text = f"""
========================================
     {self.merchant_name}
     CIERRE OPERATIVO DE TERMINAL
========================================
TERMINAL: {self.terminal_id}
COMERCIO: {self.merchant_id}
LOTE CERRADO: #{batch_closed_num:06d}
NUEVO LOTE ACTIVO: #{self.current_batch:06d}
FECHA/HORA: {datetime.now().strftime("%d/%m/%Y %H:%M:%S")}
----------------------------------------
RESUMEN DE OPERACIONES DEL TURNO:
  COMPRAS APROBADAS:  {len(sales):3d}  {self.currency_symbol} {sales_amt:12,.0f}
  ANULACIONES:        {len(voids):3d}  {self.currency_symbol} {voids_amt:12,.0f}
----------------------------------------
  TOTAL NETO DECLARADO:  {self.currency_symbol} {(sales_amt - voids_amt):12,.0f}
----------------------------------------
TRAMA ISO-8583 MTI 0500 TRANSMITIDA
RESPUESTA PROCESADOR: {res_switch.get('iso_response', {}).get('Field 39_Desc')}

* AVISO TÉCNICO: Este comprobante certifica
el arqueo local del POS. La compensación y
liquidación bancaria es gestionada por el
procesador central con fecha valor T+1.
========================================
"""
        self.last_receipt = receipt_text.strip()

        return {
            "success": True,
            "closed_batch_number": batch_closed_num,
            "new_batch_number": self.current_batch,
            "iso_request": iso_0500,
            "iso_response": res_switch.get("iso_response"),
            "summary": {
                "sales_count": len(sales),
                "sales_amount": sales_amt,
                "voids_count": len(voids),
                "voids_amount": voids_amt,
                "net_amount": sales_amt - voids_amt
            },
            "receipt": self.last_receipt,
            "message": f"Cierre operativo de lote #{batch_closed_num} realizado con éxito."
        }

    def _build_ticket(self, tx, title="COMPROBANTE DE VENTA", approved=True, is_void=False):
        """Genera el texto formateado para la impresora térmica de 58 mm."""
        card_type_desc = "CRÉDITO" if tx.get("card_type") == "CREDIT" else "DÉBITO"
        auth_str = tx.get("auth_code") or "------"
        status_line = "APROBADA" if approved else ("ANULADA" if is_void else "RECHAZADA")

        ticket = f"""
========================================
     {self.merchant_name}
        TERMINAL ELECTRÓNICA
========================================
TERMINAL: {self.terminal_id}  LOTE: #{tx.get('batch_number'):06d}
STAN: {tx.get('stan'):06d}     RRN: {tx.get('rrn')}
FECHA: {tx.get('timestamp')}
----------------------------------------
INSTRUMENTO: {tx.get('card_label')}
TARJETA:     {tx.get('masked_pan')}
MODALIDAD:   {tx.get('method')} ({card_type_desc})
BANCO:       {tx.get('issuer')}
----------------------------------------
IMPORTE TOTAL:      {self.currency_symbol} {tx.get('amount'):,.0f}
----------------------------------------
ESTADO:             {status_line}
CÓDIGO AUTORIZACIÓN: {auth_str}
TRAMA ISO-8583:     MTI 0210 / 00
----------------------------------------
* COPIA CLIENTE *
Conserve su comprobante para reclamos
========================================
"""
        return ticket.strip()

