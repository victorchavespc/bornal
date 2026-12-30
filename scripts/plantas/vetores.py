"""O vetor de cada nome que o app conhece. Uso: vetores.py PASTA especies.tsv SAIDA.npz
Plantas e fungos do Brasil, um por nome científico; do resto do mundo, só o bastante para recusar: um por gênero de fungo e um por família de bicho.
Os vetores são os dos próprios autores do modelo. Onde vieram vazios, são refeitos com a mesma frase."""
import collections, json, sys
import numpy as np, open_clip, torch
from open_clip.model import CLIP
from safetensors.torch import load_file

pasta, especies, saida = sys.argv[1:4]
nomes = json.load(open(f"{pasta}/nomes.json"))
todos = np.load(f"{pasta}/nomes.npy", mmap_mode="r")  # 768 linhas, uma coluna por nome
dona = {}  # nome científico, mesmo o antigo -> linha da espécie; -1 é fungo
for n, l in enumerate(x for x in open(especies, encoding="utf-8") if not x.startswith("#")):
    campos = l.rstrip("\n").split("\t")
    for nome in [campos[0], *filter(None, campos[4].split(";"))]:
        dona[nome] = n
FUNGO, BICHO = -1, -2
do_brasil, grupos = [], collections.defaultdict(list)
for k, ((reino, _, classe, ordem, familia, genero, especie), _) in enumerate(nomes):
    if reino == "Plantae" and f"{genero} {especie}" in dona: do_brasil.append((k, dona[f"{genero} {especie}"]))
    elif reino == "Fungi" and genero: grupos[FUNGO, ordem, familia, genero].append(k)
    elif reino == "Animalia" and familia: grupos[BICHO, classe, ordem, familia].append(k)
sorte = np.random.default_rng(1)
amostra = [(c[0], sorted(sorte.choice(grupos[c], min(12, len(grupos[c])), replace=False).tolist())) for c in sorted(grupos)]
quais = np.unique([k for k, _ in do_brasil] + [k for _, g in amostra for k in g])
onde = {int(k): i for i, k in enumerate(quais)}
v = np.empty((len(quais), todos.shape[0]), np.float32)
for r in range(todos.shape[0]): v[:, r] = todos[r][quais]
tamanho = np.linalg.norm(v, axis=1)
print(f"{len(do_brasil)} nomes do Brasil, {len({d for _, d in do_brasil})} espécies; {len(amostra)} grupos para recusar")

modelo = CLIP(**json.load(open(f"{pasta}/modelo.json"))["model_cfg"]); modelo.load_state_dict(load_file(f"{pasta}/modelo.safetensors")); modelo.eval()
cortar = open_clip.get_tokenizer("ViT-L-14")


@torch.inference_mode()
def refazer(ks):
    frases = [f"an image of {' '.join(filter(None, nomes[k][0]))}{f' with common name {nomes[k][1]}' if nomes[k][1] else ''}." for k in ks]
    return modelo.encode_text(cortar(frases), normalize=True).numpy()


cheios = [k for k, _ in do_brasil if tamanho[onde[k]] > 0][::1500]
iguais = [float(a @ v[onde[k]] / tamanho[onde[k]]) for k, a in zip(cheios, refazer(cheios))]
# Um ou outro foi feito por eles com outro nome popular; a frase é a mesma.
print("diferentes:", [(nomes[k], round(i, 3)) for k, i in zip(cheios, iguais) if i < 0.999])
assert sum(i > 0.999 for i in iguais) >= 0.8 * len(iguais) and min(iguais) > 0.9, f"A frase não é a dos autores: {iguais}"
vazios = [k for k, _ in do_brasil if tamanho[onde[k]] == 0]
for i in range(0, len(vazios), 16):
    for k, a in zip(vazios[i:i + 16], refazer(vazios[i:i + 16])): v[onde[k]] = a; tamanho[onde[k]] = 1
print(f"{len(vazios)} refeitos")

linhas, donos = [], []
for k, d in do_brasil: linhas.append(v[onde[k]] / tamanho[onde[k]]); donos.append(d)
for tipo, g in amostra:
    g = [onde[k] for k in g if tamanho[onde[k]] > 0]
    if g: m = (v[g] / tamanho[g][:, None]).mean(0); linhas.append(m / np.linalg.norm(m)); donos.append(tipo)
np.savez(saida, vetores=np.stack(linhas).astype(np.float32), donos=np.array(donos, np.int32))
