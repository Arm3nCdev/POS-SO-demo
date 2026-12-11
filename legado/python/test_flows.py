"""
test_flows.py - Verificación automatizada de flujos transaccionales
"""
import sys
import os

from backend.models import PaymentMethod, TransactionStatus
from backend.processor_switch import ProcessorSwitch
from backend.pos_terminal import POSTerminal

def run_tests():
    print("Iniciando pruebas de validación FinTech...")
    switch = ProcessorSwitch()
    terminal = POSTerminal(switch)

    card = switch.get_cards()[0] # Visa Crédito
    card_deb = switch.get_cards()[1] # MC Débito

    # 1. Pago normal con Chip (MTI 0200 / 0210)
    print("\n--- Test 1: Venta normal con Chip ---")
    res1 = terminal.process_sale(amount=100000, method=PaymentMethod.CHIP, card_data=card, pin="1234", test_scenario="NORMAL")
    assert res1["success"] is True, "Venta normal falló"
    assert res1["status"] == TransactionStatus.AUTORIZADA
    print(f"OK: Venta aprobada con Código de Autorización {res1['auth_code']}")

    # 2. Timeout de red y Reversa Automática (MTI 0420)
    print("\n--- Test 2: Timeout de Red con Reversa Automática (MTI 0420) ---")
    res2 = terminal.process_sale(amount=50000, method=PaymentMethod.CONTACTLESS, card_data=card, pin="1234", test_scenario="TIMEOUT")
    assert res2["success"] is False, "Debió fallar por timeout"
    assert res2["is_timeout"] is True
    assert res2["status"] == TransactionStatus.TIMEOUT_REVERSADA
    assert "iso_reversal" in res2, "No se generó la trama MTI 0420"
    assert res2["iso_reversal"]["MTI"] == "0420"
    print("OK: Timeout detectado y trama MTI 0420 emitida y procesada exitosamente")

    # 3. Anulación manual por cajero (MTI 0400)
    print("\n--- Test 3: Anulación manual en lote activo (MTI 0400) ---")
    stan1 = res1["terminal_record"]["stan"]
    rrn1 = res1["terminal_record"]["rrn"]
    res3 = terminal.void_transaction(stan1, rrn1)
    assert res3["success"] is True, "Anulación manual falló"
    assert res3["status"] == TransactionStatus.ANULADA_MANUAL
    assert res3["iso_void_request"]["MTI"] == "0400"
    print("OK: Anulación manual MTI 0400 procesada y fondos restituidos")

    # 4. Pago con Débito
    print("\n--- Test 4: Venta con Débito ---")
    bal_before = card_deb["balance"]
    res4 = terminal.process_sale(amount=80000, method=PaymentMethod.CHIP, card_data=card_deb, pin="4321", test_scenario="NORMAL")
    assert res4["success"] is True
    assert card_deb["balance"] == bal_before - 80000
    print(f"OK: Débito aprobado. Nuevo saldo: {card_deb['balance']}")

    # 5. Cierre Operativo de Lote en Terminal (MTI 0500)
    print("\n--- Test 5: Cierre Operativo de Lote (MTI 0500) ---")
    res5 = terminal.close_batch()
    assert res5["success"] is True
    assert res5["closed_batch_number"] == 1
    assert res5["new_batch_number"] == 2
    assert res5["iso_request"]["MTI"] == "0500"
    print(f"OK: Cierre operativo de lote 1 completado. Nuevo lote activo: 2")

    # 6. Compensación y Liquidación Centralizada (Clearing & Settlement)
    print("\n--- Test 6: Compensación y Liquidación en el Switch ---")
    res6 = switch.reconcile_and_settle(batch_num=1)
    assert res6["success"] is True
    settle = res6["settlement_report"]
    assert settle["transactions_count"] > 0
    assert settle["total_net_payable"] > 0
    print(f"OK: Liquidación completada. Bruto: Gs. {settle['total_gross_amount']:,.0f} | Comisión MDR: Gs. {settle['total_processor_mdr']:,.0f} | Neto Liquidable (T+1): Gs. {settle['total_net_payable']:,.0f}")

    print("\n==========================================")
    print("🎉 TODAS LAS PRUEBAS PASARON EXITOSAMENTE")
    print("==========================================")

if __name__ == "__main__":
    run_tests()

