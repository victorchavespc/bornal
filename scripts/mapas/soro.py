#!/usr/bin/env python3
"""Lê a lista de hospitais com soro antiveneno do Ministério da Saúde (PDF por estado) e a cruza com o CNES.

Uso: soro.py lista.pdf cnes.zip municipios.json posicoes.json saida.json sigla endereco-da-lista data-de-hoje
Nenhum hospital some em silêncio: linha que não se entende para a geração, e hospital sem posição segue marcado,
para lugares.py pôr no centro da cidade com aviso. A lista tem códigos trocados, que levariam a outra cidade: o código só
vale quando a cidade bate com a do CNES; se não bate, o hospital é procurado no CNES pela cidade e pelo nome.
"""
import csv
import difflib
import io
import json
import re
import sys
import unicodedata
import zipfile
from collections import defaultdict

import pdfplumber

# Cada estado desenha a tabela com outras larguras, e só alguns têm a coluna que diz se o lugar atende.
COM_ATENDE = ("municipio", "nome", "endereco", "telefone", "cnes", "atende", "tipos")
SEM_ATENDE = tuple(c for c in COM_ATENDE if c != "atende")
# A lista tem erros de digitação ("Escoepiônico", "Aracnidico"): o começo da palavra basta. O Maranhão usa as siglas do Ministério: SAB, SABC, SABL...
TIPOS = {"jararaca": r"botrop|\bsab[cl]?\b", "cascavel": r"crotal|\bsab?c\b", "surucucu": r"laquet|\bsabl\b", "coral": r"elapid|\bsael?\b", "escorpiao": r"esco[a-z]?pion|\bsaesc\b", "aranha": r"arac|aran|loxosc|foneut|\bsaar\b|\bsalox\b", "lagarta": r"lonom|\bsalon\b"}
DEPOSITO = re.compile(r"rede de frio|vigilancia|almoxarif|secretaria|abastecimento|coordenadoria|gerencia|superintendencia|nucleo regional")
ACENTOS = str.maketrans("áàâãéêíóôõúüç", "aaaaeeiooouuc")


def limpo(texto):
    texto = re.sub(r"\s+", " ", texto).strip()
    # Palavra ou número cortado pelo hífen no fim da linha.
    return re.sub(r"(?<=\d)\s*-\s*(?=\d)", "-", texto)


def colunas_da_folha(folha):
    """Onde começa e termina cada coluna, pelos riscos de pé que atravessam a tabela."""
    grupos = []
    for e in sorted((e for e in folha.edges if e["orientation"] == "v"), key=lambda e: e["x0"]):
        if grupos and e["x0"] - grupos[-1][-1][0] <= 7:
            grupos[-1].append((e["x0"], e["height"]))
        else:
            grupos.append([(e["x0"], e["height"])])
    alturas = [sum(altura for _, altura in g) for g in grupos]
    bordas = []
    for grupo, total in zip(grupos, alturas):
        if total > 0.3 * max(alturas):
            # O fundo de cada linha de texto também vira risco no PDF, uns pontos para cada lado: a borda é o meio, pelo peso.
            soma = 0
            for x, altura in grupo:
                soma += altura
                if soma >= total / 2:
                    bordas.append(x)
                    break
    nomes = {len(COM_ATENDE) + 1: COM_ATENDE, len(SEM_ATENDE) + 1: SEM_ATENDE}.get(len(bordas))
    return {nome: (bordas[i], bordas[i + 1]) for i, nome in enumerate(nomes)} if nomes else None


def linhas_do_pdf(caminho):
    with pdfplumber.open(caminho) as pdf:
        conferido = False
        for folha in pdf.pages:
            palavras = folha.extract_words()
            if not palavras:
                continue
            colunas = colunas_da_folha(folha) or sys.exit(f"Folha {folha.page_number}: não achei as colunas da tabela")
            riscos = [e for e in folha.edges if e["orientation"] == "h"]
            # A última linha da folha às vezes não tem risco embaixo: vale o fim dos riscos de pé.
            de_pe = [e for e in folha.edges if e["orientation"] == "v"]
            pontas = {round(min(e["top"] for e in de_pe), 1), round(max(e["bottom"] for e in de_pe), 1)}

            def riscos_da(coluna):
                x0, x1 = colunas[coluna]
                return sorted({round(e["top"], 1) for e in riscos if e["x0"] <= x0 + 1.6 and e["x1"] >= x1 - 1.6} | pontas)

            linhas = {coluna: riscos_da(coluna) for coluna in colunas}

            def escrito(coluna, cima, baixo):
                x0, x1 = colunas[coluna]
                dentro = [p for p in palavras if x0 - 1 <= p["x0"] < x1 - 1 and cima - 1 <= (p["top"] + p["bottom"]) / 2 <= baixo + 1]
                return limpo(" ".join(p["text"] for p in sorted(dentro, key=lambda p: (round(p["top"]), p["x0"]))))

            def celula(coluna, cima, baixo):
                """O que está escrito na célula desta linha."""
                y = (cima + baixo) / 2
                acima, abaixo = max((v for v in linhas[coluna] if v < y), default=0), min((v for v in linhas[coluna] if v > y), default=folha.height)
                # Falta risco em algumas linhas, e a célula engoliria a vizinha. Só a cidade vale mesmo para várias linhas.
                so_daqui = escrito(coluna, max(acima, cima), min(abaixo, baixo)) if coluna != "municipio" else ""
                return so_daqui or escrito(coluna, acima, abaixo)

            def faixas():
                """A altura de cada linha, pela coluna do código. Dois códigos na mesma célula são duas linhas sem risco no meio."""
                x0, x1 = colunas["cnes"]
                for cima, baixo in zip(linhas["cnes"], linhas["cnes"][1:]):
                    codigos = sorted((p["top"] + p["bottom"]) / 2 for p in palavras if x0 - 1 <= p["x0"] < x1 - 1 and cima < (p["top"] + p["bottom"]) / 2 < baixo and re.fullmatch(r"\d{6,7}", p["text"]))
                    cortes = [cima] + [(a + b) / 2 for a, b in zip(codigos, codigos[1:])] + [baixo]
                    yield from ((a, b) for a, b in zip(cortes, cortes[1:]) if b - a >= 6)

            for cima, baixo in faixas():
                linha = {coluna: celula(coluna, cima, baixo) for coluna in colunas} | {"folha": folha.page_number}
                linha.setdefault("atende", "")
                if re.search(r"CNES", linha["cnes"], re.I):
                    # O cabeçalho confirma que as colunas são estas.
                    certo = {"municipio": "MUNIC", "nome": "UNIDADE", "endereco": "ENDERE", "telefone": "TELEFONE", "tipos": "DISPON|ANTIVEN|ATENDIMENTO"}
                    if not all(re.search(padrao, linha[coluna], re.I) for coluna, padrao in certo.items()):
                        sys.exit(f"Cabeçalho não entendido: {linha}")
                    conferido = True
                elif linha["cnes"] or linha["nome"]:
                    yield linha
        if not conferido:
            sys.exit("Não achei o cabeçalho da lista")


def juntar_quebradas(linhas):
    """A folha acaba no meio da linha: o resto dela vem no alto da folha seguinte, sem código."""
    prontas = []
    for linha in linhas:
        # A cidade escrita uma vez para vários hospitais também não se repete depois da quebra.
        dados = [linha[c] for c in ("endereco", "telefone", "cnes", "atende", "tipos")]
        if prontas and linha["folha"] != prontas[-1]["folha"] and linha["nome"] and not any(dados):
            for coluna in ("municipio", "nome"):
                prontas[-1][coluna] = f"{prontas[-1][coluna]} {linha[coluna]}".strip()
            prontas[-1]["folha"] = linha["folha"]
            continue
        if prontas and not linha["municipio"]:
            linha["municipio"] = prontas[-1]["municipio"]
        prontas.append(linha)
    return prontas


def simples(texto):
    texto = "".join(c for c in unicodedata.normalize("NFD", texto.lower()) if unicodedata.category(c) != "Mn")
    return re.sub(r"[^a-z0-9]+", " ", texto).strip()


def mesma_cidade(lista, oficial):
    """A lista corta, abrevia e erra a grafia ("São José dos", "Gov. Nunes", "João Molevade"), mas não troca as palavras."""
    a, b = simples(lista).replace("d oeste", "do oeste"), simples(oficial).replace("d oeste", "do oeste")
    if not a or a.replace(" ", "") == b.replace(" ", ""):
        return bool(a)
    # "Planaltina de Goiás" é Planaltina; e onde falta um risco na tabela a célula junta duas cidades.
    if a.startswith(b + " ") or a.endswith(" " + b):
        return True
    if a[0] == b[0] and difflib.SequenceMatcher(None, a, b).ratio() >= 0.85:
        return True
    pedacos = a.split()
    # Só "do Sul" ou "São" não diz qual é a cidade.
    if not any(len(p) > 3 and p not in ("santa", "santo", "norte") for p in pedacos):
        return False
    return all(any(certo.startswith(p) or p[0] == certo[0] and difflib.SequenceMatcher(None, p, certo).ratio() >= 0.8 for certo in b.split()) for p in pedacos)


COMUNS = set("hospital hosp municipal regional estadual geral santa casa misericordia de do da dos das e em unidade mista saude posto centro pronto socorro atendimento upa ubs ubsi psf esf basica maternidade materno infantil "
             "24h 24 horas h pb munic dr dra doutor doutora prof professor prefeito fundacao associacao polo base pequeno porte sao santo nossa senhora n s medico medica clinica integrada pa ps municipio".split())


def som(palavra):
    """Sousa e Souza, Nayla e Naila, Therezinha e Teresinha: a mesma pessoa."""
    for de, para in (("ph", "f"), ("th", "t"), ("ck", "k"), ("y", "i"), ("z", "s"), ("w", "v")):
        palavra = palavra.replace(de, para)
    return re.sub(r"(.)\1", r"\1", palavra)


def proprias(nome, cidade=""):
    """As palavras que distinguem um hospital do outro."""
    return [som(p) for p in simples(nome).split() if len(p) > 1 and p not in COMUNS and p not in simples(cidade).split()]


def parecido(nome, oficial, cidade=""):
    """De 0 a 1, quanto do nome da lista está no nome do CNES. Nome sem palavra própria ("Hospital Municipal") não prova nada: -1."""
    a, b = proprias(nome, cidade), proprias(oficial, cidade)
    if not a:
        return -1.0
    achadas = [any(p == q or difflib.SequenceMatcher(None, p, q).ratio() >= 0.85 for q in b) for p in a]
    # Primeiro nome e sobrenome batem, e só o do meio difere: é a mesma pessoa.
    return 0.75 if len(a) > 2 and achadas[0] and achadas[-1] and sum(achadas) < 0.75 * len(a) else sum(achadas) / len(a)


# Tipos de unidade do CNES em que se atende gente: posto, centro de saúde, policlínica, hospital, unidade mista, pronto-socorro, pronto atendimento e saúde indígena.
ATENDEM = {"1", "2", "4", "5", "7", "15", "20", "21", "72", "73"}


def ler_cnes(caminho, uf):
    """Todos por código, e os que atendem, por cidade do estado."""
    todos, na_cidade = {}, defaultdict(list)
    campos = ("CO_CNES", "CO_IBGE", "NO_FANTASIA", "NO_RAZAO_SOCIAL", "NU_TELEFONE", "NO_LOGRADOURO", "NU_LATITUDE", "NU_LONGITUDE", "TP_UNIDADE", "CO_MOTIVO_DESAB")
    with zipfile.ZipFile(caminho) as pacote, pacote.open(pacote.namelist()[0]) as bruto:
        for inteira in csv.DictReader(io.TextIOWrapper(bruto, "latin-1"), delimiter=";"):
            linha = {c: inteira[c].strip() for c in campos}
            linha["CO_CNES"], linha["TP_UNIDADE"] = linha["CO_CNES"].zfill(7), linha["TP_UNIDADE"].lstrip("0")
            todos[linha["CO_CNES"]] = linha
            if linha["TP_UNIDADE"] in ATENDEM and linha["CO_IBGE"].startswith(uf) and not linha["CO_MOTIVO_DESAB"]:
                na_cidade[linha["CO_IBGE"][:6]].append(linha)
    return todos, na_cidade


def nome_oficial(linha):
    return f"{linha['NO_FANTASIA']} {linha['NO_RAZAO_SOCIAL']}"


def achar_por_nome(h, daqui, na_cidade, cidades):
    """O único registro ativo da cidade que tem o nome do hospital, ou nulo."""
    lista = simples(h["nome"])
    quer_hospital, quer_upa = re.search(r"\bhosp|mista|santa casa|maternidade", lista), re.search(r"\bupa\b|pronto|urgencia", lista)
    candidatos = []
    for i in daqui:
        for linha in na_cidade[i]:
            hospital, upa = linha["TP_UNIDADE"] in ("5", "7", "15"), linha["TP_UNIDADE"] in ("20", "21", "73")
            if quer_hospital and not hospital and not (upa and quer_upa) or quer_upa and not quer_hospital and not (hospital or upa):
                continue
            nota = parecido(h["nome"], nome_oficial(linha), cidades[i])
            if nota == -1:
                # Nome genérico só serve para o único lugar desse tipo na cidade, e se o CNES o descreve igual.
                oficial = simples(nome_oficial(linha))
                iguais = [p for p in ("municipal", "regional", "estadual", "mista", "santa casa") if p in lista]
                nota = 0.8 if (upa if quer_upa and not quer_hospital else hospital) and all(p in oficial or p == "municipal" and re.search("munic|prefeitura", oficial) for p in iguais) else 0
            if nota >= 0.75:
                candidatos.append((nota, linha))
    melhores = [linha for nota, linha in candidatos if nota == max(c[0] for c in candidatos)]
    return melhores[0] if len(melhores) == 1 else None


def achar_no_cnes(h, codigo, todos, na_cidade, cidades, uf):
    """O registro certo do hospital e a cidade dele: (registro ou nulo, ibge da cidade ou vazio, o que mudou)."""
    registro = todos.get(codigo)
    cidade = cidades.get(registro["CO_IBGE"][:6], "") if registro else ""
    # Capital com regiões administrativas: a lista diz "Ceilândia", e o CNES, "Brasília".
    confere = registro and registro["CO_IBGE"].startswith(uf) and (uf == "53" or mesma_cidade(h["municipio"], cidade))
    if confere and not registro["CO_MOTIVO_DESAB"]:
        return registro, registro["CO_IBGE"][:6], ""
    daqui = [i for i in cidades if i.startswith(uf) and mesma_cidade(h["municipio"], cidades[i])]
    daqui = [i for i in daqui if simples(cidades[i]) == simples(h["municipio"])] or daqui
    certo = achar_por_nome(h, daqui, na_cidade, cidades)
    if certo:
        return certo, certo["CO_IBGE"][:6], f"código {codigo or 'em branco'} trocado por {certo['CO_CNES']}, {certo['NO_FANTASIA']}"
    if confere:
        return registro, registro["CO_IBGE"][:6], "desativado"
    # Posto indígena que a lista põe na cidade vizinha: código e nome dizem a mesma coisa.
    if registro and parecido(h["nome"], nome_oficial(registro), cidade) >= 0.75 and not registro["CO_MOTIVO_DESAB"] and (registro["CO_IBGE"].startswith(uf) or "/" in h["municipio"]):
        return registro, registro["CO_IBGE"][:6], f"cidade trocada por {cidade}"
    return None, daqui[0] if len(daqui) == 1 else "", "sem registro no CNES"


def principal(lista, cnes, municipios, posicoes, saida, sigla, lista_url="", hoje=""):
    hospitais = juntar_quebradas(linhas_do_pdf(lista))
    with pdfplumber.open(lista) as pdf:
        data = re.match(r"D:(\d{4})(\d{2})(\d{2})", pdf.metadata.get("ModDate", "")) or sys.exit("A lista não diz a data")
    conhecidos = json.load(open(posicoes, encoding="utf-8"))
    oficiais = json.load(open(municipios, encoding="utf-8"))
    cidades = {str(m["municipio-id"])[:6]: m["municipio-nome"] for m in oficiais}
    uf = next(str(m["UF-id"]) for m in oficiais if m["UF-sigla"] == sigla)
    todos, na_cidade = ler_cnes(cnes, uf)
    prontos, so_guardam, sem_soro, problemas = {}, [], [], []
    for h in hospitais:
        texto = h["tipos"].lower().translate(ACENTOS)
        tipos = sorted(tipo for tipo, padrao in TIPOS.items() if re.search(padrao, texto))
        # Recebe o soro de outro lugar quando chega um caso: a tela mostra a frase original da lista.
        observacoes = [h["tipos"]] if re.search(r"suprid|rede de frio", texto) else []
        if not texto:
            observacoes.append("a lista oficial não diz quais soros este lugar tem.")
        elif not tipos and re.search(r"tetanico|rabico", texto):
            sem_soro.append(h)
            continue
        if h["atende"].upper() not in ("SIM", "NÃO", "") or not (tipos or observacoes) or not h["nome"]:
            problemas.append(f"Linha não entendida: {h}")
            continue
        if h["atende"].upper() == "NÃO" or not h["atende"] and DEPOSITO.search(simples(h["nome"])) or "interditad" in simples(h["nome"]):
            # Depósito de soro, não atende gente: no mapa, levaria alguém ao lugar errado.
            so_guardam.append(h)
            continue
        codigo = next((c.zfill(7) for c in re.findall(r"\d{3,8}", h["cnes"])), "")
        chave = f"{sigla}, {h['municipio']}, {h['nome']}"
        # O que foi conferido à mão vale mais: código certo, posição ou os dois.
        nosso = conhecidos.get(chave) or conhecidos.get(codigo) or {}
        if "codigo" in nosso:
            oficial = todos[nosso["codigo"]] if nosso["codigo"] else None
            ibge, aviso = oficial["CO_IBGE"][:6] if oficial else nosso["ibge"], ""
            codigo = nosso["codigo"]
        else:
            oficial, ibge, aviso = achar_no_cnes(h, codigo, todos, na_cidade, cidades, uf)
        codigo = oficial["CO_CNES"] if oficial else codigo
        nosso = nosso or conhecidos.get(codigo) or {}
        if not ibge and "ibge" not in nosso:
            problemas.append(f"Cidade não achada: {h}")
            continue
        if aviso:
            print(f"Soro {sigla}: {h['municipio']}, {h['nome']}: {aviso}")
        if aviso == "desativado":
            observacoes.append("o cadastro deste lugar no CNES consta como desativado.")
        lat = lon = None
        precisao = "cnes"
        try:
            lat, lon = round(float(oficial["NU_LATITUDE"]), 6), round(float(oficial["NU_LONGITUDE"]), 6)
        except (TypeError, KeyError, ValueError):
            pass
        if nosso:
            lat, lon, precisao = nosso.get("lat", lat), nosso.get("lon", lon), nosso.get("precisao", "cnes")
        ibge = nosso.get("ibge", ibge)
        novo = {
            # Sem código no CNES, o nome serve de identificação.
            "cnes": codigo or chave, "nome": h["nome"], "municipio": h["municipio"] if uf == "53" else cidades[ibge], "ibge": ibge, "endereco": h["endereco"], "telefone": h["telefone"],
            # Lista e CNES às vezes trazem telefones diferentes: a tela mostra os dois.
            "telefone_cnes": (oficial or {}).get("NU_TELEFONE", "").strip(), "lat": lat, "lon": lon, "precisao": precisao, "tipos": tipos,
            # Para lugares.py conferir a posição ou achar o prédio no mapa.
            "palavras": proprias(h["nome"], cidades[ibge]), "rua": proprias(f"{h['endereco']} {(oficial or {}).get('NO_LOGRADOURO', '')}"),
            "sigla": next((som(p.lower()) for p in re.findall(r"\b[A-Z]{3,8}\b", h["nome"]) if h["nome"] != h["nome"].upper()), ""),
            "longe": bool(re.search(r"polo base|\bpb\b|ubsi|pelotao|indigen|aldeia|distrito|comunidade|fronteira|zona rural|\bvila\b", simples(f"{h['nome']} {h['endereco']}"))), "suprido": " ".join(o[:1].upper() + o[1:] for o in observacoes),
        }
        antes = prontos.setdefault(novo["cnes"], novo)
        if antes != novo:
            if parecido(novo["nome"], antes["nome"]) < 0.5 and simples(antes["nome"]) != simples(novo["nome"]) and not aviso:
                problemas.append(f"Mesmo CNES com dados diferentes: {h} e {antes}")
            # O mesmo hospital duas vezes na lista: vale a soma dos soros.
            antes["tipos"] = sorted(set(antes["tipos"]) | set(tipos))
    if problemas:
        sys.exit("\n".join(problemas))
    sem = [h for h in prontos.values() if h["lat"] is None]
    json.dump({"lista_data": "-".join(data.groups()), "lista_url": lista_url, "cnes_data": hoje, "comuns": sorted(som(p) for p in COMUNS), "hospitais": list(prontos.values())}, open(saida, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    print(f"{sigla}: {len(hospitais)} linhas: {len(prontos)} hospitais que atendem, {len(so_guardam)} só guardam soro, {len(sem)} sem posição")
    for motivo, grupo in (("só guarda", so_guardam), ("sem soro antiveneno", sem_soro)):
        for h in grupo:
            print(f"  {motivo}: {h['municipio']}, {h['nome']}")


if __name__ == "__main__":
    principal(*sys.argv[1:])
