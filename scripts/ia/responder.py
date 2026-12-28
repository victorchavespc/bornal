#!/usr/bin/env python3
"""Faz à IA as perguntas da avaliação, em CPU. Uso: responder.py MODELO.litertlm pedidos.json respostas.json [quantas]"""
import json, sys, time
from pathlib import Path
import litert_lm as lm

modelo, pedidos, saida = sys.argv[1:4]
quantas = int(sys.argv[4]) if len(sys.argv) > 4 else None
dados = json.loads(Path(pedidos).read_text())
feitas = json.loads(Path(saida).read_text()) if Path(saida).exists() else {}
modelo_curto = Path(saida).stem.rsplit("-", 1)[-1]
with lm.Engine(modelo, backend=lm.Backend.CPU(), max_num_tokens=dados["tokens"]) as motor:
    # Só o que o app perguntaria a este modelo.
    for caso in [c for c in dados["casos"] if modelo_curto in c["so"]][:quantas]:
        # Mesmo pedido, mesma resposta: o que não mudou não precisa ser refeito.
        antiga = feitas.get(caso["chave"])
        if antiga and antiga["pedido"] == caso["pedido"] and antiga["regras"] == caso["regras"]:
            continue
        inicio = time.time()
        # O mesmo limite que o app usa: resposta que não acaba é cortada aqui também.
        with motor.create_conversation(max_output_tokens=caso["limite"], messages=[{"role": "system", "content": [{"type": "text", "text": caso["regras"]}]}],
                                       sampler_config=lm.SamplerConfig(top_k=1, top_p=1.0, temperature=0.0, seed=1)) as conversa:
            r = conversa.send_message(caso["pedido"])
        texto = "".join(p.get("text", "") for p in r["content"])
        feitas[caso["chave"]] = {"pedido": caso["pedido"], "regras": caso["regras"], "resposta": texto, "segundos": round(time.time() - inicio, 1)}
        Path(saida).write_text(json.dumps(feitas, ensure_ascii=False, indent=1))
        print(f"{feitas[caso['chave']]['segundos']:6.1f} s  {caso['chave']}", flush=True)
