#!/usr/bin/env python3
"""Sai com 0 se alguma pergunta ainda não tem resposta para o pedido de hoje, com 1 se está tudo respondido. Uso: falta.py pedidos.json respostas.json"""
import json, sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from comum import do_modelo, respondida

dados = json.loads(Path(sys.argv[1]).read_text())
feitas = json.loads(Path(sys.argv[2]).read_text()) if Path(sys.argv[2]).exists() else {}
dele = do_modelo(dados, sys.argv[2])
falta = [c["chave"] for c in dele if not respondida(dados, c, feitas.get(c["chave"]))]
print(f"{len(falta)} de {len(dele)} perguntas a fazer")
sys.exit(0 if falta else 1)
