// Desenha o que o celular manda. Toda a regra do jogo fica no celular.
(function () {
  'use strict';
  var W = 1280, H = 720, cv = document.getElementById('c'), c = cv.getContext('2d'), go = document.getElementById('go');
  var TAU = Art.TAU, INK = Art.INK, hash = location.hash.slice(1), FONT = '"Trebuchet MS","Segoe UI",Roboto,sans-serif';
  var COLORS = ['#ffd34d', '#5ce1ff'];
  var FOES = [['Zumbi de pijama', 'Qualquer golpe acorda!'], ['Morcego-travesseiro', 'Corte de lado!'], ['Cogumelo roncador', 'Corte de cima para baixo!'], ['Aranha-novelo', 'Corte na diagonal!'],
    ['Almofada voadora', 'Espada em pé e parada, para defender!'], ['Zumbi de panela', 'Precisa de dois golpes!'], ['Geleia-bolha', 'Estocada! Empurre a espada para a frente!']];
  var NEED = [-1, 0, 1, 2, -1, -1, 3];
  var WORLDS = ['Vila Soneca', 'Bosque dos Roncos', 'Biblioteca Flutuante', 'Fábrica de Travesseiros', 'Castelo do Bocejo'];
  var raf = window.requestAnimationFrame || function (f) { return setTimeout(f, 16); };

  function resize() {
    var w = window.innerWidth, h = window.innerHeight, k = Math.min(w / W, h / H);
    cv.style.width = Math.round(W * k) + 'px'; cv.style.height = Math.round(H * k) + 'px';
    // Mais resolução que isto pesa demais para uma TV.
    var q = Math.max(0.5, Math.min(1.5, k * (window.devicePixelRatio || 1))); cv.width = Math.round(W * q); cv.height = Math.round(H * q); c.setTransform(q, 0, 0, q, 0, 0);
  }

  function say(text, x, y, size, color, align, max) {
    c.font = 'bold ' + size + 'px ' + FONT; c.textAlign = align || 'center'; c.textBaseline = 'middle'; c.lineJoin = 'round';
    c.strokeStyle = INK; c.lineWidth = size * 0.22; c.strokeText(text, x, y, max || W); c.fillStyle = color || '#fff'; c.fillText(text, x, y, max || W);
  }

  // --- álbum: a mesma arte, aberta pelo celular em #album=1,5,7 ---
  if (hash.indexOf('album=') === 0) {
    var found = {}; hash.slice(6).split(',').forEach(function (n) { if (n) found[+n] = 1; });
    go.style.display = 'none'; document.documentElement.style.cssText = document.body.style.cssText = 'height:auto;overflow:auto'; cv.style.position = 'static'; cv.style.transform = 'none';
    var cell = 150, dpr = Math.min(3, window.devicePixelRatio || 1) , k = window.innerWidth / (3 * cell);
    cv.width = 3 * cell * k * dpr; cv.height = (5 * (2 * cell + 60)) * k * dpr; cv.style.width = window.innerWidth + 'px';
    c.setTransform(k * dpr, 0, 0, k * dpr, 0, 0);
    for (var i = 0; i < 30; i++) {
      var w = i / 6 | 0, x = (i % 3 + 0.5) * cell, y = w * (2 * cell + 60) + 50 + ((i % 6) / 3 | 0) * cell;
      if (i % 6 === 0) say(WORLDS[w], 1.5 * cell, y - 22, 24, '#ffd34d');
      Art.box(c, x - 68, y, 136, 140, 18, found[i] ? '#4b3a8c' : '#2b2150', 0);
      if (found[i]) { c.save(); c.translate(x, y + 130); c.scale(0.27, 0.27); Art.neighbor(c, i, 0.4, false); c.restore(); } else say('?', x, y + 70, 56, '#6f61a8');
    }
    return;
  }

  resize(); window.addEventListener('resize', resize);
  var S = null, players = [], ws = null, wait = 0, status = 'Procurando o celular…', scenes = [], fx = [], ghosts = [], shown = {}, blades = [], shake = 0, flash = 0, banner = null, note = null, lastCount = 9, last = 0, T = 0, rise = 0;

  function id() {
    if (hash.indexOf('embed=') === 0) return hash.slice(6);
    var v; try { v = localStorage.getItem('id'); } catch (e) {}
    if (!v) { v = 'tela-' + Math.random().toString(36).slice(2) + Math.random().toString(36).slice(2); try { localStorage.setItem('id', v); } catch (e) {} }
    return v;
  }
  var me = id();
  function connect() {
    ws = new WebSocket('ws://' + location.host + '/ws');
    ws.onopen = function () { ws.send('screen|' + me); };
    ws.onmessage = function (e) {
      var m = JSON.parse(e.data);
      if (m.t === 's') { if (!S || S.m !== m.m) enter(m); S = m; }
      else if (m.t === 'e') event(m);
      else if (m.t === 'wait') wait = m.n;
      else if (m.t === 'ok') wait = 0;
      else if (m.t === 'players') { players = m.list; players.forEach(function (p) { if (p.img) { p.pic = new Image(); p.pic.src = p.img; } }); }
    };
    ws.onclose = function () { S = null; status = 'O celular saiu. Abra o jogo nele de novo.'; setTimeout(connect, 1500); };
  }

  function enter(m) {
    lastCount = 9;
    if (m.m === 'READY') { fx = []; ghosts = []; shown = {}; banner = note = null; if (!m.gt) rise = 0; }
    if (m.m === 'PLAY') { Sound.play('GO'); banner = { text: 'Acorda!', t: 0, len: 0.9 }; }
    Sound.song(m.m === 'PAUSE' ? -1 : m.wd);
  }

  // --- perspectiva ---
  function far(d) { return 1 / (1 + 2.6 * Math.max(-0.1, d)); }
  function spot(lane, d) { var f = far(d); return { x: 640 + lane * f * 560, y: 285 + 385 * f, s: f }; }

  function event(e) {
    var p = spot(e.x, e.d), col = COLORS[e.p] || '#fff';
    Sound.play(e.k, e.k === 'WAKE' ? (S && S.cb) || 0 : e.v);
    if (e.k === 'WAKE') {
      burst(p.x, p.y - 230 * p.s, 26, p.s); fx.push({ text: '+' + e.v, x: p.x, y: p.y - 420 * p.s, t: 0, len: 1, color: col });
      if (e.f === 0 || e.f === 5) ghosts.push({ look: +e.s, x: p.x, y: p.y, s: p.s, t: 0 });
    } else if (e.k === 'BONK') note = { text: 'Tente ' + e.s + '!', t: 0, len: 1.3 };
    else if (e.k === 'CRACK') { burst(p.x, p.y - 380 * p.s, 10, p.s); fx.push({ text: 'CLANG!', x: p.x, y: p.y - 420 * p.s, t: 0, len: 0.8, color: '#cfd8e6' }); }
    else if (e.k === 'BLOCK') { burst(p.x, 420, 18, 0.9, 1); note = { text: 'Defesa!', t: 0, len: 1 }; }
    else if (e.k === 'HURT') { shake = 0.4; for (var i = 0; i < 7; i++) fx.push({ text: 'Z', x: 340 + i * 100, y: 480 + (i % 2) * 60, t: -i * 0.05, len: 1.2, color: '#c9b8ff', big: 1 }); }
    else if (e.k === 'WAVE') banner = { text: 'Onda ' + e.v, t: 0, len: 1.4 };
    else if (e.k === 'READY_SPECIAL') note = { text: 'Alvorada pronta! Erga a espada!', t: 0, len: 2.5 };
    else if (e.k === 'SPECIAL') { flash = 1; banner = { text: 'ALVORADA!', t: 0, len: 1.5 }; }
    else if (e.k === 'BOSS_HIT') { shake = 0.25; burst(640, 300, 34, 1); fx.push({ text: ['Eita!', 'Opa!', 'Ui, cócegas!', 'Hã?', 'Já é dia?'][e.v % 5], x: 640 + (e.v % 2 ? 190 : -190), y: 210, t: 0, len: 1, color: '#fff' }); }
    else if (e.k === 'BOSS_THROW') note = { text: 'Defenda! Espada em pé!', t: 0, len: 1.4 };
    else if (e.k === 'WIN') { flash = 0.8; for (i = 0; i < 6; i++) burst(200 + i * 176, 260, 20, 1); }
  }
  function burst(x, y, n, s, fluff) {
    if (fx.length > 260) return;
    for (var i = 0; i < n; i++) { var a = Math.random() * TAU, v = (150 + Math.random() * 420) * (0.4 + s * 0.6);
      fx.push({ x: x, y: y, vx: Math.cos(a) * v, vy: Math.sin(a) * v - 180, t: 0, len: 0.7 + Math.random() * 0.6, r: (8 + Math.random() * 11) * (0.5 + s * 0.6), color: fluff ? '#fff' : Art.hsl(Math.random() * 360, 90, 66), kind: fluff ? 2 : i % 3, spin: Math.random() * 9 }); }
  }

  function pic(i, x, y, r) { // Retrato redondo.
    var p = players[i]; c.save(); c.beginPath(); c.arc(x, y, r, 0, TAU); c.fillStyle = '#4b3a8c'; c.fill(); c.save(); c.clip();
    if (p && p.pic && p.pic.width) c.drawImage(p.pic, 75, 45, 250, 250, x - r, y - r, 2 * r, 2 * r); else { c.translate(x, y + r * 3.3); c.scale(r / 105, r / 105); Art.neighbor(c, i, 0, false); }
    c.restore(); c.lineWidth = r * 0.13; c.strokeStyle = COLORS[i]; c.beginPath(); c.arc(x, y, r, 0, TAU); c.stroke(); c.restore();
  }
  function body(i, x, y, h, t) { // Avatar inteiro, com os pés em (x, y).
    var p = players[i], jump = Math.abs(Math.sin(t * 5 + i)) * h * 0.08, k = h / 500;
    c.save(); c.translate(x, y - jump); c.rotate(Math.sin(t * 5 + i) * 0.05);
    if (p && p.pic && p.pic.width) c.drawImage(p.pic, -200 * k, -490 * k, 400 * k, 500 * k); else { c.scale(k * 1.1, k * 1.1); Art.neighbor(c, i, t, false); }
    c.restore();
  }
  function starsRow(n, x, y, r) { for (var i = 0; i < 3; i++) Art.star(c, x + (i - 1) * r * 2.2, y - (i === 1 ? r * 0.35 : 0), r, i < n ? '#ffd34d' : '#5b4c8f', r * 0.16); }

  function backdrop(w) { if (!scenes[w]) scenes[w] = Art.scene(w); c.drawImage(scenes[w], 0, 0, W, H); }
  function dawn(k) { if (k < 0.01) return; var g = c.createLinearGradient(0, 0, 0, 420); g.addColorStop(0, 'rgba(255,170,90,' + 0.12 * k + ')'); g.addColorStop(1, 'rgba(255,225,140,' + 0.55 * k + ')'); c.fillStyle = g; c.fillRect(0, 0, W, H); }

  // --- lâmina em primeira pessoa ---
  function blade(i, n, dt) {
    var raw = S.bl[i]; if (!raw) return;
    var b = blades[i] || (blades[i] = { d: raw.slice(), trail: [] }), k = Math.min(1, dt * 38), j;
    for (j = 0; j < 3; j++) b.d[j] += (raw[j] - b.d[j]) * k;
    var hx = n > 1 ? (i ? 960 : 320) : 760, hy = 748, L = n > 1 ? 480 : 560, d = b.d, z = 1 / (1 + Math.max(-0.45, d[1]) * 0.55);
    var tx = hx + (d[0] * L + (640 - hx) * d[1] * 0.55) * z, ty = hy - (d[2] * L + d[1] * L * 0.62) * z, kind = (players[i] && players[i].blade) || 0;
    b.trail.unshift([tx, ty, (hx + tx * 2) / 3, (hy + ty * 2) / 3]); if (b.trail.length > 9) b.trail.pop();
    var glow = [['#fff7b0', '#ffe14d'], ['#e6d4ff', '#b06bff'], ['#dff6ff', '#4db8ff'], ['#ffe2b8', '#d99a5b']][kind];
    for (j = 0; j < b.trail.length - 1; j++) { var p = b.trail[j], q = b.trail[j + 1], len = Math.abs(p[0] - q[0]) + Math.abs(p[1] - q[1]); if (len < 14) continue;
      c.globalAlpha = 0.5 * (1 - j / b.trail.length); Art.path(c, [p[0], p[1], q[0], q[1], q[2], q[3], p[2], p[3]], glow[1], 0); }
    c.globalAlpha = 1;
    var ax = tx - hx, ay = ty - hy, l = Math.sqrt(ax * ax + ay * ay) || 1; if (l < 60) { ax = 0; ay = -60; l = 60; }
    c.save(); c.translate(hx, hy); c.rotate(Math.atan2(ay, ax));
    if (l > 30 && b.trail.length > 2 && kind && Math.abs(b.trail[0][0] - b.trail[2][0]) + Math.abs(b.trail[0][1] - b.trail[2][1]) > 60 && fx.length < 200)
      fx.push({ x: tx, y: ty, vx: 0, vy: 60, t: 0, len: 0.5, r: kind === 1 ? 12 : 7, color: glow[kind === 3 ? 0 : 1], kind: kind === 1 ? 1 : 0, spin: 3 });
    if (kind === 3) { Art.limb(c, 30, 0, l - 60, 0, 24, '#c98a4e'); Art.oval(c, l - 30, 0, 72, 48, '#d99a5b', 7); Art.oval(c, l - 26, 0, 48, 28, '#b97840', 0); }
    else if (kind === 2) { Art.limb(c, 30, 0, l - 34, 0, 17, '#6d5ad0'); for (j = 0; j < 3; j++) { c.beginPath(); c.moveTo(l * 0.4, 0); for (var s = 0.5; s < 1.01; s += 0.1) c.lineTo(l * s, (Math.random() - 0.5) * 46); c.strokeStyle = j ? '#8fd8ff' : '#fff'; c.lineWidth = 3; c.stroke(); } Art.star(c, l - 14, 0, 42, '#8fe3ff', 6, T * 2); }
    else {
      c.globalAlpha = 0.28; Art.path(c, [40, -34, l * 0.9, -22, l + 26, 0, l * 0.9, 22, 40, 34], glow[1], 0); c.globalAlpha = 1;
      var bend = kind === 1 ? -26 : 0; c.beginPath(); c.moveTo(40, -21); c.quadraticCurveTo(l * 0.6, -19 + bend, l, 0); c.quadraticCurveTo(l * 0.6, 19 + bend, 40, 21); c.closePath(); Art.shape(c, glow[0], 6);
      c.beginPath(); c.moveTo(60, 0); c.quadraticCurveTo(l * 0.6, bend, l * 0.9, 0); c.strokeStyle = glow[1]; c.lineWidth = 8; c.stroke();
    }
    Art.limb(c, -40, 0, 30, 0, 26, n > 1 ? COLORS[i] : '#7a4ac0'); if (kind !== 3) Art.box(c, 22, -54, 24, 108, 12, '#ffb03b', 6); c.restore();
    Art.oval(c, hx, hy - 4, 48, 42, '#ff9f7a', 7);
  }

  function actors(dt) {
    var list = S.a.slice().sort(function (a, b) { return b[3] - a[3]; }), next = {};
    list.forEach(function (a) {
      var d = shown[a[0]]; d = d === undefined ? a[3] : d + (a[3] - d) * Math.min(1, dt * 25); next[a[0]] = d;
      var p = spot(a[2], d), type = a[1], pop = Math.min(1, (1 - d) * 9);
      c.save(); c.globalAlpha = 0.25; Art.oval(c, p.x, p.y, 110 * p.s, 26 * p.s, '#000', 0); c.globalAlpha = 1;
      c.translate(p.x + (a[5] > 0 ? Math.sin(T * 50) * 8 : 0), p.y); c.scale(p.s * pop, p.s * pop); Art.foe(c, type, a[6], T + a[0], a[5], a[4]); c.restore();
      var need = NEED[type], reach = d < 0.45;
      if (need >= 0 && !S.easy) { c.save(); c.globalAlpha = reach ? 1 : 0.75; c.translate(p.x, p.y - 470 * p.s - 14); Art.mark(c, need, (reach ? 46 : 28) * (0.75 + p.s * 0.5), Math.sin(T * 9) * 0.5 + 0.5); c.restore(); }
      else if (type === 4 && d < 0.75) { c.save(); c.translate(p.x, p.y - 390 * p.s); Art.oval(c, 0, 0, 38, 38, 'rgba(26,12,58,.82)', 0); Art.path(c, [-20, -20, 0, -26, 20, -20, 18, 8, 0, 26, -18, 8], '#fff', 0); c.restore(); }
      else if (reach && a[5] <= 0) { c.save(); c.globalAlpha = 0.5 + 0.5 * Math.sin(T * 9); Art.star(c, p.x, p.y - 490 * p.s, 20, '#fff', 4); c.restore(); }
    });
    shown = next;
  }

  function hud() {
    var i, n = S.sc.length;
    for (i = 0; i < n; i++) { var x = i ? W - 70 : 70, al = i ? 'right' : 'left'; pic(i, x, 70, 50); say((players[i] || {}).name || '', i ? x - 64 : x + 64, 48, 26, '#fff', al, 230); say(String(S.sc[i]), i ? x - 64 : x + 64, 84, 36, COLORS[i], al); }
    for (i = 0; i < 5; i++) Art.sun(c, 640 + (i - 2) * 56, 42, 21, i < S.h);
    if (S.b) { Art.box(c, 390, 84, 500, 26, 13, '#2a1746', 4); var k = S.b[0] / S.b[1]; if (k > 0.02) Art.box(c, 393, 87, Math.max(24, 494 * k), 20, 10, '#c9a2ff', 0); say(S.title, 640, 97, 20); }
    else { Art.box(c, 500, 84, 280, 14, 7, 'rgba(42,23,70,.7)', 0); if (S.pg > 0.03) Art.box(c, 500, 84, Math.max(14, 280 * S.pg), 14, 7, '#ff9f3b', 0); }
    if (S.cb >= 3) { var z = 1 + 0.06 * Math.sin(T * 8); say(S.cb + ' seguidos', n > 1 ? 640 : W - 40, n > 1 ? 140 : 56, 34 * z, '#ffe14d', n > 1 ? 'center' : 'right'); if (S.mx > 1) say('pontos ×' + S.mx, n > 1 ? 640 : W - 40, n > 1 ? 172 : 94, 24, '#fff', n > 1 ? 'center' : 'right'); }
    // Barra da Alvorada.
    var full = S.li >= 1; Art.box(c, 24, 250, 30, 300, 15, '#2a1746', 4); if (S.li > 0.02) { var h = Math.max(24, 292 * S.li); Art.box(c, 28, 546 - h, 22, h, 11, full && Math.sin(T * 12) > 0 ? '#fff' : '#ffb03b', 0); } Art.sun(c, 39, 232, full ? 28 + Math.sin(T * 8) * 4 : 22, full);
  }

  function effects(dt) {
    ghosts = ghosts.filter(function (g) { g.t += dt; var k = g.t / 1.2; if (k >= 1) return false; c.save(); c.globalAlpha = k > 0.7 ? (1 - k) / 0.3 : 1; c.translate(g.x + (g.x < 640 ? -1 : 1) * 260 * k, g.y - Math.abs(Math.sin(k * 9)) * 70 * g.s); c.scale(g.s, g.s); Art.neighbor(c, g.look, T, false); c.restore(); return true; });
    fx = fx.filter(function (p) {
      p.t += dt; if (p.t >= p.len) return false; if (p.t < 0) return true; var k = p.t / p.len; c.save(); c.globalAlpha = k > 0.6 ? (1 - k) / 0.4 : 1;
      if (p.text) say(p.text, p.x + (p.big ? Math.sin(p.t * 5) * 20 : 0), p.y - k * (p.big ? 240 : 70), p.big ? 80 : 42, p.color);
      else { p.vy += 620 * dt; p.x += p.vx * dt; p.y += p.vy * dt; if (p.kind === 1) Art.star(c, p.x, p.y, p.r, p.color, 0, p.t * p.spin); else if (p.kind === 2) Art.oval(c, p.x, p.y, p.r, p.r * 0.6, p.color, 0, p.t * p.spin); else { c.translate(p.x, p.y); c.rotate(p.t * p.spin); c.fillStyle = p.color; c.fillRect(-p.r / 2, -p.r / 3, p.r, p.r * 0.66); } }
      c.restore(); return true;
    });
    if (note) { note.t += dt; if (note.t > note.len) note = null; else say(note.text, 640, 590, 44, '#fff'); }
    if (banner) { banner.t += dt; if (banner.t > banner.len) banner = null; else { var q = Math.min(1, banner.t * 7); say(banner.text, 640, 250, 96 * q * (1 + 0.04 * Math.sin(T * 12)), '#ffe14d'); } }
    if (flash > 0) { flash -= dt * 1.3; c.fillStyle = 'rgba(255,244,190,' + Math.max(0, flash) + ')'; c.fillRect(0, 0, W, H); }
  }

  function stagePlay(dt) {
    rise += (S.pg - rise) * Math.min(1, dt * 2); c.save(); if (shake > 0) { shake -= dt; c.translate((Math.random() - 0.5) * 34 * shake, (Math.random() - 0.5) * 34 * shake); }
    backdrop(S.wd); dawn(rise);
    if (S.b) { c.save(); c.translate(640, 560); c.scale(0.61, 0.61); Art.boss(c, S.wd, T, S.b[3], S.b[0] === 0); c.restore(); if (S.b[2] >= 0) { c.save(); c.translate(640, 400); if (S.easy) Art.star(c, 0, 0, 70 + 10 * Math.sin(T * 9), '#ffe14d', 8); else Art.mark(c, S.b[2], 78, Math.sin(T * 9) * 0.5 + 0.5); c.restore(); } }
    actors(dt); c.restore();
    for (var i = 0; i < S.sc.length; i++) blade(i, S.sc.length, dt);
    effects(dt); hud();
  }
  function veil(a) { c.fillStyle = 'rgba(24,12,54,' + a + ')'; c.fillRect(0, 0, W, H); }

  function ready() {
    backdrop(S.wd); veil(0.35); say(S.title, 640, 74, 64, '#ffe14d');
    if (S.nf >= 0) {
      Art.box(c, 340, 120, 600, 330, 36, 'rgba(42,23,70,.88)', 0); c.save(); c.beginPath(); c.rect(345, 125, 590, 320); c.clip(); c.translate(500, 425); c.scale(0.58, 0.58); Art.foe(c, S.nf, S.wd * 6, T, 0, 2); c.restore();
      say('Novidade!', 760, 165, 28, '#ff8ad1'); say(FOES[S.nf][0], 760, 210, 32, '#fff', 'center', 330); if (NEED[S.nf] >= 0) { c.save(); c.translate(760, 310); Art.mark(c, NEED[S.nf], 52, Math.sin(T * 7) * 0.5 + 0.5); c.restore(); }
      wrap(FOES[S.nf][1], 760, NEED[S.nf] >= 0 ? 395 : 310, 28, 330);
    } else if (S.b) { c.save(); c.translate(640, 520); c.scale(0.6, 0.6); Art.boss(c, S.wd, T, 0); c.restore(); }
    else for (var j = 0; j < S.bl.length; j++) body(j, 640 + (j - (S.bl.length - 1) / 2) * 280, 480, 330, T * 0.4);
    if (S.cd >= 0) { var n = Math.ceil(S.cd); if (n !== lastCount) { lastCount = n; Sound.play('TICK'); } say(String(n), 640, 590, 130, '#ffe14d'); }
    else { say('Aponte a espada para a tela e segure firme', 640, 520, 42); for (var i = 0; i < S.aim.length; i++) { var x = 640 + (i - (S.aim.length - 1) / 2) * 200; pic(i, x, 620, 52); c.beginPath(); c.arc(x, 620, 66, -Math.PI / 2, -Math.PI / 2 + TAU * S.aim[i]); c.strokeStyle = '#8fe36b'; c.lineWidth = 12; c.stroke(); } }
  }
  function wrap(text, x, y, size, max) { c.font = 'bold ' + size + 'px ' + FONT; var line = '', rows = []; text.split(' ').forEach(function (w) { if (line && c.measureText(line + ' ' + w).width > max) { rows.push(line); line = w; } else line = line ? line + ' ' + w : w; }); rows.push(line); rows.forEach(function (r, i) { say(r, x, y + (i - (rows.length - 1) / 2) * size * 1.25, size); }); }

  function nodeAt(i) { var w = i / 5 | 0, s = i % 5; if (w % 2) s = 4 - s; return { x: 270 + s * 200 + (w % 2 ? 40 : 0), y: 612 - w * 122 - Math.sin(s / 4 * Math.PI) * 24 }; }
  function map() {
    var i, p, w, stars = S.stars; backdrop(4); veil(0.5);
    for (w = 0; w < 5; w++) { var y = 612 - w * 122; Art.box(c, 60, y - 44, 1160, 92, 46, ['#4f8a5a', '#2c7a66', '#8458bd', '#b5607f', '#4b4a9c'][w], 5); wrap(WORLDS[w], 150, y + 3, 21, 130); }
    c.beginPath(); for (i = 0; i < 25; i++) { p = nodeAt(i); if (i) c.lineTo(p.x, p.y); else c.moveTo(p.x, p.y); } c.strokeStyle = '#ffe9b8'; c.lineWidth = 12; c.lineJoin = 'round'; c.setLineDash && c.setLineDash([2, 22]); c.lineCap = 'round'; c.stroke(); c.setLineDash && c.setLineDash([]);
    for (i = 0; i < 25; i++) { p = nodeAt(i); var open = i === 0 || +stars[i - 1] > 0, sel = i === S.sel, r = (i % 5 === 4 ? 36 : 28) * (sel ? 1.1 + 0.06 * Math.sin(T * 6) : 1);
      Art.oval(c, p.x, p.y, r, r, sel ? '#ffe14d' : open ? '#ff9f5a' : '#6b6088', 6); if (i % 5 === 4) { c.save(); c.translate(p.x, p.y - 4); c.scale(0.8, 0.8); Art.path(c, [-20, 14, -24, -16, -10, -2, 0, -20, 10, -2, 24, -16, 20, 14], open ? '#fff3c0' : '#8d83a8', 4); c.restore(); } else say(String(i % 5 + 1), p.x, p.y, 28, '#fff');
      if (+stars[i]) for (w = 0; w < +stars[i]; w++) Art.star(c, p.x + (w - (stars[i] - 1) / 2) * 22, p.y + r + 6, 11, '#ffd34d', 3); }
    p = nodeAt(S.sel); for (i = 0; i < players.length; i++) body(i, p.x + (players.length > 1 ? (i ? 44 : -44) : 0), p.y - 18, 128, T * 0.6);
    var total = 0; for (i = 0; i < 25; i++) total += +stars[i];
    say('Acorda, Zumbi!', 640, 34, 40, '#ffe14d'); Art.star(c, 1140, 34, 20, '#ffd34d', 5); say(total + '/75', 1168, 36, 26, '#fff', 'left'); say('Escolha a fase no celular', 640, 694, 26);
  }

  function result(dt) {
    var n = S.sc.length, i; backdrop(S.wd); dawn(S.won ? 1 : 0); veil(S.won ? 0.15 : 0.55);
    if (S.won && Math.random() < dt * 5) burst(150 + Math.random() * 980, 120 + Math.random() * 200, 12, 0.8);
    say(S.won ? (S.b ? 'Acordou o chefe!' : 'Todo mundo acordado!') : 'Você cochilou…', 640, 66, 66, S.won ? '#ffe14d' : '#c9b8ff'); if (S.won) starsRow(S.c > 0.4 ? Math.min(S.rs, Math.floor((S.c - 0.4) / 0.4) + 1) : 0, 640, 160, 44); else say('Lave o rosto e tente de novo!', 640, 140, 34);
    for (i = 0; i < n; i++) { var x = n > 1 ? 380 + i * 520 : 640; body(i, x, 545, 330, S.won ? T : T * 0.15); var side = n > 1 ? x : 0;
      if (n > 1) { say((players[i] || {}).name || '', side, 572, 30, COLORS[i]); say(S.sc[i] + ' pontos · ' + S.wk[i] + ' acordados', side, 606, 26); }
      else { say(S.sc[0] + ' pontos', 330, 300, 40, '#ffd34d'); say(S.wk[0] + ' acordados', 330, 350, 32); say('Sequência: ' + S.bc, 330, 396, 32); }
      var aw = S.aw[i] || []; for (var j = 0; j < Math.min(aw.length, 4); j++) { var ax = n > 1 ? x + (i ? 175 : -175) : 960, ay = 290 + j * 62; Art.box(c, ax - 150, ay - 25, 300, 50, 25, '#4b3a8c', 4); Art.star(c, ax - 122, ay, 17, '#ffd34d', 4); say(aw[j], ax + 16, ay, 22, '#fff', 'center', 230); } }
    if (n > 1 && S.won) say(S.sc[0] === S.sc[1] ? 'Empate perfeito!' : 'Dupla incrível!', 640, 400, 34, '#fff');
    if (S.c > 3) say(S.won && !S.last ? 'Corte para baixo: próxima fase' : 'Corte para baixo: jogar de novo', 640, 672, 34, Math.sin(T * 5) > -0.3 ? '#fff' : '#ffe14d'); effects(dt);
  }

  function lobby() {
    backdrop(0); veil(0.35); say('Acorda, Zumbi!', 640, 130, 104, '#ffe14d'); [2, 1, 6].forEach(function (f, i) { c.save(); c.translate(330 + i * 310, 640); c.scale(0.62, 0.62); if (i === 1) Art.neighbor(c, 2, T, true); else Art.foe(c, f, 0, T + i, 0, 1); c.restore(); });
    if (wait) { say('No celular, confirme esta tela:', 640, 225, 40); say(String(wait), 640, 300, 96, '#fff'); } else say(status, 640, 240, 36);
  }

  function frame(now) {
    raf(frame); var dt = Math.min(0.05, (now - last) / 1000 || 0.016); last = now; T += dt;
    if (!S) return lobby();
    if (S.m === 'MAP') map(); else if (S.m === 'READY') ready(); else if (S.m === 'RESULT') result(dt);
    else { stagePlay(S.m === 'PAUSE' ? 0 : dt); if (S.m === 'PAUSE') { veil(0.6); say('Pausa', 640, 310, 110, '#ffe14d'); say(S.gone ? S.gone + ' saiu. Continue pelo celular.' : 'Continue pelo celular', 640, 410, 38); } }
  }

  go.onclick = function () {
    go.style.display = 'none'; Sound.start(); var e = document.documentElement, f = e.requestFullscreen || e.webkitRequestFullscreen; if (f) try { var r = f.call(e); if (r && r['catch']) r['catch'](function () {}); } catch (x) {}
  };
  if (hash.indexOf('embed=') === 0) { go.style.display = 'none'; Sound.start(); }
  connect(); raf(frame);
})();
