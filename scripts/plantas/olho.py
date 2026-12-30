"""A parte do BioCLIP 2 que olha a foto, em ONNX e reduzida a 8 bits. Uso: olho.py PASTA SAIDA.onnx"""
import json, os, sys, torch
from open_clip.model import CLIP
from safetensors.torch import load_file
from onnxruntime.quantization import QuantType, quantize_dynamic


class Olho(torch.nn.Module):
    def __init__(self, ve): super().__init__(); self.ve = ve
    def forward(self, imagem): v = self.ve(imagem); return v / v.norm(dim=-1, keepdim=True)


pasta, saida = sys.argv[1:3]
modelo = CLIP(**json.load(open(f"{pasta}/modelo.json"))["model_cfg"])
modelo.load_state_dict(load_file(f"{pasta}/modelo.safetensors"))
modelo.eval()
torch.backends.mha.set_fastpath_enabled(False)  # o atalho não se traduz para ONNX
inteiro = f"{pasta}/inteiro.onnx"
with torch.inference_mode():
    torch.onnx.export(Olho(modelo.visual), torch.zeros(1, 3, 224, 224), inteiro, opset_version=17, dynamo=False, input_names=["imagem"], output_names=["vetor"])
del modelo
quantize_dynamic(inteiro, saida, weight_type=QuantType.QInt8, op_types_to_quantize=["MatMul", "Gemm"], per_channel=True)
os.remove(inteiro)
print(f"{saida}: {os.path.getsize(saida) / 1e6:.0f} MB")
