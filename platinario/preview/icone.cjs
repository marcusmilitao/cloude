// Desenha o ícone do app a partir da taça usada nas cartas. Uso: node preview/icone.cjs
const { chromium } = require('playwright'), http = require('http'), fs = require('fs'), path = require('path');
const web = path.join(__dirname, '../src/main/assets/web'), saida = path.join(__dirname, '../src/main/res/mipmap-xxxhdpi');
const srv = http.createServer((q, r) => { const p = q.url.split('?')[0]; if (p === '/') { r.setHeader('content-type', 'text/html'); r.end('<!doctype html>'); return; } try { r.setHeader('content-type', 'text/javascript'); r.end(fs.readFileSync(web + p)); } catch { r.statusCode = 404; r.end(); } }).listen(8160);
(async () => {
  const b = await chromium.launch(), p = await b.newPage(); await p.goto('http://localhost:8160/');
  const d = await p.evaluate(async () => {
    const { trofeu, tela } = await import('./carta.js'), N = 432, M = N / 2, HOLO = ['#8ff3ff', '#b9a6ff', '#ff9ccf', '#ffe08a', '#8ff0c4', '#8ff3ff'];
    const fundo = tela(N, N), f = fundo.getContext('2d'), r = f.createRadialGradient(M, M * 0.92, 20, M, M, 300);
    r.addColorStop(0, '#2f7cff'); r.addColorStop(0.45, '#3a2bb8'); r.addColorStop(1, '#120a3a'); f.fillStyle = r; f.fillRect(0, 0, N, N);
    f.globalCompositeOperation = 'lighter'; for (let i = 0; i < 14; i++) { const a = i / 14 * Math.PI * 2 + 0.1; f.fillStyle = 'rgba(130,190,255,.13)'; f.beginPath(); f.moveTo(M, M); f.arc(M, M, 420, a, a + 0.22); f.fill(); }
    const frente = tela(N, N), g = frente.getContext('2d'), w = 158, h = 212;
    const carta = (dx, dy, giro, viva) => {
      g.save(); g.translate(M + dx, M + dy); g.rotate(giro); g.shadowColor = 'rgba(5,0,40,.6)'; g.shadowBlur = 22; g.shadowOffsetY = 8;
      const borda = g.createLinearGradient(-w / 2, -h / 2, w / 2, h / 2); HOLO.forEach((c, i) => borda.addColorStop(i / 5, c)); g.fillStyle = viva ? borda : dx < 0 ? '#ff6a4d' : '#28c9b7'; g.beginPath(); g.roundRect(-w / 2, -h / 2, w, h, 22); g.fill(); g.shadowColor = 'transparent';
      const dentro = g.createRadialGradient(0, -12, 8, 0, 0, 130); if (viva) { dentro.addColorStop(0, '#6a4dff'); dentro.addColorStop(0.55, '#2a1a86'); dentro.addColorStop(1, '#100735'); } else { dentro.addColorStop(0, '#24164f'); dentro.addColorStop(1, '#150b38'); }
      g.fillStyle = dentro; g.beginPath(); g.roundRect(-w / 2 + 10, -h / 2 + 10, w - 20, h - 20, 14); g.fill();
      if (viva) {
        g.save(); g.clip(); g.globalCompositeOperation = 'lighter';
        for (let i = 0; i < 12; i++) { const a = i / 12 * Math.PI * 2; g.fillStyle = 'rgba(160,215,255,.16)'; g.beginPath(); g.moveTo(0, -4); g.arc(0, -4, 200, a, a + 0.24); g.fill(); }
        g.restore(); trofeu(g, 0, -2, 136, ['#ffffff', '#a9cbe0', '#ffffff', '#7fa3bd']);
        g.save(); g.beginPath(); g.roundRect(-w / 2 + 10, -h / 2 + 10, w - 20, h - 20, 14); g.clip(); g.fillStyle = 'rgba(255,255,255,.13)'; g.beginPath(); g.moveTo(-w, 30); g.lineTo(w, -150); g.lineTo(w, -95); g.lineTo(-w, 85); g.fill(); g.restore();
        g.fillStyle = '#fff'; for (const [x, y, s] of [[44, -72, 15], [-48, 58, 9]]) { g.beginPath(); for (let i = 0; i < 8; i++) { const a = i * Math.PI / 4, d = i % 2 ? s * 0.22 : s; g.lineTo(x + Math.sin(a) * d, y - Math.cos(a) * d); } g.fill(); }
      }
      g.restore();
    };
    carta(-34, 8, -0.27, false); carta(34, 8, 0.27, false); carta(0, 0, 0, true);
    const amostra = tela(900, 460), m = amostra.getContext('2d'); m.fillStyle = '#e9ecf2'; m.fillRect(0, 0, 900, 460);
    const icone = (x, y, s, raio) => { m.save(); m.beginPath(); m.roundRect(x, y, s, s, raio); m.clip(); const k = s * 108 / 72, o = (k - s) / 2; m.imageSmoothingQuality = 'high'; m.drawImage(fundo, x - o, y - o, k, k); m.drawImage(frente, x - o, y - o, k, k); m.restore(); };
    icone(40, 40, 380, 190); icone(470, 40, 200, 50); icone(700, 40, 96, 48); icone(700, 170, 64, 16);
    const marca = tela(192, 192), q = marca.getContext('2d'); q.beginPath(); q.roundRect(0, 0, 192, 192, 44); q.clip(); q.imageSmoothingQuality = 'high'; for (const c of [fundo, frente]) q.drawImage(c, 72, 72, 288, 288, 0, 0, 192, 192);
    return [fundo, frente, amostra, marca].map(c => c.toDataURL().split(',')[1]);
  });
  fs.mkdirSync(saida, { recursive: true }); ['ic_fundo.png', 'ic_cartas.png'].forEach((n, i) => fs.writeFileSync(path.join(saida, n), Buffer.from(d[i], 'base64')));
  fs.writeFileSync(path.join(web, 'marca.png'), Buffer.from(d[3], 'base64'));
  if (process.argv[2]) fs.writeFileSync(process.argv[2], Buffer.from(d[2], 'base64'));
  await b.close(); srv.close();
})();
