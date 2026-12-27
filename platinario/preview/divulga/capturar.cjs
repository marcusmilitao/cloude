// Grava as telas reais do app, quadro a quadro. Uso: node capturar.cjs PASTA_WEB SAIDA [minhas]
const { chromium } = require('playwright'), http = require('http'), fs = require('fs'), path = require('path');
const [web, saida, minhas] = process.argv.slice(2), mt = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.woff2': 'font/woff2', '.png': 'image/png', '.jpg': 'image/jpeg', '.json': 'application/json' };
fs.mkdirSync(saida, { recursive: true });
const srv = http.createServer((q, r) => { let p = q.url.split('?')[0]; if (p === '/') p = '/index.html'; try { const b = fs.readFileSync(web + p); r.setHeader('content-type', mt[path.extname(p)] || 'text/plain'); r.end(b); } catch { r.statusCode = 404; r.end(); } }).listen(8170);
const suave = x => { x = Math.min(1, Math.max(0, x)); return x * x * (3 - 2 * x); }, entre = (t, a, b) => suave((t - a) / (b - a));
(async () => {
  const b = await chromium.launch(), URL0 = 'http://localhost:8170/';
  async function cena(nome, seg, preparar, quadro) {
    const p = await (await b.newContext({ viewport: { width: 390, height: 780 }, deviceScaleFactor: 2, hasTouch: true, isMobile: true })).newPage(); p.on('pageerror', e => console.error(nome, e.message));
    await p.goto(URL0); const l = await p.evaluate(async () => { const { colecao } = await import('./colecao.js'); return JSON.stringify(colecao(true)); });
    await p.evaluate(l => localStorage.setItem('platinario.v1', l), l); await p.addInitScript(() => { window.Nativo = { conectado: () => true, entrar() {}, sair() {}, salvar: () => 'ok', compartilhar: () => 'ok' }; });
    await p.route('**/psn/**', () => {}); await p.clock.install(); await p.goto(URL0);
    await p.addStyleTag({ content: '#aviso{display:none!important}*{scrollbar-width:none!important}#dedo{position:fixed;left:0;top:0;width:54px;height:54px;margin:-27px;border-radius:50%;background:rgba(255,255,255,.42);border:3px solid #fff;box-shadow:0 2px 14px rgba(0,0,0,.45);pointer-events:none;z-index:99;opacity:0}' });
    const andar = async (n = 1) => { for (let i = 0; i < n; i++) { await p.clock.runFor(33); } }; const esperar = async (n = 14) => { for (let i = 0; i < n; i++) { await andar(3); await p.waitForTimeout(45); } };
    const dedo = (x, y, op, ap = 1) => p.evaluate(([x, y, op, ap]) => { let d = document.getElementById('dedo'); if (!d) { d = document.createElement('div'); d.id = 'dedo'; } const pai = document.querySelector('dialog[open]') || document.body; if (d.parentNode !== pai) pai.append(d); d.style.opacity = op; d.style.transform = `translate(${x}px,${y}px) scale(${ap})`; }, [x, y, op, ap]);
    const centro = async s => { const r = await p.locator(s).boundingBox(); return [r.x + r.width / 2, r.y + r.height / 2]; };
    await esperar(8); const zoom = (x, y, v) => p.evaluate(([x, y, v]) => visor.dispatchEvent(new WheelEvent('wheel', { deltaY: -Math.log(v) / 0.002, clientX: x, clientY: y, cancelable: true })), [x, y, v]), k = { zoom, p, andar, esperar, dedo, centro, feito: new Set() }; await preparar(k); await esperar(16);
    k.uma = async (id, f) => { if (!k.feito.has(id)) { k.feito.add(id); await f(); } };
    fs.mkdirSync(path.join(saida, nome), { recursive: true });
    for (let i = 0; i < seg * 30; i++) { await quadro(k, i / 30); await andar(); await p.screenshot({ path: path.join(saida, nome, String(i).padStart(3, '0') + '.jpg'), type: 'jpeg', quality: 90 }); }
    await p.close(); console.log(nome, 'ok');
  }
  const topo = (k, s, m = 14) => k.p.evaluate(([s, m]) => { scrollTo(0, document.querySelector(s).getBoundingClientRect().top + scrollY - m); }, [s, m]);
  const tocar = async (k, t, em, s, id) => { if (t < em - 0.35 || t > em + 0.3) return; k[id] ||= await k.centro(s); const ap = 1 - 0.25 * entre(t, em - 0.1, em) + 0.25 * entre(t, em, em + 0.15); await k.dedo(k[id][0] + 40 * (1 - entre(t, em - 0.35, em - 0.05)), k[id][1] + 60 * (1 - entre(t, em - 0.35, em - 0.05)), entre(t, em - 0.35, em - 0.1) * (1 - entre(t, em + 0.12, em + 0.3)), ap); if (t >= em) await k.uma(id + 'x', () => k.p.click(s)); };
  const cenas = {
    album: (seg, pula) => cena('album', seg, async k => { await k.p.click('[data-visao=album]'); await k.esperar(10); for (let i = 0; i < pula; i++) { await k.p.click('#depois'); await k.esperar(14); } await topo(k, '#tomo', 90); }, async (k, t) => {
      for (const [n, a] of [[0, 0.6], [1, 1.9], [2, 3.2]]) { if (t < a - 0.2 || t > a + 0.95) continue; const q = entre(t, a, a + 0.6), x = 320 - 240 * q, y = 400 - 24 * Math.sin(q * 3.14); await k.dedo(x, y, entre(t, a - 0.2, a) * (1 - entre(t, a + 0.62, a + 0.85))); if (t >= a) { await k.uma('d' + n, async () => { await k.p.mouse.move(320, 400); await k.p.mouse.down(); }); if (t <= a + 0.6) await k.p.mouse.move(x, y); else await k.uma('s' + n, () => k.p.mouse.up()); } } }),
    enquadre: jogo => cena('enquadre', 4.2, async k => { const arte = await k.p.evaluate(async jogo => { const { colecao } = await import('./colecao.js'); const s = colecao(true).find(c => c.jogo === jogo).arte; return s; }, jogo); const f = path.join(saida, 'foto.jpg'); fs.writeFileSync(f, arte.startsWith('data:') ? Buffer.from(arte.split(',')[1], 'base64') : fs.readFileSync(path.join(web, arte))); await (minhas ? k.p.locator(`#grade [aria-label^="${jogo}"]`).first().click() : k.p.click('#abrir')); await k.esperar(8); await k.p.setInputFiles('#arquivoCapa', f); await k.esperar(8); }, async (k, t) => {
      const z = entre(t, 0.4, 1.2), a = entre(t, 1.5, 2.4), x = 235 - 110 * a, y = 170 + 60 * a;
      if (t >= 0.4 && t < 1.2) { await k.dedo(205, 190, 0.9 * (1 - entre(t, 1.1, 1.2)), 0.9 + z * 0.9); await k.zoom(205, 190, 1.026); }
      if (t >= 1.3 && t < 2.6) await k.dedo(x, y, entre(t, 1.3, 1.45) * (1 - entre(t, 2.42, 2.55)));
      if (t >= 1.5 && t < 2.4) { await k.uma('d', async () => { await k.p.mouse.move(235, 170); await k.p.mouse.down(); }); await k.p.mouse.move(x, y); } if (t >= 2.4) await k.uma('s', () => k.p.mouse.up());
      if (t > 2.6) await tocar(k, t, 3.1, '#pronto', 'p'); }),
  };
  if (minhas) { await Promise.all([cenas.enquadre('Lies of P'), cenas.album(4.4, 1), cena('escolher', 3.8, async k => { await k.p.click('#exportarColecao'); await k.esperar(10); await k.p.click('#modoVitrine >> text="Eu escolho"'); await k.esperar(12); }, async (k, t) => {
    await tocar(k, t, 0.75, '#listaEscolha button:nth-child(3)', 'a'); await tocar(k, t, 1.3, '#listaEscolha button:nth-child(1)', 'b'); await tocar(k, t, 1.85, '#listaEscolha button:nth-child(5)', 'c'); await tocar(k, t, 2.55, '#marcarTodas', 't'); await tocar(k, t, 3.6, '#prontoEscolha', 'p'); })]); await b.close(); srv.close(); return; }
  await Promise.all([
    cena('raridade', 4.2, async k => { await topo(k, '#titRaridade'); }, async (k, t) => { await tocar(k, t, 1, '[data-nivel=ultra]', 'u'); await tocar(k, t, 2.6, '[data-nivel=muito]', 'm'); }),
    cenas.album(5, 0),
    cenas.enquadre('Eco de Vidro'),
    cena('numeros', 3, async k => { await k.p.evaluate(() => { scrollTo(0, 0); const b = document.querySelector('#conta button'); b.textContent = 'Atualizar'; for (const x of document.querySelectorAll('#conta button')) x.disabled = false; }); }, async (k, t) => { await tocar(k, t, 0.8, '#verNumeros', 'n'); }),
  ]);
  await b.close(); srv.close();
})().catch(e => { console.error(e); process.exit(1); });
