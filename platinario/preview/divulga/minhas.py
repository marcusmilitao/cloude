"""Prepara cartas exportadas pelo app (Parada, frente e verso) para o vídeo: separa frente, verso, ícone e arte sem textos.
Uso: python3 minhas.py cartas.json PASTA_DAS_IMAGENS SAIDA. O JSON fica fora do repositório."""
import json, sys, numpy as np
from concurrent.futures import ProcessPoolExecutor
from PIL import Image, ImageDraw
K = 1000 / 750
def preencher(a, m):  # preenche os buracos com a média do que há em volta, em várias escalas
    h, w = m.shape
    if min(h, w) < 4 or m.all(): return a
    H, W = h // 2 * 2, w // 2 * 2; s = lambda x: x[:H, :W].reshape(H // 2, 2, W // 2, 2, -1).sum((1, 3)); p = s((a * m[..., None])); q = s(m[..., None].astype(float))
    baixo = preencher(np.where(q > 0, p / np.maximum(q, 1e-6), 0), q[..., 0] > 0)
    cima = np.stack([np.asarray(Image.fromarray(baixo[..., i].astype('float32')).resize((w, h), Image.BICUBIC)) for i in range(3)], -1)
    return np.where(m[..., None], a, cima)
def uma(x):
    c, de, para = x; im = Image.open(f"{de}/{c['arquivo']}").convert('RGBA'); f = im.crop((0, 0, 1000, 1400)); i = c['id']
    f.save(f'{para}/{i}-frente.png'); im.crop((1060, 0, 2060, 1400)).save(f'{para}/{i}-verso.png')
    my = 430 if c['linhas'] == 2 else 519; r = int(64 * K); cx, cy = int(127 * K), int(my * K); f.crop((cx - r, cy - r, cx + r, cy + r)).save(f'{para}/{i}-icone.png')
    a = np.asarray(f.convert('RGB')).astype(float); fundo = a[int(746 * K), int(30 * K)]; y = np.arange(1400) / K
    t = np.clip((y - 440) / 234, 0, 1)[:, None, None]; a = (a - fundo * t * t) / np.maximum(1 - t, 0.3); e = (0.6 * np.clip(1 - (y - 22) / 128, 0, 1))[:, None, None]; a = np.clip(a / (1 - e), 0, 255)
    m = Image.new('L', (1000, 1400), 255); g = ImageDraw.Draw(m); q = lambda *b: g.rectangle([v * K for v in b], fill=0); q(44, 46, 222 if len(c['plataforma']) > 4 else 116, 88); q(512, 40, 706, 92); q(44, my + 80, 640, 712); g.ellipse([(127 - 92) * K, (my - 90) * K, (127 + 92) * K, (my + 104) * K], fill=0)
    x0, y0, x1, y1 = (int(v * K) for v in (24, 24, 726, 664)); a = a[y0:y1, x0:x1]; m = np.asarray(m)[y0:y1, x0:x1] > 0
    Image.fromarray(np.clip(preencher(a, m), 0, 255).astype('uint8')).save(f'{para}/{i}-arte.jpg', quality=95)
if __name__ == '__main__':
    l, de, para = json.load(open(sys.argv[1])), sys.argv[2], sys.argv[3]
    with ProcessPoolExecutor(4) as p: list(p.map(uma, [(c, de, para) for c in l]))
    json.dump(l, open(f'{para}/cartas.json', 'w'), ensure_ascii=False)
