import os
from PIL import Image, ImageDraw, ImageFont

# Helper to load fonts safely
def get_font(size, bold=False):
    font_paths = [
        "C:/Windows/Fonts/segoeuib.ttf" if bold else "C:/Windows/Fonts/segoeui.ttf",
        "C:/Windows/Fonts/arialbd.ttf" if bold else "C:/Windows/Fonts/arial.ttf",
        "C:/Windows/Fonts/calibrib.ttf" if bold else "C:/Windows/Fonts/calibri.ttf",
    ]
    for fp in font_paths:
        if os.path.exists(fp):
            try:
                return ImageFont.truetype(fp, size)
            except Exception:
                pass
    return ImageFont.load_default()

def draw_rounded_rect(draw, bbox, radius, fill, outline=None, width=1):
    draw.rounded_rectangle(bbox, radius=radius, fill=fill, outline=outline, width=width)

def generate_image_1(output_path="pos_flujo_transaccional.png"):
    W, H = 1200, 700
    img = Image.new("RGB", (W, H), "#0f172a") # Slate 900
    draw = ImageDraw.Draw(img)

    # Header Card
    draw_rounded_rect(draw, (30, 25, W - 30, 110), 12, fill="#1e293b", outline="#334155", width=2)
    f_title = get_font(26, bold=True)
    f_subtitle = get_font(15, bold=False)
    draw.text((50, 40), "PayOS v4.2 - FLUJO TRANSACCIONAL & ENRUTAMIENTO DUAL", fill="#38bdf8", font=f_title)
    draw.text((50, 75), "Simulación de Enrutamiento Financiero Bancario  (Contextualizado Bancard / Dinelco / SIPAP)", fill="#94a3b8", font=f_subtitle)

    # 3 Transaction Tracks
    tracks = [
        {
            "num": "1",
            "title": "VENTA TARJETA CRÉDITO (Red Procesadora Adquirente)",
            "color_tag": "#0284c7",
            "bg": "#13233b",
            "border": "#1e3a8a",
            "steps": [
                ("1. POS Terminal", "Chip / NFC / Banda\nCaptura datos EMV"),
                ("2. Criptografía HSM", "DUKPT + PIN Block\nClave por transacción"),
                ("3. Red Procesadora", "Bancard / Dinelco\nTrama MTI 0200"),
                ("4. Banco Emisor", "Consulta línea crédito\nRespuesta MTI 0210"),
                ("5. Aprobación", "Impresión de Voucher\nComercio + Cliente")
            ]
        },
        {
            "num": "2",
            "title": "VENTA TARJETA DÉBITO (Red Interbancaria Directa)",
            "color_tag": "#059669",
            "bg": "#112a2a",
            "border": "#064e3b",
            "steps": [
                ("1. POS Terminal", "Chip + PIN Obligatorio\nLectura ISO-7816"),
                ("2. Criptografía HSM", "Cifrado PIN AES-128\nSin texto plano"),
                ("3. Switch Bancario", "Enrutamiento directo\nsin pasar por adquirente"),
                ("4. Banco Emisor", "Débito inmediato\nen cuenta bancaria"),
                ("5. Aprobación", "Saldo debitado\nVoucher emitido")
            ]
        },
        {
            "num": "3",
            "title": "PAGO QR DINÁMICO (Circuito Móvil Inmediato SIPAP / SPI)",
            "color_tag": "#9333ea",
            "bg": "#22193b",
            "border": "#581c87",
            "steps": [
                ("1. Pantalla POS", "Proyección QR EMVCo\nCon monto dinámico"),
                ("2. Smartphone App", "Escaneo con cámara\nen app del banco"),
                ("3. Servidor SPI/SIPAP", "Validación instantánea\nde fondos en banco"),
                ("4. Webhook en vivo", "Notificación push\ny aviso al POS"),
                ("5. Conciliación", "Aprobación al instante\nsin tarjeta física")
            ]
        }
    ]

    f_track_num = get_font(14, bold=True)
    f_track_title = get_font(16, bold=True)
    f_step_title = get_font(13, bold=True)
    f_step_desc = get_font(11, bold=False)
    f_arrow = get_font(18, bold=True)

    y_start = 130
    track_h = 150
    spacing = 20

    for i, t in enumerate(tracks):
        y = y_start + i * (track_h + spacing)
        # Background card
        draw_rounded_rect(draw, (30, y, W - 30, y + track_h), 12, fill=t["bg"], outline=t["border"], width=2)
        
        # Track Header Tag
        draw_rounded_rect(draw, (50, y + 15, 75, y + 38), 6, fill=t["color_tag"])
        draw.text((58, y + 17), f"RAIL {t['num']}", fill="#ffffff", font=f_track_num)
        draw.text((88, y + 17), t["title"], fill="#f8fafc", font=f_track_title)

        # Draw 5 steps inside
        step_w = 195
        step_h = 75
        step_y = y + 55
        x_start = 50

        for s_idx, (st_name, st_desc) in enumerate(t["steps"]):
            sx = x_start + s_idx * (step_w + 35)
            # Step box
            draw_rounded_rect(draw, (sx, step_y, sx + step_w, step_y + step_h), 8, fill="#1e293b", outline="#334155", width=1)
            # Accent bar top of step box
            draw_rounded_rect(draw, (sx, step_y, sx + step_w, step_y + 4), 2, fill=t["color_tag"])
            
            draw.text((sx + 10, step_y + 10), st_name, fill="#38bdf8" if i==0 else ("#34d399" if i==1 else "#c084fc"), font=f_step_title)
            
            # Multi-line desc
            lines = st_desc.split("\n")
            for l_idx, line in enumerate(lines):
                draw.text((sx + 10, step_y + 32 + l_idx * 16), line, fill="#cbd5e1", font=f_step_desc)

            # Arrow between steps
            if s_idx < 4:
                ax = sx + step_w + 10
                draw.text((ax, step_y + 24), "➔", fill="#64748b", font=f_arrow)

    # Footer banner
    draw_rounded_rect(draw, (30, H - 55, W - 30, H - 15), 8, fill="#1e293b", outline="#334155", width=1)
    f_footer = get_font(12, bold=False)
    draw.text((50, H - 42), "⚡ Seguridad Integrada: DUKPT Key Management | Store & Forward (Modo Offline) | Reversas MTI 0400 | Arqueo MTI 0500", fill="#38bdf8", font=f_footer)

    img.save(output_path, quality=95)
    print(f"Generated {output_path}")

def generate_image_2(output_path="pos_ecosistema_modulos.png"):
    W, H = 1200, 700
    img = Image.new("RGB", (W, H), "#0f172a") # Slate 900
    draw = ImageDraw.Draw(img)

    # Header Card
    draw_rounded_rect(draw, (30, 25, W - 30, 110), 12, fill="#1e293b", outline="#334155", width=2)
    f_title = get_font(26, bold=True)
    f_subtitle = get_font(15, bold=False)

    # 4 Quadrants / Cards
    cards = [
        {
            "tag": "HARDWARE (HAL)",
            "tag_color": "#0284c7",
            "title": "Terminal Física & Dispositivos",
            "bg": "#13233b",
            "border": "#1e3a8a",
            "items": [
                "• Lector de Chip ",
                "• Antena Contactless NFC",
                "• Lector Lateral de Banda Magnética",
                "• Teclado Matricial físico",
            ]
        },
        {
            "tag": "CRIPTOGRAFÍA & SEGURIDAD",
            "tag_color": "#d97706",
            "title": "Seguridad Bancaria & Resiliencia",
            "bg": "#2b1c0e",
            "border": "#78350f",
        },
        {
            "tag_color": "#2563eb",
            "title": "Protocolos Financieros & Auditoría",
            "bg": "#141c38",
            "border": "#1d4ed8",
            "items": [
                "• Cierre diario de caja con conciliación y balance cuadrado.",
                "• Historial inmutable de auditoría transaccional."
            ]
        },
        {
            "title": "Laboratorio de Pruebas & Móvil",
            "bg": "#0e2b20",
            "border": "#065f46",
            "items": [
                "• Simulador interactivo de Smartphone con App Bancaria.",
                "• Flujo QR bidireccional en tiempo real",
                "• Edición en caliente de tarjetas (saldo, límites de crédito).",
                "• Inyección de fallas: Fondos insuficientes (51), Clave mala (55).",
                "• Simulación de latencia (80ms Fibra, 300ms 4G, 1500ms 3G).",
            ]
        }
    ]

    card_w = 550
    card_h = 245
    xs = [30, 620]
    ys = [135, 400]

    f_tag = get_font(12, bold=True)
    f_card_title = get_font(16, bold=True)
    f_item = get_font(12, bold=False)

    for idx, c in enumerate(cards):
        cx = xs[idx % 2]
        cy = ys[idx // 2]

        draw_rounded_rect(draw, (cx, cy, cx + card_w, cy + card_h), 12, fill=c["bg"], outline=c["border"], width=2)

        # Tag
        draw_rounded_rect(draw, (cx + 20, cy + 15, cx + 180, cy + 36), 5, fill=c["tag_color"])
        draw.text((cx + 26, cy + 18), c["tag"], fill="#ffffff", font=f_tag)

        # Title
        draw.text((cx + 20, cy + 45), c["title"], fill="#f8fafc", font=f_card_title)
        draw.line([(cx + 20, cy + 72), (cx + card_w - 20, cy + 72)], fill="#334155", width=1)

        # Items
        for it_idx, item in enumerate(c["items"]):
            draw.text((cx + 20, cy + 82 + it_idx * 25), item, fill="#e2e8f0", font=f_item)

    # Footer banner
    draw_rounded_rect(draw, (30, H - 42, W - 30, H - 12), 6, fill="#1e293b", outline="#334155", width=1)
    f_footer = get_font(12, bold=False)

    img.save(output_path, quality=95)
    print(f"Generated {output_path}")

if __name__ == "__main__":
    generate_image_1()
    generate_image_2()

