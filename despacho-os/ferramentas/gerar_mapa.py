#!/usr/bin/env python3
"""Gera app/src/main/assets/poa.bin: ruas de Porto Alegre com numeração e posição, mais o centro dos bairros.

Fonte: Overture Maps (endereços via OpenAddresses; bairros via OpenStreetMap, ODbL). Precisa de pyarrow.
O resultado não vai para o repositório: confira a licença dos endereços antes de redistribuir.
Uso: python3 gerar_mapa.py [pasta de cache]
"""
import collections, gzip, math, os, re, statistics, sys, unicodedata, urllib.request
from concurrent.futures import ThreadPoolExecutor
import pyarrow as pa, pyarrow.compute as pc, pyarrow.fs as fs, pyarrow.parquet as pq

AQUI = os.path.dirname(os.path.abspath(__file__))
CACHE = sys.argv[1] if len(sys.argv) > 1 else '.'
X0, X1, Y0, Y1 = -51.32, -51.00, -30.28, -29.92

def baixar(tema, colunas, arquivo):
    arquivo = os.path.join(CACHE, arquivo)
    if os.path.exists(arquivo): return pq.read_table(arquivo).to_pylist()
    url = 'https://overturemaps-us-west-2.s3.us-west-2.amazonaws.com/?list-type=2&prefix=release/&delimiter=/'
    versao = sorted(set(re.findall(r'release/20[^<]*/', urllib.request.urlopen(url).read().decode())))[-1]
    s3 = fs.S3FileSystem(anonymous=True, region='us-west-2', proxy_options=os.environ.get('HTTPS_PROXY') or None)
    def grupos(f):
        p = pq.ParquetFile(s3.open_input_file(f)); m = p.metadata
        ix = {m.schema.column(i).path: i for i in range(m.num_columns)}
        def dentro(r):
            s = {k: m.row_group(r).column(ix['bbox.' + k]).statistics for k in ('xmin', 'xmax', 'ymin', 'ymax')}
            return s['xmin'].min <= X1 and s['xmax'].max >= X0 and s['ymin'].min <= Y1 and s['ymax'].max >= Y0
        g = [r for r in range(m.num_row_groups) if dentro(r)]
        if not g: return None
        t = p.read_row_groups(g, columns=colunas + ['bbox']); b = t['bbox'].combine_chunks()
        return t.filter(pc.and_(pc.and_(pc.less_equal(b.field('xmin'), X1), pc.greater_equal(b.field('xmax'), X0)),
                                pc.and_(pc.less_equal(b.field('ymin'), Y1), pc.greater_equal(b.field('ymax'), Y0))))
    arquivos = [i.path for i in s3.get_file_info(fs.FileSelector('overturemaps-us-west-2/' + versao + tema)) if i.size]
    with ThreadPoolExecutor(6) as ex: t = pa.concat_tables([x for x in ex.map(grupos, arquivos) if x is not None])
    pq.write_table(t, arquivo)
    return t.to_pylist()

def norm(s): return ''.join(c for c in unicodedata.normalize('NFD', s.lower()) if not unicodedata.combining(c)).strip()
def km(a, b): return math.hypot((a[0] - b[0]) * 111.2, (a[1] - b[1]) * 96.3)
def ponto(r): return ((r['bbox']['ymin'] + r['bbox']['ymax']) / 2, (r['bbox']['xmin'] + r['bbox']['xmax']) / 2)
def inteiro(p): return f"{round((p[0] + 30.3) * 1e4)} {round((p[1] + 51.4) * 1e4)}"

def grupos_perto(pontos, limite=0.4):
    """Separa pontos distantes: ruas homônimas em lugares diferentes da cidade."""
    gs = []
    for p in sorted(pontos):
        perto = [g for g in gs if any(km(p, q) < limite for q in g)]
        junto = [p] + [q for g in perto for q in g]
        gs = [g for g in gs if g not in perto] + [junto]
    return gs

enderecos = baixar('theme=addresses/type=address', ['number', 'street', 'address_levels'], 'end.parquet')
ruas = collections.defaultdict(lambda: collections.defaultdict(set))
celulas = collections.Counter(); alheias = collections.Counter()
for r in enderecos:
    p = ponto(r); c = (round(p[0] * 200), round(p[1] * 200))
    if r['address_levels'][-1]['value'] != 'Porto Alegre': alheias[c] += 1; continue
    celulas[c] += 1
    if not r['street']: continue
    n = re.match(r'\d+', r['number'] or '')
    ruas[norm(r['street'])][int(n.group()) // 50 if n and int(n.group()) else -1].add((round(p[0], 5), round(p[1], 5)))

linhas = []
for rua, faixas in sorted(ruas.items()):
    if len(faixas) > 1: faixas.pop(-1, None)
    pts = []
    for f, ps in sorted(faixas.items()):
        for g in grupos_perto(ps):
            m = (statistics.median(p[0] for p in g), statistics.median(p[1] for p in g))
            pts.append(f"{f * 50 + 25 if f >= 0 else -1} {inteiro(m)} {min(len(g), 99)}")
    linhas.append('R\t' + rua + '\t' + ';'.join(pts))

fonte = open(os.path.join(AQUI, '../app/src/main/kotlin/br/com/despachoos/Leitor.kt'), encoding='utf-8').read()
i = fonte.index('val bairros')
nomes = re.findall(r'"([^"]+)"', fonte[i:fonte.index('\n    )', i)])
locais = collections.defaultdict(list)
for r in baixar('theme=divisions/type=division', ['names', 'subtype', 'class', 'country'], 'div.parquet'):
    p = ponto(r); c = (round(p[0] * 200), round(p[1] * 200))
    viz = [(c[0] + a, c[1] + b) for a in range(-2, 3) for b in range(-2, 3)]
    if r['country'] == 'BR' and sum(celulas[v] for v in viz) > sum(alheias[v] for v in viz): locais[norm(r['names']['primary'])].append(p)
iguais = {'cel. aparicio borges': 'coronel aparicio borges', "mont'serrat": 'montserrat', 'montserrat': "mont'serrat", 'centro': 'centro historico', 'lajeado': 'lageado'}
for b in nomes:
    ps = locais.get(norm(b)) or locais.get(iguais.get(norm(b), ''))
    if norm(b) == 'centro': ps = locais.get('centro historico')
    if not ps or any(km(ps[0], q) > 2 for q in ps): print('sem posição segura:', b, len(ps or [])); continue
    linhas.append('B\t' + norm(b) + '\t' + inteiro((sum(p[0] for p in ps) / len(ps), sum(p[1] for p in ps) / len(ps))))

destino = os.path.join(AQUI, '../app/src/main/assets/poa.bin')
os.makedirs(os.path.dirname(destino), exist_ok=True)
with open(destino, 'wb') as f, gzip.GzipFile(fileobj=f, mode='wb', mtime=0) as z: z.write('\n'.join(linhas).encode())
print(len(ruas), 'ruas,', os.path.getsize(destino) // 1024, 'KB')
