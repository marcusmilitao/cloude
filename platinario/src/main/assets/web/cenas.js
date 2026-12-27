// Ilustrações usadas nas cartas de exemplo e quando o jogo não tem imagem.
export function sorteio(seed) {
  let a = seed >>> 0;
  return () => {
    a = (a + 0x6d2b79f5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}
export function semente(texto) {
  let h = 2166136261;
  for (const c of texto) h = Math.imul(h ^ c.codePointAt(0), 16777619);
  return h >>> 0;
}
const L = 750, A = 700;
export function ceu(g, ...cores) {
  const f = g.createLinearGradient(0, 0, 0, A);
  cores.forEach((c, i) => f.addColorStop(i / (cores.length - 1), c));
  g.fillStyle = f;
  g.fillRect(0, 0, L, A);
}
export function disco(g, x, y, r, cor, halo) {
  if (halo) {
    const f = g.createRadialGradient(x, y, r * 0.8, x, y, r * 3);
    f.addColorStop(0, halo);
    f.addColorStop(1, 'transparent');
    g.fillStyle = f;
    g.fillRect(0, 0, L, A);
  }
  g.fillStyle = cor;
  g.beginPath();
  g.arc(x, y, r, 0, 7);
  g.fill();
}
export function serra(g, r, y, alt, passo, cor, luz) {
  const p = [];
  for (let x = -passo; x <= L + passo * 2; x += passo) p.push([x + (r() - 0.5) * passo * 0.5, y - (p.length % 2 ? alt * (0.55 + r() * 0.45) : alt * r() * 0.25)]);
  g.fillStyle = cor;
  g.beginPath();
  g.moveTo(-90, A);
  p.forEach(q => g.lineTo(...q));
  g.lineTo(L + 90, A);
  g.fill();
  if (!luz) return;
  g.fillStyle = luz;
  for (let i = 1; i < p.length - 1; i += 2) {
    const [x, t] = p[i], [bx, by] = p[i + 1];
    g.beginPath();
    g.moveTo(x, t);
    g.lineTo(x + (bx - x) * 0.6, t + (by - t) * 0.6);
    g.lineTo(x + passo * 0.12, t + alt * 0.32);
    g.lineTo(x + passo * 0.04, t + alt * 0.5);
    g.fill();
  }
}
export function pontos(g, r, n, cor, ymax = A, max = 3) {
  g.fillStyle = cor;
  for (let i = 0; i < n; i++) {
    g.globalAlpha = 0.3 + r() * 0.7;
    g.beginPath();
    g.arc(r() * L, r() * ymax, 0.6 + r() * max, 0, 7);
    g.fill();
  }
  g.globalAlpha = 1;
}
const cenas = {
  gelo(g, r) {
    ceu(g, '#7b1e2b', '#d8513f', '#f6b189');
    disco(g, 520, 230, 105, '#ffe9cf', 'rgba(255,225,190,.55)');
    serra(g, r, 470, 250, 120, '#a94a52', '#d98479');
    serra(g, r, 560, 230, 150, '#5b2638', '#f3cdbd');
    serra(g, r, 660, 130, 95, '#2b1020');
    // Guerreiro na crista
    g.fillStyle = '#14060f';
    g.beginPath();
    g.moveTo(190, 610); g.quadraticCurveTo(205, 500, 236, 470); g.quadraticCurveTo(278, 520, 300, 610); g.fill();
    g.beginPath(); g.arc(238, 456, 21, 0, 7); g.fill();
    g.lineWidth = 7; g.strokeStyle = '#14060f';
    g.beginPath(); g.moveTo(262, 620); g.lineTo(330, 395); g.stroke();
    g.fillStyle = '#ffe9cf';
    g.beginPath(); g.moveTo(322, 402); g.lineTo(346, 345); g.lineTo(340, 408); g.fill();
    pontos(g, r, 110, '#fff');
  },
  orbita(g, r) {
    ceu(g, '#0b1030', '#3a2a78', '#c05a9c');
    pontos(g, r, 170, '#fff', A, 2);
    const f = g.createLinearGradient(250, 120, 620, 520);
    f.addColorStop(0, '#ffd9a0'); f.addColorStop(0.5, '#e56a6f'); f.addColorStop(1, '#4a1f63');
    const anel = (a, b) => {
      g.save(); g.translate(430, 310); g.rotate(-0.38);
      for (let i = 0; i < 4; i++) {
        g.strokeStyle = ['#ffe5bd', '#f0a98b', '#b9688f', '#8b4c8c'][i];
        g.lineWidth = 11;
        g.beginPath(); g.ellipse(0, 0, 265 + i * 17, 62 + i * 6, 0, a, b); g.stroke();
      }
      g.restore();
    };
    anel(Math.PI, 2 * Math.PI);
    disco(g, 430, 310, 170, f);
    anel(0, Math.PI);
    disco(g, 130, 140, 34, '#d7c8ff');
    g.save(); g.translate(170, 520); g.rotate(-0.55);
    g.fillStyle = '#ff9d5c'; g.beginPath(); g.moveTo(-60, -11); g.lineTo(-170, 0); g.lineTo(-60, 11); g.fill();
    g.fillStyle = '#eef2ff'; g.beginPath(); g.moveTo(95, 0); g.quadraticCurveTo(30, -36, -60, -24); g.lineTo(-60, 24); g.quadraticCurveTo(30, 36, 95, 0); g.fill();
    g.fillStyle = '#8d97c9'; g.beginPath(); g.moveTo(95, 0); g.quadraticCurveTo(30, 36, -60, 24); g.lineTo(-60, 4); g.fill();
    g.fillStyle = '#ef5a6f'; g.beginPath(); g.moveTo(-15, -26); g.lineTo(-75, -62); g.lineTo(-58, -22); g.moveTo(-15, 26); g.lineTo(-75, 62); g.lineTo(-58, 22); g.fill();
    disco(g, 38, -4, 10, '#26305f');
    g.restore();
  },
  asfalto(g, r) {
    ceu(g, '#2a0f4d', '#c22a7c', '#ffb14f', '#ffb14f');
    const f = g.createLinearGradient(0, 130, 0, 430);
    f.addColorStop(0, '#fff2a8'); f.addColorStop(1, '#ff4f7b');
    disco(g, 375, 290, 150, f, 'rgba(255,190,110,.6)');
    for (let i = 0; i < 6; i++) { g.fillStyle = '#e4597f'; g.fillRect(200, 300 + i * 23, 350, 3 + i * 2); }
    for (let x = -10; x < L; x += 48) {
      if (x > 250 && x < 460) continue;
      const h = 70 + r() * 190;
      g.fillStyle = '#371358'; g.fillRect(x, 440 - h, 46, h);
      g.fillStyle = '#ffd46b';
      for (let y = 452 - h; y < 425; y += 17) for (let k = 0; k < 3; k++) if (r() > 0.55) g.fillRect(x + 7 + k * 12, y, 6, 8);
    }
    g.fillStyle = '#1b0a33'; g.fillRect(0, 438, L, A);
    g.fillStyle = '#30164f'; g.beginPath(); g.moveTo(345, 438); g.lineTo(405, 438); g.lineTo(760, A); g.lineTo(-10, A); g.fill();
    g.fillStyle = '#ffd46b';
    for (let i = 0; i < 5; i++) { const y = 446 + i * i * 13, h = 6 + i * 9, w = 2 + i * 3; g.fillRect(375 - w, y, w * 2, h); }
    g.fillStyle = '#e8f4ff'; g.beginPath(); g.moveTo(205, 600); g.lineTo(230, 545); g.lineTo(262, 510); g.lineTo(388, 510); g.lineTo(420, 545); g.lineTo(445, 600); g.fill();
    g.fillStyle = '#4ad3e4'; g.beginPath(); g.moveTo(243, 545); g.lineTo(270, 518); g.lineTo(380, 518); g.lineTo(407, 545); g.fill();
    g.fillStyle = '#a9b7d6'; g.fillRect(205, 580, 240, 32);
    g.fillStyle = '#ff2f5c'; g.fillRect(214, 560, 58, 14); g.fillRect(378, 560, 58, 14);
    g.fillStyle = '#0c0418'; g.fillRect(215, 610, 45, 24); g.fillRect(390, 610, 45, 24);
  },
  abismo(g, r) {
    ceu(g, '#6fe0d2', '#14808f', '#06324a', '#031a2c');
    g.fillStyle = 'rgba(230,255,245,.13)';
    for (let i = 0; i < 6; i++) { const x = 60 + i * 120 + r() * 40; g.beginPath(); g.moveTo(x, 0); g.lineTo(x + 55, 0); g.lineTo(x - 90, A); g.lineTo(x - 210, A); g.fill(); }
    // Baleia
    g.fillStyle = '#0b4359'; g.beginPath(); g.moveTo(110, 270); g.bezierCurveTo(210, 120, 500, 130, 590, 265); g.quadraticCurveTo(640, 290, 700, 215); g.quadraticCurveTo(712, 290, 660, 318); g.quadraticCurveTo(690, 350, 715, 395); g.quadraticCurveTo(630, 385, 590, 330); g.bezierCurveTo(480, 400, 180, 400, 110, 270); g.fill();
    g.fillStyle = '#a7e5dc'; g.beginPath(); g.moveTo(112, 275); g.quadraticCurveTo(290, 330, 470, 350); g.bezierCurveTo(330, 390, 160, 370, 112, 275); g.fill();
    g.fillStyle = '#083246'; g.beginPath(); g.moveTo(290, 330); g.quadraticCurveTo(320, 420, 400, 450); g.quadraticCurveTo(390, 370, 360, 325); g.fill();
    disco(g, 190, 262, 8, '#eafff8');
    serra(g, r, 670, 110, 85, '#021220');
    disco(g, 330, 560, 12, '#ffcf6b', 'rgba(255,207,107,.35)');
    g.fillStyle = '#ffb648'; g.beginPath(); g.ellipse(330, 575, 34, 24, 0, 0, 7); g.fill();
    disco(g, 343, 571, 11, '#0a3a4c');
    pontos(g, r, 60, '#d6fff5', A, 5);
  },
  bosque(g, r) {
    ceu(g, '#fbe3a6', '#f2a35e', '#a8442c');
    disco(g, 250, 220, 80, '#fff6d8', 'rgba(255,246,216,.6)');
    [['#d9824a', 420, 34], ['#a34a2b', 520, 50], ['#5e2320', 640, 72]].forEach(([cor, base, w]) => {
      g.fillStyle = cor;
      for (let x = -30; x < L + 40; x += w * 1.55) {
        const h = w * (5 + r() * 3), X = x + r() * 20;
        for (let k = 0; k < 3; k++) { g.beginPath(); g.moveTo(X, base - h + k * h * 0.2); g.lineTo(X - w * (0.55 + k * 0.25), base - h * 0.5 + k * h * 0.24); g.lineTo(X + w * (0.55 + k * 0.25), base - h * 0.5 + k * h * 0.24); g.fill(); }
      }
      g.fillRect(0, base - 8, L, A);
    });
    // Raposa
    g.fillStyle = '#ff8a35'; g.beginPath(); g.moveTo(420, 610); g.bezierCurveTo(400, 520, 450, 470, 510, 455); g.bezierCurveTo(560, 480, 575, 540, 565, 610); g.fill();
    g.beginPath(); g.moveTo(555, 605); g.bezierCurveTo(680, 610, 690, 490, 625, 455); g.bezierCurveTo(640, 520, 590, 550, 550, 560); g.fill();
    g.beginPath(); g.moveTo(425, 395); g.lineTo(445, 435); g.lineTo(500, 435); g.lineTo(525, 392); g.lineTo(535, 455); g.lineTo(478, 515); g.lineTo(415, 455); g.fill();
    g.fillStyle = '#fff3dc'; g.beginPath(); g.moveTo(418, 458); g.lineTo(478, 515); g.lineTo(533, 458); g.quadraticCurveTo(500, 462, 478, 490); g.quadraticCurveTo(455, 462, 418, 458); g.fill();
    g.beginPath(); g.moveTo(625, 455); g.quadraticCurveTo(670, 480, 667, 520); g.lineTo(636, 500); g.fill();
    disco(g, 456, 456, 5, '#2b0f10'); disco(g, 500, 456, 5, '#2b0f10'); disco(g, 478, 508, 7, '#2b0f10');
    pontos(g, r, 45, '#fff0b8', A, 4);
  },
  ruinas(g, r) {
    ceu(g, '#174f63', '#5aa7a0', '#f3d9a0');
    disco(g, 560, 170, 60, '#fff7dc', 'rgba(255,247,220,.5)');
    g.fillStyle = '#d3a766'; g.beginPath(); g.moveTo(375, 150); g.lineTo(700, 540); g.lineTo(50, 540); g.fill();
    g.fillStyle = '#9b6b45'; g.beginPath(); g.moveTo(375, 150); g.lineTo(50, 540); g.lineTo(290, 540); g.fill();
    g.strokeStyle = 'rgba(80,45,35,.35)'; g.lineWidth = 3;
    for (let y = 200; y < 540; y += 34) { const w = (y - 150) * 0.833; g.beginPath(); g.moveTo(375 - w, y); g.lineTo(375 + w, y); g.stroke(); }
    disco(g, 375, 235, 24, '#fffbe0', 'rgba(255,240,170,.7)');
    g.fillStyle = '#e9c586'; g.beginPath(); g.moveTo(0, 520); g.quadraticCurveTo(200, 470, 420, 540); g.quadraticCurveTo(600, 590, L, 520); g.lineTo(L, A); g.lineTo(0, A); g.fill();
    for (const [x, h] of [[70, 330], [165, 240], [640, 370]]) {
      g.fillStyle = '#6b4236'; g.fillRect(x, 640 - h, 56, h);
      g.fillStyle = '#b9805a'; g.fillRect(x + 32, 640 - h, 24, h);
      g.fillStyle = '#6b4236'; g.fillRect(x - 12, 628 - h, 80, 24); g.fillRect(x - 12, 628, 80, 26);
    }
    serra(g, r, 690, 45, 110, '#4a2a2a');
  },
};
export const nomesDeCena = Object.keys(cenas);
export function pintarCena(nome, seed) {
  const c = document.createElement('canvas');
  c.width = L; c.height = A;
  const g = c.getContext('2d');
  (cenas[nome] || cenas[nomesDeCena[seed % nomesDeCena.length]])(g, sorteio(seed));
  return c;
}
