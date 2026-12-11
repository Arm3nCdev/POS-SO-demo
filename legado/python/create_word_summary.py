import os
import docx
from docx import Document
from docx.shared import Inches, Pt, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.oxml import parse_xml
from docx.oxml.ns import nsdecls

def set_cell_background(cell, fill_hex):
    tcPr = cell._tc.get_or_add_tcPr()
    shd = parse_xml(f'<w:shd {nsdecls("w")} w:fill="{fill_hex}"/>')
    tcPr.append(shd)

def set_cell_margins(cell, top=100, bottom=100, left=150, right=150):
    tcPr = cell._tc.get_or_add_tcPr()
    tcMar = parse_xml(
        f'<w:tcMar {nsdecls("w")}>'
        f'<w:top w:w="{top}" w:type="dxa"/>'
        f'<w:bottom w:w="{bottom}" w:type="dxa"/>'
        f'<w:left w:w="{left}" w:type="dxa"/>'
        f'<w:right w:w="{right}" w:type="dxa"/>'
        f'</w:tcMar>'
    )
    tcPr.append(tcMar)

def create_callout(doc, text, title="ACLARACIÓN CONCEPTUAL RIGUROSA", border_color="0284C7", bg_color="F0F9FF"):
    tbl = doc.add_table(rows=1, cols=1)
    tbl.alignment = WD_TABLE_ALIGNMENT.CENTER
    tbl.autofit = False
    tbl.columns[0].width = Inches(6.5)

    cell = tbl.cell(0, 0)
    set_cell_background(cell, bg_color)
    set_cell_margins(cell, top=140, bottom=140, left=200, right=180)

    tcPr = cell._tc.get_or_add_tcPr()
    borders = parse_xml(
        f'<w:tcBorders {nsdecls("w")}>'
        f'<w:top w:val="none"/>'
        f'<w:left w:val="single" w:sz="36" w:space="0" w:color="{border_color}"/>'
        f'<w:bottom w:val="none"/>'
        f'<w:right w:val="none"/>'
        f'</w:tcBorders>'
    )
    tcPr.append(borders)

    p = cell.paragraphs[0]
    p.paragraph_format.space_before = Pt(0)
    p.paragraph_format.space_after = Pt(4)
    run_t = p.add_run(f"📌 {title}: ")
    run_t.bold = True
    run_t.font.name = "Calibri"
    run_t.font.size = Pt(11)
    run_t.font.color.rgb = RGBColor(2, 132, 199)

    run_b = p.add_run(text)
    run_b.font.name = "Calibri"
    run_b.font.size = Pt(10.5)
    run_b.font.color.rgb = RGBColor(30, 41, 59)

    doc.add_paragraph().paragraph_format.space_after = Pt(6)

def build_docx():
    doc = Document()

    for sec in doc.sections:
        sec.top_margin = Inches(0.8)
        sec.bottom_margin = Inches(0.8)
        sec.left_margin = Inches(0.85)
        sec.right_margin = Inches(0.85)

    PRIMARY = RGBColor(30, 58, 138)
    SECONDARY = RGBColor(2, 132, 199)
    DARK = RGBColor(30, 41, 59)
    MUTED = RGBColor(100, 116, 139)
    GREEN = RGBColor(5, 150, 105)

    # Header Box
    header_tbl = doc.add_table(rows=1, cols=1)
    header_tbl.alignment = WD_TABLE_ALIGNMENT.CENTER
    header_tbl.columns[0].width = Inches(6.8)
    h_cell = header_tbl.cell(0, 0)
    set_cell_background(h_cell, "0F172A")
    set_cell_margins(h_cell, top=200, bottom=200, left=240, right=240)

    hp = h_cell.paragraphs[0]
    hp.paragraph_format.space_before = Pt(0)
    hp.paragraph_format.space_after = Pt(4)
    r_tag = hp.add_run("INFORME DE ARQUITECTURA TÉCNICA FINTECH • VERSIÓN 5.0\n")
    r_tag.font.name = "Calibri"
    r_tag.font.size = Pt(9.5)
    r_tag.font.color.rgb = RGBColor(56, 189, 248)
    r_tag.bold = True

    r_title = hp.add_run("PayOS: Simulador POS e ISO-8583 en Python\n")
    r_title.font.name = "Calibri"
    r_title.font.size = Pt(22)
    r_title.font.color.rgb = RGBColor(255, 255, 255)
    r_title.bold = True

    r_sub = hp.add_run("Backend en Python, Frontend HTML/CSS, Resiliencia ante Timeouts y Rigor Conceptual")
    r_sub.font.name = "Calibri"
    r_sub.font.size = Pt(11)
    r_sub.font.color.rgb = RGBColor(203, 213, 225)

    doc.add_paragraph().paragraph_format.space_after = Pt(12)

    # 1. ALCANCE Y CONTEXTO
    h1 = doc.add_paragraph()
    h1.paragraph_format.space_before = Pt(14)
    h1.paragraph_format.space_after = Pt(6)
    r1 = h1.add_run("1. Delimitación del Alcance y Propósito del Simulador")
    r1.font.name = "Calibri"
    r1.font.size = Pt(16)
    r1.font.color.rgb = PRIMARY
    r1.bold = True

    p_intro = doc.add_paragraph()
    p_intro.paragraph_format.line_spacing = 1.15
    p_intro.paragraph_format.space_after = Pt(8)
    p_intro.add_run(
        "PayOS v5.0 ha sido rediseñado completamente con backend en Python y frontend en HTML/CSS para priorizar "
        "la claridad conceptual, la facilidad de explicación técnica y el rigor financiero. Se eliminó la simulación ficticia "
        "de bajo nivel (drivers y kernel) para centrarse en lo verdaderamente relevante: la máquina de estados de los pagos, "
        "el estándar internacional ISO-8583 y el manejo de fallos de red reales (timeouts con reversa técnica automática y deduplicación)."
    )

    create_callout(
        doc,
        "El POS NO valida la autenticidad financiera del criptograma EMV (ARQC Tag 9F26) por sí solo. "
        "La terminal únicamente lee el chip y empaqueta el tag en el Campo 55 de la trama ISO-8583. "
        "Es el Banco Emisor, mediante su módulo criptográfico HSM, quien valida el ARQC y emite la respuesta ARPC.",
        title="ACLARACIÓN CRÍTICA SOBRE EMV"
    )

    # 2. LOS 4 PROCESOS FINANCIEROS
    h2 = doc.add_paragraph()
    h2.paragraph_format.space_before = Pt(14)
    h2.paragraph_format.space_after = Pt(6)
    r2 = h2.add_run("2. Diferenciación Rigurosa de Conceptos FinTech")
    r2.font.name = "Calibri"
    r2.font.size = Pt(16)
    r2.font.color.rgb = PRIMARY
    r2.bold = True

    fintech_concepts = [
        ("Autorización (MTI 0200 / 0210):", " Consulta síncrona en tiempo real al banco emisor. Bloquea o retiene temporalmente el saldo o cupo crediticio. NO transfiere dinero real en ese momento."),
        ("Reversa Técnica por Timeout (MTI 0420):", " Mensaje automático (Reversal Advice) emitido por la terminal si no recibe respuesta oportuna del autorizador. Libera la reserva para evitar cobros dobles al cliente."),
        ("Anulación Manual (MTI 0400):", " Reversa voluntaria solicitada por el cajero dentro del lote activo del mismo día antes del corte de caja."),
        ("Cierre Operativo de Lote (MTI 0500):", " Arqueo de turno que realiza el comercio en la terminal POS. Totaliza compras y anulaciones locales y cierra el lote del dispositivo."),
        ("Compensación y Liquidación (Clearing & Settlement):", " Proceso centralizado y posterior (T+1) ejecutado entre el procesador adquirente y los bancos. Cruza las operaciones de todos los comercios, descuenta la tasa MDR (comisión mercantil) y efectúa la transferencia interbancaria real de fondos.")
    ]

    for c_title, c_desc in fintech_concepts:
        bp = doc.add_paragraph(style='List Bullet')
        bp.paragraph_format.space_before = Pt(2)
        bp.paragraph_format.space_after = Pt(3)
        r_bt = bp.add_run(c_title)
        r_bt.bold = True
        r_bt.font.color.rgb = DARK
        r_bx = bp.add_run(c_desc)
        r_bx.font.color.rgb = DARK

    # 3. IMÁGENES
    doc.add_page_break()
    h3 = doc.add_paragraph()
    h3.paragraph_format.space_before = Pt(12)
    h3.paragraph_format.space_after = Pt(6)
    r3 = h3.add_run("3. Diagramas de Arquitectura y Flujo Transaccional")
    r3.font.name = "Calibri"
    r3.font.size = Pt(16)
    r3.font.color.rgb = PRIMARY
    r3.bold = True

    if os.path.exists("pos_flujo_transaccional.png"):
        p_cap1 = doc.add_paragraph()
        p_cap1.paragraph_format.space_before = Pt(6)
        p_cap1.paragraph_format.space_after = Pt(2)
        r_c1 = p_cap1.add_run("Figura 1: Enrutamiento Dual ISO-8583 y Flujo de Contingencias")
        r_c1.bold = True
        r_c1.font.color.rgb = PRIMARY
        r_c1.font.size = Pt(11)

        p_pic1 = doc.add_paragraph()
        p_pic1.alignment = WD_ALIGN_PARAGRAPH.CENTER
        p_pic1.paragraph_format.space_after = Pt(4)
        run_pic1 = p_pic1.add_run()
        run_pic1.add_picture("pos_flujo_transaccional.png", width=Inches(6.4))

    if os.path.exists("pos_ecosistema_modulos.png"):
        p_cap2 = doc.add_paragraph()
        p_cap2.paragraph_format.space_before = Pt(6)
        p_cap2.paragraph_format.space_after = Pt(2)
        r_c2 = p_cap2.add_run("Figura 2: Componentes del Sistema PayOS v5.0 en Python")
        r_c2.bold = True
        r_c2.font.color.rgb = PRIMARY
        r_c2.font.size = Pt(11)

        p_pic2 = doc.add_paragraph()
        p_pic2.alignment = WD_ALIGN_PARAGRAPH.CENTER
        p_pic2.paragraph_format.space_after = Pt(4)
        run_pic2 = p_pic2.add_run()
        run_pic2.add_picture("pos_ecosistema_modulos.png", width=Inches(6.4))

    # 4. TABLA DE MÓDULOS DEL PROYECTO
    h4 = doc.add_paragraph()
    h4.paragraph_format.space_before = Pt(14)
    h4.paragraph_format.space_after = Pt(6)
    r4 = h4.add_run("4. Estructura de Componentes en Python")
    r4.font.name = "Calibri"
    r4.font.size = Pt(16)
    r4.font.color.rgb = PRIMARY
    r4.bold = True

    mod_data = [
        ("Componente", "Tecnología", "Responsabilidad Principal"),
        ("app.py", "Python / Flask", "Servidor HTTP y API REST para comunicar la web con los módulos."),
        ("backend/models.py", "Python Enum", "Definición formal de la máquina de estados y base de datos simulada."),
        ("backend/iso8583.py", "Python", "Parser y constructor de tramas ISO-8583 (0200, 0210, 0400, 0420, 0500, 0510)."),
        ("backend/pos_terminal.py", "Python", "Lógica de la terminal: cobros, detección de timeout, reversa 0420 y corte de lote."),
        ("backend/processor_switch.py", "Python", "Switch transaccional: enrutamiento, validación emisor, deduplicación y liquidación MDR."),
        ("templates/index.html", "HTML5", "Interfaz con terminal POS, simulador smartphone QR, laboratorio QA y auditoría."),
        ("static/css/style.css", "CSS3 Moderno", "Diseño responsivo, limpio y temático para presentación académica."),
        ("static/js/app.js", "Vanilla JS", "Interactividad, llamadas API, visor modal ISO y notificaciones push."),
        ("run.bat", "Windows Batch", "Lanzador de un solo clic que inicia el servidor y abre el navegador.")
    ]

    tbl = doc.add_table(rows=len(mod_data), cols=3)
    tbl.alignment = WD_TABLE_ALIGNMENT.CENTER
    tbl.autofit = False
    col_w = [Inches(2.0), Inches(1.5), Inches(3.0)]

    for row_idx, row in enumerate(mod_data):
        for col_idx, text in enumerate(row):
            c = tbl.cell(row_idx, col_idx)
            c.width = col_w[col_idx]
            p = c.paragraphs[0]
            p.paragraph_format.space_before = Pt(3)
            p.paragraph_format.space_after = Pt(3)
            run = p.add_run(text)
            run.font.name = "Calibri"

            if row_idx == 0:
                set_cell_background(c, "1E3A8A")
                set_cell_margins(c, top=100, bottom=100, left=80, right=80)
                run.bold = True
                run.font.color.rgb = RGBColor(255, 255, 255)
                run.font.size = Pt(10)
            else:
                bg = "F8FAFC" if row_idx % 2 == 1 else "FFFFFF"
                set_cell_background(c, bg)
                set_cell_margins(c, top=60, bottom=60, left=80, right=80)
                run.font.size = Pt(9.5)
                if col_idx == 0:
                    run.bold = True
                    run.font.color.rgb = DARK
                elif col_idx == 1:
                    run.font.color.rgb = SECONDARY
                else:
                    run.font.color.rgb = DARK

    # 5. FEEDBACK Y GUÍA PARA LA DEFENSA
    h5 = doc.add_paragraph()
    h5.paragraph_format.space_before = Pt(14)
    h5.paragraph_format.space_after = Pt(6)
    r5 = h5.add_run("5. Feedback y Recomendaciones para la Exposición")
    r5.font.name = "Calibri"
    r5.font.size = Pt(16)
    r5.font.color.rgb = PRIMARY
    r5.bold = True

    feedback_points = [
        ("Simplicidad que Enaltece la Explicación: ", "Al migrar a Python estándar y HTML/CSS, el código es directo y fácil de seguir línea por línea. Cualquier evaluador puede inspeccionar `iso8583.py` o `pos_terminal.py` y entender de inmediato la lógica financiera sin perderse en complejidades de emulación de hardware."),
        ("Demostración de Resiliencia en Vivo: ", "Durante la exposición, muestra el escenario de 'Forzar Timeout'. Ver cómo el sistema automáticamente emite el MTI 0420 (Reversal Advice) y descongela el saldo demuestra que entiendes los problemas reales del ecosistema transaccional."),
        ("Claridad en el Cierre vs Liquidación: ", "Enfatiza al profesor que el cierre del POS (MTI 0500) es únicamente el corte local del comercio, y que la transferencia de fondos real se ejecuta en el proceso de compensación (Settlement) que simula el switch calculando el MDR.")
    ]

    for f_title, f_desc in feedback_points:
        bp = doc.add_paragraph(style='List Bullet')
        bp.paragraph_format.space_before = Pt(2)
        bp.paragraph_format.space_after = Pt(3)
        r_ft = bp.add_run(f_title)
        r_ft.bold = True
        r_ft.font.color.rgb = GREEN
        r_fx = bp.add_run(f_desc)
        r_fx.font.color.rgb = DARK

    output_filename = "Resumen_PayOS_POS.docx"
    doc.save(output_filename)
    print(f"Documento Word actualizado con éxito: {output_filename}")

if __name__ == "__main__":
    build_docx()
