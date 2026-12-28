#!/usr/bin/env python3
"""Faz à IA as perguntas da avaliação, em CPU. Uso: responder.py MODELO.litertlm pedidos.json respostas.json [quantas]
PARTE=2/5 faz só a segunda quinta parte das perguntas. PENSAR=nao desliga o raciocínio em voz alta de quem tem."""
import json, os, sys, time
from pathlib import Path
import litert_lm as lm

sys.path.insert(0, str(Path(__file__).resolve().parent))
from comum import do_modelo, recusou, respondida

modelo, pedidos, saida = sys.argv[1:4]
quantas = int(sys.argv[4]) if len(sys.argv) > 4 else None
qual, partes = map(int, os.environ.get("PARTE", "1/1").split("/"))
jeito = {"thinking_config": lm.ThinkingConfig(enable_thinking=False)} if os.environ.get("PENSAR") == "nao" else {}
dados = json.loads(Path(pedidos).read_text())
feitas = json.loads(Path(saida).read_text()) if Path(saida).exists() else {}
with lm.Engine(modelo, backend=lm.Backend.CPU(), max_num_tokens=dados["tokens"]) as motor:

    def perguntar(caso, pedido):
        # O mesmo limite que o app usa: resposta que não acaba é cortada aqui também.
        with motor.create_conversation(max_output_tokens=caso["limite"], messages=[{"role": "system", "content": [{"type": "text", "text": caso["regras"]}]}],
                                       sampler_config=lm.SamplerConfig(top_k=1, top_p=1.0, temperature=0.0, seed=1), **jeito) as conversa:
            return "".join(p.get("text", "") for p in conversa.send_message(pedido).get("content") or [])

    for caso in do_modelo(dados, saida)[qual - 1::partes][:quantas]:
        antiga = feitas.get(caso["chave"])
        if respondida(dados, caso, antiga):
            continue
        inicio = time.time()
        mesma = antiga and antiga["pedido"] == caso["pedido"] and antiga["regras"] == caso["regras"]
        texto = antiga["resposta"] if mesma else perguntar(caso, caso["pedido"])
        feita = {"pedido": caso["pedido"], "regras": caso["regras"], "resposta": texto}
        if recusou(dados, caso, texto):
            feita["segunda"] = perguntar(caso, caso["semTrechos"])
        feitas[caso["chave"]] = feita | {"segundos": round(time.time() - inicio, 1)}
        Path(saida).write_text(json.dumps(feitas, ensure_ascii=False, indent=1))
        print(f"{feitas[caso['chave']]['segundos']:6.1f} s  {caso['chave']}", flush=True)
