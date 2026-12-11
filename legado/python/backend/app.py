"""
app.py - Servidor Flask y API REST para PayOS v5.0
Simulador Didáctico de Pagos Electrónicos e ISO-8583
"""

import os
import sys
from flask import Flask, render_template, jsonify, request, send_from_directory

# Asegurar importación de módulos backend
BASE_DIR = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
if BASE_DIR not in sys.path:
    sys.path.insert(0, BASE_DIR)

from backend.models import PaymentMethod
from backend.processor_switch import ProcessorSwitch
from backend.pos_terminal import POSTerminal

app = Flask(
    __name__,
    template_folder=os.path.join(BASE_DIR, "templates"),
    static_folder=os.path.join(BASE_DIR, "static")
)

# Instancias compartidas del sistema
switch = ProcessorSwitch()
terminal = POSTerminal(switch)

@app.route("/")
def index():
    return render_template("index.html")

@app.route("/api/status", methods=["GET"])
def get_status():
    """Retorna el estado de la terminal y del switch."""
    term_status = terminal.get_terminal_status()
    return jsonify({
        "success": True,
        "terminal": term_status,
        "cards": switch.get_cards()
    })

@app.route("/api/cards", methods=["GET"])
def get_cards():
    return jsonify({
        "success": True,
        "cards": switch.get_cards()
    })

@app.route("/api/cards/update", methods=["POST"])
def update_card():
    data = request.json or {}
    card_id = data.get("card_id")
    balance = data.get("balance")
    credit_limit = data.get("credit_limit")
    pin = data.get("pin")
    is_active = data.get("is_active")

    updated = switch.update_card(card_id, balance, credit_limit, pin, is_active)
    if updated:
        return jsonify({"success": True, "card": updated})
    return jsonify({"success": False, "message": "Tarjeta no encontrada"}), 404

@app.route("/api/sale", methods=["POST"])
def execute_sale():
    """
    Ejecuta una venta en la terminal.
    Parámetros JSON:
    - amount (float)
    - method ('CHIP', 'CONTACTLESS', 'BANDA', 'QR')
    - card_id (str)
    - pin (str, opcional)
    - scenario ('NORMAL', 'TIMEOUT', 'DUPLICATE')
    """
    data = request.json or {}
    try:
        amount = float(data.get("amount", 0.0))
    except (ValueError, TypeError):
        return jsonify({"success": False, "message": "Importe inválido"}), 400

    method_str = data.get("method", "CHIP").upper()
    card_id = data.get("card_id")
    pin = data.get("pin")
    scenario = data.get("scenario", "NORMAL").upper()

    card = next((c for c in switch.get_cards() if c["id"] == card_id), None)
    if not card:
        return jsonify({"success": False, "message": "Tarjeta seleccionada no válida"}), 400

    # Mapeo de enum
    method_map = {
        "CHIP": PaymentMethod.CHIP,
        "CONTACTLESS": PaymentMethod.CONTACTLESS,
        "BANDA": PaymentMethod.BANDA,
        "QR": PaymentMethod.QR
    }
    method_enum = method_map.get(method_str, PaymentMethod.CHIP)

    result = terminal.process_sale(
        amount=amount,
        method=method_enum,
        card_data=card,
        pin=pin,
        test_scenario=scenario
    )

    return jsonify(result)

@app.route("/api/void", methods=["POST"])
def void_sale():
    """Anulación manual solicitada por el cajero (MTI 0400)."""
    data = request.json or {}
    stan = data.get("stan")
    rrn = data.get("rrn")
    reason = data.get("reason", "ANULACION_MANUAL_CAJERO")

    if not stan or not rrn:
        return jsonify({"success": False, "message": "Faltan parámetros STAN o RRN"}), 400

    result = terminal.void_transaction(stan, rrn, reason)
    return jsonify(result)

@app.route("/api/batch/close", methods=["POST"])
def close_batch():
    """Cierre operativo de lote de la terminal (MTI 0500)."""
    result = terminal.close_batch()
    return jsonify(result)

@app.route("/api/settlement", methods=["POST"])
def execute_settlement():
    """
    Compensación y Liquidación centralizada en el procesador (Clearing & Settlement).
    Calcula comisiones MDR y neto a transferir a la cuenta del comercio.
    """
    data = request.json or {}
    batch_num = int(data.get("batch_number", terminal.current_batch - 1))
    
    if batch_num <= 0:
        batch_num = terminal.current_batch

    result = switch.reconcile_and_settle(batch_num)
    return jsonify(result)

@app.route("/api/transactions", methods=["GET"])
def get_transactions():
    """Retorna el historial completo de transacciones."""
    return jsonify({
        "success": True,
        "terminal_transactions": terminal.terminal_transactions,
        "switch_transactions": switch.transactions_history
    })

@app.route("/api/settlements", methods=["GET"])
def get_settlements():
    """Retorna los reportes de liquidación emitidos por el procesador."""
    return jsonify({
        "success": True,
        "settlements": switch.settlement_reports
    })

if __name__ == "__main__":
    port = int(os.environ.get("PORT", 5000))
    print(f"\n=======================================================")
    print(f"🚀 PayOS v5.0 iniciado con éxito")
    print(f"📌 Servidor web en ejecución: http://127.0.0.1:{port}")
    print(f"=======================================================\n")
    app.run(host="127.0.0.1", port=port, debug=False)

