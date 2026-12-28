#!/usr/bin/env python3
"""Sai com 0 se alguma pergunta ainda não tem resposta para o pedido de hoje, com 1 se está tudo respondido. Uso: falta.py pedidos.json respostas.json"""
import json, sys
from pathlib import Path

dados = json.loads(Path(sys.argv[1]).read_text())
feitas = json.loads(Path(sys.argv[2]).read_text()) if Path(sys.argv[2]).exists() else {}
modelo = Path(sys.argv[2]).stem.rsplit("-", 1)[-1]
dele = [c for c in dados["casos"] if modelo in c["so"]]
falta = [c["chave"] for c in dele if not (r := feitas.get(c["chave"])) or r["pedido"] != c["pedido"] or r["regras"] != c["regras"]]
print(f"{len(falta)} de {len(dele)} perguntas a fazer")
sys.exit(0 if falta else 1)
