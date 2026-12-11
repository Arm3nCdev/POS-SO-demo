"""
models.py - Modelos de Datos, Estados de Transacción y Base de Datos Simulada
PayOS v5.0 - Simulador Didáctico de Pagos Electrónicos e ISO-8583
"""

from enum import Enum
import time
import hashlib

class TransactionStatus(str, Enum):
    """
    Máquina de estados formal de una transacción de pago:
    - INICIADA: Datos capturados en terminal.
    - ENVIADA: Trama ISO-8583 MTI 0200 transmitida hacia el switch adquirente.
    - AUTORIZADA: Aprobada por el emisor (MTI 0210 / Código 00). Cupo/saldo retenido temporalmente.
    - RECHAZADA: Denegada por el emisor (MTI 0210 / Fondos 51, PIN 55, Tarjeta bloqueada, etc.).
    - TIMEOUT_REVERSADA: Sin respuesta oportuna; reversa automática MTI 0420 enviada y procesada.
    - ANULADA_MANUAL: Anulación voluntaria solicitada por el cajero dentro del lote activo (MTI 0400).
    - LOTE_CERRADO: Transacción consolidada en el corte operativo de la terminal (MTI 0500).
    - CONCILIADA: Liquidada contablemente entre procesador y bancos en la cámara de compensación.
    """
    INICIADA = "INICIADA"
    ENVIADA = "ENVIADA"
    AUTORIZADA = "AUTORIZADA"
    RECHAZADA = "RECHAZADA"
    TIMEOUT_REVERSADA = "TIMEOUT_REVERSADA"
    ANULADA_MANUAL = "ANULADA_MANUAL"
    LOTE_CERRADO = "LOTE_CERRADO"
    CONCILIADA = "CONCILIADA"

class PaymentMethod(str, Enum):
    CHIP = "CHIP"
    CONTACTLESS = "CONTACTLESS"
    BANDA = "BANDA"
    QR = "QR"

class BatchStatus(str, Enum):
    ABIERTO = "ABIERTO"
    CERRADO = "CERRADO"

# Base de datos simulada de tarjetas para pruebas didácticas
SAMPLE_CARDS = [
    {
        "id": "card_visa_cred",
        "label": "Visa Clásica (Crédito)",
        "pan": "4532789012345678",
        "masked_pan": "4532-78**-****-5678",
        "bin": "453278",
        "type": "CREDIT",
        "issuer": "Banco Familiar",
        "network": "Visa",
        "holder": "CARLOS GOMEZ",
        "expiry": "12/28",
        "pin": "1234",
        "credit_limit": 5000000.0,
        "credit_used": 750000.0,
        "balance": 0.0,
        "is_active": True
    },
    {
        "id": "card_mc_deb",
        "label": "Mastercard Débito (Cuenta Sueldo)",
        "pan": "5412349876543210",
        "masked_pan": "5412-34**-****-3210",
        "bin": "541234",
        "type": "DEBIT",
        "issuer": "Banco Continental",
        "network": "Mastercard",
        "holder": "MARIA LOPEZ",
        "expiry": "08/29",
        "pin": "4321",
        "credit_limit": 0.0,
        "credit_used": 0.0,
        "balance": 1800000.0, # Guaraníes disponibles en cuenta
        "is_active": True
    },
    {
        "id": "card_visa_deb_pobre",
        "label": "Visa Débito (Fondos Insuficientes)",
        "pan": "4020112233445566",
        "masked_pan": "4020-11**-****-5566",
        "bin": "402011",
        "type": "DEBIT",
        "issuer": "Banco Itaú",
        "network": "Visa",
        "holder": "JUAN PEREZ",
        "expiry": "04/27",
        "pin": "1111",
        "credit_limit": 0.0,
        "credit_used": 0.0,
        "balance": 15000.0, # Solo 15.000 Gs
        "is_active": True
    }
]

# Datos del comercio / terminal
COMMERCE_CONFIG = {
    "merchant_id": "MID-PY-77890",
    "merchant_name": "SUPERMERCADO CENTRAL S.A.",
    "terminal_id": "TID-0042",
    "city": "ASUNCION",
    "country_code": "600", # Paraguay
    "currency_code": "600", # Guaraníes (PYG)
    "currency_symbol": "Gs."
}

