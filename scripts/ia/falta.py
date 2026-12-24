#!/usr/bin/env python3
"""Sai com 0 se alguma pergunta ainda não tem resposta para o pedido de hoje, com 1 se está tudo respondido. Uso: falta.py pedidos.json respostas.json"""
import json, sys
from pathlib import Path

dados = json.loads(Path(sys.argv[1]).read_text())
feitas = json.loads(Path(sys.argv[2]).read_text()) if Path(sys.argv[2]).exists() else {}
falta = [c["pergunta"] for c in dados["casos"] if not (r := feitas.get(c["pergunta"])) or r["pedido"] != c["pedido"] or r["regras"] != dados["regras"]]
print(f"{len(falta)} de {len(dados['casos'])} perguntas a fazer")
sys.exit(0 if falta else 1)
