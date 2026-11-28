#!/usr/bin/env python3
"""Gera um modelo GLB original (robo) para o prototipo.

O modelo e 100% original, criado por codigo a partir de primitivas
(caixas, cilindros e esferas). Nao contem nenhum asset da Nintendo.
Licenca: CC0 (dominio publico) - pode usar, modificar e redistribuir.

Uso:
    python3 tools/make_robot_glb.py [caminho_saida.glb]
"""
import json
import struct
import sys
import numpy as np
import trimesh

OUT = sys.argv[1] if len(sys.argv) > 1 else "app/src/main/assets/models/robot.glb"


def colored(mesh: trimesh.Trimesh, rgba) -> trimesh.Trimesh:
    mesh.visual.vertex_colors = np.tile(
        np.array(rgba, dtype=np.uint8), (len(mesh.vertices), 1)
    )
    return mesh


def box(extents, center, rgba):
    m = trimesh.creation.box(extents=extents)
    m.apply_translation(center)
    return colored(m, rgba)


def cyl(radius, height, center, rgba, sections=24):
    m = trimesh.creation.cylinder(radius=radius, height=height, sections=sections)
    m.apply_translation(center)
    return colored(m, rgba)


def sph(radius, center, rgba, subdiv=3):
    m = trimesh.creation.icosphere(subdivisions=subdiv, radius=radius)
    m.apply_translation(center)
    return colored(m, rgba)


# Paleta original (teal/laranja - sem semelhanca com personagens protegidos)
TEAL = (45, 160, 170, 255)
TEAL_DARK = (30, 110, 120, 255)
ORANGE = (245, 140, 40, 255)
CREAM = (250, 244, 220, 255)
DARK = (35, 35, 45, 255)
WHITE = (255, 255, 255, 255)
RED_LIGHT = (255, 90, 90, 255)

parts = [
    # pernas
    box((0.22, 0.30, 0.26), (-0.18, 0.15, 0.0), TEAL_DARK),
    box((0.22, 0.30, 0.26), (0.18, 0.15, 0.0), TEAL_DARK),
    # pes
    box((0.28, 0.10, 0.40), (-0.18, 0.05, 0.05), ORANGE),
    box((0.28, 0.10, 0.40), (0.18, 0.05, 0.05), ORANGE),
    # corpo
    box((0.70, 0.70, 0.50), (0.0, 0.65, 0.0), TEAL),
    # barriga
    box((0.50, 0.45, 0.06), (0.0, 0.62, 0.26), CREAM),
    # bracos
    box((0.18, 0.55, 0.20), (-0.50, 0.65, 0.0), TEAL),
    box((0.18, 0.55, 0.20), (0.50, 0.65, 0.0), TEAL),
    # maos
    sph(0.13, (-0.50, 0.32, 0.0), ORANGE),
    sph(0.13, (0.50, 0.32, 0.0), ORANGE),
    # cabeca
    box((0.62, 0.55, 0.55), (0.0, 1.30, 0.0), TEAL),
    # viseira/olhos
    box((0.48, 0.22, 0.06), (0.0, 1.36, 0.28), DARK),
    sph(0.07, (-0.12, 1.36, 0.32), WHITE),
    sph(0.07, (0.12, 1.36, 0.32), WHITE),
    sph(0.035, (-0.12, 1.36, 0.37), DARK),
    sph(0.035, (0.12, 1.36, 0.37), DARK),
    # boca
    box((0.20, 0.05, 0.03), (0.0, 1.16, 0.29), DARK),
    # antena
    cyl(0.03, 0.25, (0.0, 1.70, 0.0), TEAL_DARK),
    sph(0.08, (0.0, 1.86, 0.0), RED_LIGHT),
    # orelhas (parafusos)
    cyl(0.09, 0.10, (-0.36, 1.30, 0.0), ORANGE),
    cyl(0.09, 0.10, (0.36, 1.30, 0.0), ORANGE),
]

scene = trimesh.Scene(parts)

# Exporta e depois injeta um material PBR explicito (baseColor branca, sem
# metal, rugosidade media) para que a cor venha de COLOR_0 e o robo nao
# apareca como metal escuro no Filament/gltfio.
scene.export(OUT)

with open(OUT, "rb") as f:
    data = f.read()
json_len, = struct.unpack("<I", data[12:16])
glb_json = json.loads(data[20:20 + json_len])
bin_len, _bin_type = struct.unpack("<II", data[20 + json_len:28 + json_len])
bin_data = data[28 + json_len:28 + json_len + bin_len]
glb_json.setdefault("materials", []).append({
    "name": "robot_material",
    "pbrMetallicRoughness": {
        "baseColorFactor": [1.0, 1.0, 1.0, 1.0],
        "metallicFactor": 0.0,
        "roughnessFactor": 0.85,
    },
})
for mesh in glb_json.get("meshes", []):
    for prim in mesh.get("primitives", []):
        prim["material"] = 0
# Chunk JSON: comprimento multiplo de 4, padding com espaco (0x20).
new_json = json.dumps(glb_json, separators=(",", ":")).encode()
new_json += b" " * ((4 - len(new_json) % 4) % 4)
padding = (4 - (len(bin_data) % 4)) % 4
bin_chunk = bin_data + b"\x00" * padding
out = (
    struct.pack("<III", 0x46546C67, 2,
                12 + 8 + len(new_json) + 8 + len(bin_chunk))
    + struct.pack("<II", len(new_json), 0x4E4F534A)
    + new_json
    + struct.pack("<II", len(bin_chunk), 0x004E4942)
    + bin_chunk
)
with open(OUT, "wb") as f:
    f.write(out)

print(f"GLB salvo em {OUT}")
