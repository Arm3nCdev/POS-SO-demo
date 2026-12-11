"""
app.py - Punto de entrada principal para PayOS v5.0
"""
import os
import sys

# Añadir directorio actual al path
sys.path.insert(0, os.path.abspath(os.path.dirname(__file__)))

from backend.app import app

if __name__ == "__main__":
    port = int(os.environ.get("PORT", 5000))
    print(f"\n=======================================================")
    print(f"🚀 PayOS v5.0 - Servidor Python Didáctico")
    print(f"📌 Abre tu navegador en: http://127.0.0.1:{port}")
    print(f"=======================================================\n")
    app.run(host="127.0.0.1", port=port, debug=False)

