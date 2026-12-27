"""Grava as frases dos guias com a voz do Bornal, confere cada uma e guarda em Ogg Opus.

Uso: gravar.py --voz PASTA_DO_MODELO --ouvinte PASTA_DO_TRANSCRITOR --frases frases.tsv --referencia voz.wav --tratamento filtro.txt --saida PASTA [--parte 3/20]

frases.tsv tem uma linha por frase: chave, frase como está no guia e a fala com os números em palavras (quem escreve é VozGravadaTest).
Cada frase é ouvida de volta por um transcritor. Número, negação ou palavra trocada: grava de novo. Se nenhuma tentativa passa, a frase vai para falhas.tsv e fica de fora."""
import argparse, subprocess, sys, time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import numpy as np
from conferir import confere, palavras

TENTATIVAS = 6
ALVO_DB = -19.0


def aparar(som, taxa):
    """Tira o silêncio das pontas e deixa 60 ms antes e 120 ms depois: quem marca a pausa entre as frases é o app."""
    passo = taxa // 100
    forca = np.array([np.sqrt(np.mean(som[i:i + passo] ** 2)) for i in range(0, len(som) - passo, passo)])
    if not len(forca) or forca.max() < 1e-3: return som[:0]
    alto = np.flatnonzero(forca > max(forca.max() * 0.02, 0.0015))
    return som[max(0, alto[0] * passo - taxa * 6 // 100):(alto[-1] + 1) * passo + taxa * 12 // 100]


def nivelar(som, taxa):
    """Todas as frases na mesma altura de som, medida só onde há fala."""
    passo = taxa // 50
    forca = np.array([np.mean(som[i:i + passo] ** 2) for i in range(0, max(1, len(som) - passo), passo)])
    fala = forca[forca > forca.max() * 0.01]
    ganho = 10 ** (ALVO_DB / 20) / np.sqrt(fala.mean())
    return som * ganho


def ffmpeg(som, taxa, *resto):
    return subprocess.run(["ffmpeg", "-v", "error", "-f", "f32le", "-ar", str(taxa), "-ac", "1", "-i", "-", *resto], input=som.astype(np.float32).tobytes(), capture_output=True, check=True).stdout


def guardar(som, taxa, destino, tratamento):
    tratado = np.frombuffer(ffmpeg(som, taxa, "-filter_complex", f"[0:a]{tratamento}[s]", "-map", "[s]", "-f", "f32le", "-"), np.float32)
    pronto = nivelar(tratado, taxa)
    # As pontas entram e saem em 10 ms, para não estalar.
    rampa = np.linspace(0, 1, taxa // 100); pronto[:len(rampa)] *= rampa; pronto[-len(rampa):] *= rampa[::-1]
    ffmpeg(pronto, taxa, "-af", "alimiter=limit=0.89:level=false", "-c:a", "libopus", "-b:a", "28k", "-vbr", "on", "-application", "audio", "-frame_duration", "60", "-y", str(destino))


def main():
    p = argparse.ArgumentParser()
    for nome in ("voz", "ouvinte", "frases", "referencia", "tratamento", "saida"): p.add_argument(f"--{nome}", required=True)
    p.add_argument("--parte", default="1/1"); p.add_argument("--precisao"); p.add_argument("--semente", type=int, default=0)
    p.add_argument("--ate", type=float, default=1e9, help="Segundos de trabalho: ao passar, para e guarda o que fez")
    o = p.parse_args()
    import torch
    from faster_whisper import WhisperModel
    from voxcpm import VoxCPM
    from voxcpm.model import voxcpm2
    if o.precisao: voxcpm2.pick_runtime_dtype = lambda *_: o.precisao
    comeco = time.time()
    saida = Path(o.saida); saida.mkdir(parents=True, exist_ok=True)
    minha, total = map(int, o.parte.split("/"))
    linhas = [l.split("\t") for l in Path(o.frases).read_text().splitlines() if l]
    linhas = [l for i, l in enumerate(linhas) if i % total == minha - 1]
    tratamento = Path(o.tratamento).read_text().strip()
    voz = VoxCPM.from_pretrained(o.voz, load_denoiser=False, optimize=False, device="cpu", local_files_only=True)
    ouvinte = WhisperModel(o.ouvinte, device="cpu", compute_type="int8", local_files_only=True)
    taxa = voz.tts_model.sample_rate
    print(f"pronto em {time.time() - comeco:.0f} s, {len(linhas)} frases, {taxa} Hz, {voz.tts_model.config.dtype}, {torch.get_num_threads()} núcleos", flush=True)
    falhas, falado, gerado = [], 0.0, 0.0
    for n, (chave, frase, fala) in enumerate(linhas, 1):
        destino = saida / f"{chave}.ogg"
        if destino.exists(): continue
        if time.time() - comeco > o.ate: print("tempo esgotado", flush=True); break
        motivos = []
        for vez in range(TENTATIVAS):
            torch.manual_seed(int(chave[:7], 16) + o.semente + vez); inicio = time.time()
            som = aparar(voz.generate(text=fala, reference_wav_path=o.referencia, cfg_value=2.0, inference_timesteps=10, retry_badcase=False, max_len=60 + len(fala)), taxa)
            gerado += time.time() - inicio
            segundos = len(som) / taxa
            # Fala normal tem de 8 a 24 letras por segundo. Fora disso, sobrou ou faltou som.
            if not segundos or not 5 < len(fala) / segundos < 26 and len(fala) > 12: motivos.append(f"{segundos:.1f} s para {len(fala)} letras"); continue
            partes, _ = ouvinte.transcribe(np.frombuffer(ffmpeg(som, taxa, "-ar", "16000", "-f", "f32le", "-"), np.float32), language="pt", beam_size=5, condition_on_previous_text=False)
            ouviu = " ".join(x.text.strip() for x in partes)
            passou, motivo = confere(fala, ouviu)
            if passou: guardar(som, taxa, destino, tratamento); falado += segundos; break
            motivos.append(f"{motivo} | {ouviu}")
        else: falhas.append((chave, frase, " || ".join(motivos)))
        print(f"{n}/{len(linhas)} {'ok' if destino.exists() else 'FALHOU'} {len(motivos) + destino.exists()}x {fala[:60]}" + (f"  <- {motivos[-1][:160]}" if motivos else ""), flush=True)
    (saida / f"falhas-{minha}.tsv").write_text("".join("\t".join(f) + "\n" for f in falhas))
    print(f"fim: {falado:.0f} s de fala, {gerado:.0f} s gerando, {time.time() - comeco:.0f} s ao todo, {len(falhas)} falhas", flush=True)


if __name__ == "__main__": main()
