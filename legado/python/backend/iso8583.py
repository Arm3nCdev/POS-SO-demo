"""
iso8583.py - Constructor y Analizador Didáctico de Tramas Financieras ISO-8583
PayOS v5.0 - Simulador Didáctico de Pagos Electrónicos

NOTA EDUCATIVA CLAVE:
ISO-8583 es el estándar internacional de mensajería para sistemas de tarjetas y cajeros.
Una trama se compone de:
1. MTI (Message Type Identifier): 4 dígitos que definen la naturaleza del mensaje.
   - 0200: Solicitud de autorización de compra (POS ➔ Procesador/Emisor).
   - 0210: Respuesta de autorización (Emisor ➔ POS).
   - 0400: Solicitud de reversa/anulación manual (POS ➔ Emisor).
   - 0420: Aviso de reversa técnica automática por timeout o fallo de impresión (POS ➔ Emisor).
   - 0430: Respuesta a aviso de reversa (Emisor ➔ POS).
   - 0500: Solicitud de cierre operativo de lote de la terminal (POS ➔ Procesador).
   - 0510: Respuesta de cierre de lote (Procesador ➔ POS).
2. Bitmap: Mapa de bits que indica la presencia de cada campo.
3. Data Elements (Campos de datos normalizados del 1 al 128).
"""

from datetime import datetime

RESPONSE_CODES = {
    "00": "APROBADA - Transacción autorizada exitosamente",
    "05": "RECHAZADA - Contactar al banco emisor (Do Not Honor)",
    "51": "RECHAZADA - Fondos insuficientes / Límite de crédito excedido",
    "54": "RECHAZADA - Tarjeta vencida",
    "55": "RECHAZADA - Clave PIN incorrecta",
    "68": "RECHAZADA - Timeout en comunicación con el emisor",
    "91": "RECHAZADA - Banco emisor no disponible o fuera de línea",
    "94": "RECHAZADA - Mensaje o transacción duplicada",
    "96": "RECHAZADA - Error en switch de procesamiento"
}

def format_amount_iso(amount):
    """Convierte un monto flotante a formato ISO de 12 dígitos (sin punto decimal)."""
    # En Guaraníes no hay centavos, en USD serían centavos. Modelamos 12 dígitos numéricos.
    cents = int(round(amount))
    return f"{cents:012d}"

def parse_iso_amount(raw_amount_str):
    """Parsea el monto de 12 dígitos a float."""
    try:
        return float(raw_amount_str)
    except (ValueError, TypeError):
        return 0.0

def build_iso_0200(pan_masked, processing_code, amount, stan, rrn, pos_entry_mode, terminal_id, merchant_id, batch_num, emv_tags=None, pin_block=None):
    """
    Construye una trama ISO-8583 MTI 0200 (Solicitud de Autorización Financiera).
    
    ACLARACIÓN CRÍTICA SOBRE EMV (Campo 55):
    El POS únicamente lee los datos del chip de la tarjeta (incluyendo el criptograma ARQC Tag 9F26)
    y los empaqueta en el Campo 55. El POS NO PUEDE VALIDAR la autenticidad financiera del ARQC por sí solo,
    ya que no posee la Clave Maestra del Emisor (IMK). La validación del criptograma es responsabilidad
    EXCLUSIVA del Banco Emisor a través de su Hardware Security Module (HSM).
    """
    now = datetime.now()
    fields = {
        "MTI": "0200",
        "Field 2 (PAN Masked)": pan_masked,
        "Field 3 (Processing Code)": processing_code, # 000000 = Crédito, 200000 = Débito, 280000 = QR
        "Field 4 (Amount)": format_amount_iso(amount),
        "Field 11 (STAN)": f"{stan:06d}",
        "Field 12 (Local Time)": now.strftime("%H%M%S"),
        "Field 13 (Local Date)": now.strftime("%m%d"),
        "Field 22 (POS Entry Mode)": pos_entry_mode, # 051=Chip, 071=NFC, 021=Banda, 031=QR
        "Field 37 (RRN)": str(rrn),
        "Field 41 (Terminal ID)": terminal_id,
        "Field 42 (Merchant ID)": merchant_id,
        "Field 49 (Currency Code)": "600", # PYG (Guaraní)
        "Field 60 (Batch Number)": f"{batch_num:06d}"
    }

    if pin_block:
        fields["Field 52 (PIN Block)"] = pin_block # Cifrado simulado DUKPT/AES-128

    if emv_tags:
        # Campo 55: Datos de circuito integrado EMV
        fields["Field 55 (EMV Data)"] = {
            "Tag 9F26 (ARQC)": emv_tags.get("9F26", "A1B2C3D4E5F60708"), # Criptograma de solicitud
            "Tag 9F27 (CID)": emv_tags.get("9F27", "80"), # Cryptogram Information Data
            "Tag 9F37 (Unpredictable Number)": emv_tags.get("9F37", "3F892B10"),
            "Tag 95 (Terminal Verification Results)": emv_tags.get("95", "0000000000"),
            "Tag 9B (Transaction Status Information)": emv_tags.get("9B", "E800"),
            "_nota_auditoria": "EMV Tag 9F26 viaja al emisor; el POS NO lo valida localmente."
        }

    return fields

def build_iso_0210(request_0200, response_code, auth_code=None, emv_arpc=None):
    """
    Construye la respuesta ISO-8583 MTI 0210 desde el Host Emisor/Switch.
    """
    now = datetime.now()
    fields = {
        "MTI": "0210",
        "Field 2 (PAN Masked)": request_0200.get("Field 2 (PAN Masked)"),
        "Field 3 (Processing Code)": request_0200.get("Field 3 (Processing Code)"),
        "Field 4 (Amount)": request_0200.get("Field 4 (Amount)"),
        "Field 11 (STAN)": request_0200.get("Field 11 (STAN)"),
        "Field 12 (Local Time)": now.strftime("%H%M%S"),
        "Field 13 (Local Date)": now.strftime("%m%d"),
        "Field 37 (RRN)": request_0200.get("Field 37 (RRN)"),
        "Field 38 (Auth Code)": auth_code if auth_code else "------",
        "Field 39 (Response Code)": response_code,
        "Field 39_Desc": RESPONSE_CODES.get(response_code, "Respuesta Desconocida"),
        "Field 41 (Terminal ID)": request_0200.get("Field 41 (Terminal ID)"),
        "Field 60 (Batch Number)": request_0200.get("Field 60 (Batch Number)")
    }

    if emv_arpc:
        # El emisor retorna el ARPC (Tag 91) confirmando que el ARQC fue válido
        fields["Field 55 (Issuer EMV Response)"] = {
            "Tag 91 (ARPC)": emv_arpc,
            "Tag 8A (Authorization Response Code)": "Z3" if response_code == "00" else "Z1"
        }

    return fields

def build_iso_0420(original_0200, reversal_reason="TIMEOUT_COMMUNICATION"):
    """
    Construye un aviso de reversa técnica automática (MTI 0420 - Reversal Advice).
    Se emite cuando la terminal no recibe respuesta dentro del tiempo límite (timeout)
    o cuando falla la impresión física del comprobante, para que el emisor libere
    la retención de fondos y no duplique el cobro al cliente.
    """
    now = datetime.now()
    return {
        "MTI": "0420",
        "Field 2 (PAN Masked)": original_0200.get("Field 2 (PAN Masked)"),
        "Field 3 (Processing Code)": original_0200.get("Field 3 (Processing Code)"),
        "Field 4 (Amount)": original_0200.get("Field 4 (Amount)"),
        "Field 11 (Original STAN)": original_0200.get("Field 11 (STAN)"),
        "Field 12 (Local Time)": now.strftime("%H%M%S"),
        "Field 13 (Local Date)": now.strftime("%m%d"),
        "Field 37 (Original RRN)": original_0200.get("Field 37 (RRN)"),
        "Field 39 (Reason Code)": "68" if reversal_reason == "TIMEOUT_COMMUNICATION" else "96",
        "Field 41 (Terminal ID)": original_0200.get("Field 41 (Terminal ID)"),
        "Field 42 (Merchant ID)": original_0200.get("Field 42 (Merchant ID)"),
        "Field 60 (Batch Number)": original_0200.get("Field 60 (Batch Number)"),
        "Field 90 (Original Data Elements)": f"MTI:0200|STAN:{original_0200.get('Field 11 (STAN)')}|DATE:{original_0200.get('Field 13 (Local Date)')}",
        "Field 100_Desc": f"REVERSA TÉCNICA AUTOMÁTICA ({reversal_reason})"
    }

def build_iso_0400(original_tx, reason="ANULACION_MANUAL_CAJERO"):
    """
    Construye una solicitud de anulación voluntaria por el cajero dentro del lote activo (MTI 0400).
    """
    now = datetime.now()
    req = original_tx.get("iso_request", {})
    return {
        "MTI": "0400",
        "Field 2 (PAN Masked)": req.get("Field 2 (PAN Masked)"),
        "Field 3 (Processing Code)": req.get("Field 3 (Processing Code)"),
        "Field 4 (Amount)": req.get("Field 4 (Amount)"),
        "Field 11 (Original STAN)": req.get("Field 11 (STAN)"),
        "Field 12 (Local Time)": now.strftime("%H%M%S"),
        "Field 13 (Local Date)": now.strftime("%m%d"),
        "Field 37 (Original RRN)": req.get("Field 37 (RRN)"),
        "Field 38 (Original Auth Code)": original_tx.get("auth_code", "000000"),
        "Field 41 (Terminal ID)": req.get("Field 41 (Terminal ID)"),
        "Field 60 (Batch Number)": req.get("Field 60 (Batch Number)"),
        "Field 90 (Original Data Elements)": f"MTI:0200|STAN:{req.get('Field 11 (STAN)')}",
        "Field 100_Desc": f"ANULACIÓN SOLICITADA POR USUARIO ({reason})"
    }

def build_iso_0500(terminal_id, merchant_id, batch_num, total_sales_count, total_sales_amount, total_voids_count, total_voids_amount):
    """
    Construye la trama de Cierre Operativo de Lote de la Terminal (MTI 0500 - Settlement Request).
    
    ACLARACIÓN CONCEPTUAL CLAVE:
    El MTI 0500 es el corte operativo de la terminal física (arqueo de lote del comercio).
    Notifica al procesador los totales acumulados durante el turno para cerrar el lote en el POS.
    La compensación interbancaria (Clearing) y la transferencia real de fondos (Settlement)
    se ejecutan posteriormente en los sistemas centrales del procesador y los bancos.
    """
    now = datetime.now()
    return {
        "MTI": "0500",
        "Field 11 (STAN)": f"{999999:06d}",
        "Field 12 (Local Time)": now.strftime("%H%M%S"),
        "Field 13 (Local Date)": now.strftime("%m%d"),
        "Field 41 (Terminal ID)": terminal_id,
        "Field 42 (Merchant ID)": merchant_id,
        "Field 60 (Batch Number)": f"{batch_num:06d}",
        "Field 62 (Batch Control Totals)": {
            "sales_count": total_sales_count,
            "sales_amount": format_amount_iso(total_sales_amount),
            "voids_count": total_voids_count,
            "voids_amount": format_amount_iso(total_voids_amount),
            "net_amount": format_amount_iso(total_sales_amount - total_voids_amount)
        },
        "Field 100_Desc": "CIERRE OPERATIVO DE LOTE DE LA TERMINAL POS"
    }

def build_iso_0510(request_0500, response_code="00"):
    """Respuesta de confirmación de cierre de lote por el procesador."""
    now = datetime.now()
    return {
        "MTI": "0510",
        "Field 11 (STAN)": request_0500.get("Field 11 (STAN)"),
        "Field 12 (Local Time)": now.strftime("%H%M%S"),
        "Field 13 (Local Date)": now.strftime("%m%d"),
        "Field 39 (Response Code)": response_code,
        "Field 39_Desc": "LOTE CONCILIADO EN PROCESADOR" if response_code == "00" else "DESCUADRE DE TOTALES",
        "Field 41 (Terminal ID)": request_0500.get("Field 41 (Terminal ID)"),
        "Field 60 (Batch Number)": request_0500.get("Field 60 (Batch Number)")
    }

