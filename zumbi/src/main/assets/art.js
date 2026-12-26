// Desenhos do jogo. Só recursos antigos de JavaScript, porque navegador de TV costuma ser velho.
var Art = (function () {
  'use strict';
  var TAU = Math.PI * 2, INK = '#2a1746';

  function hsl(h, s, l, a) { return 'hsla(' + (((h % 360) + 360) % 360) + ',' + s + '%,' + l + '%,' + (a === undefined ? 1 : a) + ')'; }
  function rnd(seed) { return function () { seed = (seed * 16807) % 2147483647; return seed / 2147483647; }; }

  function shape(c, fill, line) {
    if (fill) { c.fillStyle = fill; c.fill(); }
    if (line !== 0) { c.strokeStyle = INK; c.lineWidth = line || 7; c.lineJoin = c.lineCap = 'round'; c.stroke(); }
  }
  function oval(c, x, y, rx, ry, fill, line, turn) {
    c.save(); c.translate(x, y); c.rotate(turn || 0); c.scale(1, ry / rx);
    c.beginPath(); c.arc(0, 0, rx, 0, TAU); c.restore(); shape(c, fill, line);
  }
  function box(c, x, y, w, h, r, fill, line) {
    c.beginPath(); c.moveTo(x + r, y);
    c.arcTo(x + w, y, x + w, y + h, r); c.arcTo(x + w, y + h, x, y + h, r);
    c.arcTo(x, y + h, x, y, r); c.arcTo(x, y, x + w, y, r); c.closePath(); shape(c, fill, line);
  }
  function path(c, pts, fill, line, open) {
    c.beginPath(); c.moveTo(pts[0], pts[1]);
    for (var i = 2; i < pts.length; i += 2) c.lineTo(pts[i], pts[i + 1]);
    if (!open) c.closePath(); shape(c, open ? null : fill, line);
  }
  function limb(c, x1, y1, x2, y2, w, color) {
    c.lineCap = 'round'; c.beginPath(); c.moveTo(x1, y1); c.lineTo(x2, y2);
    c.strokeStyle = INK; c.lineWidth = w + 12; c.stroke(); c.strokeStyle = color; c.lineWidth = w; c.stroke();
  }
  function star(c, x, y, r, fill, line, turn) {
    c.beginPath();
    for (var i = 0; i < 10; i++) {
      var a = (turn || 0) - Math.PI / 2 + i * Math.PI / 5, q = i % 2 ? r * 0.48 : r;
      c.lineTo(x + Math.cos(a) * q, y + Math.sin(a) * q);
    }
    c.closePath(); shape(c, fill, line);
  }
  function closedEye(c, x, y, r) { c.beginPath(); c.arc(x, y - r * 0.4, r, 0.25 * Math.PI, 0.75 * Math.PI); shape(c, null, 7); }
  function openEye(c, x, y, r) { oval(c, x, y, r, r * 1.15, '#fff', 5); oval(c, x + r * 0.15, y + r * 0.1, r * 0.5, r * 0.6, INK, 0); oval(c, x + r * 0.35, y - r * 0.25, r * 0.2, r * 0.2, '#fff', 0); }
  function dizzyEye(c, x, y, r) { path(c, [x - r, y - r, x + r, y + r], null, 7, 1); path(c, [x + r, y - r, x - r, y + r], null, 7, 1); }
  function eyes(c, x, y, gap, r, mood) {
    var f = mood === 'dizzy' ? dizzyEye : mood === 'awake' ? openEye : closedEye;
    f(c, x - gap, y, r); f(c, x + gap, y, r);
  }

  var SKINS = ['#f7cfa6', '#e0a878', '#b97a4c', '#8a5634', '#fbdcc0', '#6e4228'];
  var HAIRS = ['#3a2416', '#e8b04a', '#1f1a24', '#c4552d', '#d9d3cf', '#7a4a2a'];
  // Cada mundo tem seis vizinhos: quatro pessoas e dois animais.
  function kind(look) { return look % 6 === 4 ? 'cat' : look % 6 === 5 ? 'dog' : 'person'; }

  // Vizinho de pé, com os pés em (0,0) e uns 430 de altura. asleep: versão zumbi de pijama.
  function neighbor(c, look, t, asleep, mood, pot) {
    var hue = look * 67 + 200, k = kind(look), skin = SKINS[(look * 5 + (look / 6 | 0)) % 6], hair = HAIRS[(look * 7 + (look / 6 | 0)) % 6];
    var fur = ['#f0a24e', '#9a8fa8', '#6b5a55', '#f3e3cd', '#c98b5a'][(look / 6 | 0) % 5];
    var base = k === 'person' ? skin : fur;
    var face = asleep ? '#9fd6a0' : base, sway = Math.sin(t * 3 + look) * (asleep ? 0.06 : 0.03);
    var cloth = hsl(hue, 62, 62), dark = hsl(hue, 55, 48), m = mood || (asleep ? 'sleep' : 'awake');
    c.save(); c.rotate(sway);
    var step = Math.sin(t * 6 + look) * 14;
    limb(c, -38, -95, -40, -14 - Math.max(0, step), 44, cloth); limb(c, 38, -95, 40, -14 - Math.max(0, -step), 44, cloth);
    oval(c, -48, -10 - Math.max(0, step), 40, 20, hsl(hue + 150, 70, 72)); oval(c, 48, -10 - Math.max(0, -step), 40, 20, hsl(hue + 150, 70, 72));
    if (k !== 'person') limb(c, 70, -110, 125, -160 + Math.sin(t * 5) * 20, 18, face);
    box(c, -82, -245, 164, 170, 52, cloth);
    c.save(); c.beginPath(); c.rect(-76, -235, 152, 152); c.clip();
    c.fillStyle = dark;
    if (look % 3 === 0) for (var s = -60; s < 70; s += 40) c.fillRect(s, -250, 14, 180);
    else if (look % 3 === 1) for (s = 0; s < 9; s++) { c.beginPath(); c.arc(-50 + (s % 3) * 50, -215 + (s / 3 | 0) * 50, 9, 0, TAU); c.fill(); }
    else for (s = -225; s < -80; s += 44) c.fillRect(-90, s, 180, 14);
    c.restore();
    var lift = asleep ? Math.sin(t * 2 + look) * 12 : 0;
    if (asleep) { // Braços esticados, mãos moles.
      limb(c, -70, -215, -128, -205 + lift, 34, cloth); limb(c, 70, -215, 128, -205 - lift, 34, cloth);
      oval(c, -146, -192 + lift, 22, 26, face); oval(c, 146, -192 - lift, 22, 26, face);
    } else {
      limb(c, -70, -215, -125, -300 + Math.sin(t * 12) * 18, 34, cloth); limb(c, 70, -215, 125, -300 - Math.sin(t * 12) * 18, 34, cloth);
      oval(c, -132, -318 + Math.sin(t * 12) * 18, 23, 23, face); oval(c, 132, -318 - Math.sin(t * 12) * 18, 23, 23, face);
    }
    c.save(); c.translate(0, -315); c.rotate(asleep ? Math.sin(t * 1.7 + look) * 0.13 : 0);
    if (k === 'cat') { path(c, [-82, -40, -86, -118, -26, -78], face); path(c, [82, -40, 86, -118, 26, -78], face); }
    if (k === 'dog') { oval(c, -92, -10, 26, 58, hsl(25, 30, 36), 7, 0.25); oval(c, 92, -10, 26, 58, hsl(25, 30, 36), 7, -0.25); }
    if (k === 'person' && look % 2) oval(c, 0, -6, 104, 98, hair);
    oval(c, 0, 0, 92, 84, face);
    if (k === 'person') {
      c.beginPath(); c.moveTo(-90, -18);
      if (look % 3 === 0) c.bezierCurveTo(-90, -120, 90, -120, 90, -18), c.bezierCurveTo(50, -50, -10, -62, -90, -18);
      else if (look % 3 === 1) { c.bezierCurveTo(-85, -115, 85, -115, 90, -18); c.lineTo(58, -38); c.lineTo(34, -20); c.lineTo(6, -42); c.lineTo(-24, -20); c.lineTo(-56, -40); }
      else { c.bezierCurveTo(-100, -110, 100, -110, 90, -18); c.bezierCurveTo(70, -72, -70, -72, -90, -18); }
      c.closePath(); shape(c, hair);
    } else {
      oval(c, 0, 26, 40, 28, asleep ? '#c8ecc6' : '#fff6ea', 0);
      path(c, [-12, 10, 12, 10, 0, 23], INK, 3);
    }
    oval(c, -56, 26, 16, 10, 'rgba(255,110,140,.45)', 0); oval(c, 56, 26, 16, 10, 'rgba(255,110,140,.45)', 0);
    eyes(c, 0, -2, 36, 17, m);
    if (m === 'awake') { c.beginPath(); c.arc(0, 26, 24, 0.1, Math.PI - 0.1); c.closePath(); shape(c, '#c23b5e', 5); }
    else oval(c, 0, 42, 13 + Math.sin(t * 2 + look) * 4, 11 + Math.sin(t * 2 + look) * 6, '#5b2a52', 5);
    if (pot) {
      box(c, -92, -128, 184, 92, 24, '#a9b4c6'); box(c, -104, -52, 208, 20, 10, '#cfd8e6'); limb(c, 100, -95, 158, -108, 16, '#5a4a6a');
      oval(c, -45, -92, 16, 26, 'rgba(255,255,255,.55)', 0);
    } else if (asleep) { // Touca de dormir.
      c.beginPath(); c.moveTo(-84, -48); c.quadraticCurveTo(-30, -190, 70, -150); c.quadraticCurveTo(130, -120, 118, -60 + lift);
      c.quadraticCurveTo(96, -100, 84, -48); c.closePath(); shape(c, dark); oval(c, 118, -46 + lift, 20, 20, '#fff'); box(c, -92, -64, 184, 30, 15, '#fff');
    }
    c.restore(); c.restore();
  }

  function pillowBody(c, w, h, fill) {
    c.beginPath(); c.moveTo(-w, -h); c.quadraticCurveTo(0, -h * 0.72, w, -h); c.quadraticCurveTo(w * 0.82, 0, w, h);
    c.quadraticCurveTo(0, h * 0.72, -w, h); c.quadraticCurveTo(-w * 0.82, 0, -w, -h); c.closePath(); shape(c, fill);
  }

  function bat(c, t, mood) {
    c.save(); c.translate(0, -250 + Math.sin(t * 4) * 16);
    var f = Math.sin(t * 13) * 0.5;
    for (var s = -1; s < 2; s += 2) {
      c.save(); c.scale(s, 1); c.translate(70, -10); c.rotate(-f);
      path(c, [0, -25, 80, -95, 170, -60, 140, -20, 150, 25, 105, 5, 80, 45, 45, 15, 0, 35], '#7d5bc4'); c.restore();
    }
    path(c, [-70, -60, -62, -118, -24, -72], '#b79bf0'); path(c, [70, -60, 62, -118, 24, -72], '#b79bf0');
    pillowBody(c, 100, 76, '#d9c9ff'); eyes(c, 0, -8, 38, 17, mood || 'sleep');
    path(c, [-20, 26, -10, 46, 0, 26, 10, 46, 20, 26], '#fff', 5);
    c.restore();
  }
  function mushroom(c, t, mood) {
    var b = Math.sin(t * 3) * 8;
    c.beginPath(); c.moveTo(-62, -150); c.quadraticCurveTo(-90, 0, -58, 0); c.lineTo(58, 0); c.quadraticCurveTo(90, 0, 62, -150); c.closePath(); shape(c, '#ffeed6');
    eyes(c, 0, -92, 30, 16, mood || 'sleep'); oval(c, 0, -48, 14, 12 + b, '#8a3b52', 5);
    c.beginPath(); c.moveTo(-160, -140 - b); c.bezierCurveTo(-160, -340 - b, 160, -340 - b, 160, -140 - b); c.quadraticCurveTo(0, -98, -160, -140 - b); c.closePath(); shape(c, '#ff6f61');
    oval(c, -78, -196 - b, 28, 22, '#fff', 0, -0.4); oval(c, 6, -246 - b, 34, 24, '#fff', 0); oval(c, 88, -186 - b, 24, 20, '#fff', 0, 0.4);
  }
  function spider(c, t, mood) {
    var y = -230 + Math.sin(t * 2.4) * 24;
    c.beginPath(); c.moveTo(150, -760); c.lineTo(0, y - 80); c.strokeStyle = '#ffd1e6'; c.lineWidth = 9; c.stroke();
    for (var s = -1; s < 2; s += 2) for (var i = 0; i < 4; i++) {
      var a = -0.5 + i * 0.42, w = Math.sin(t * 7 + i) * 10;
      limb(c, s * 70, y, s * (130 + Math.cos(a) * 20), y - 60 + i * 34 + w, 9, '#c94f8c'); limb(c, s * (130 + Math.cos(a) * 20), y - 60 + i * 34 + w, s * (150 + i * 4), y + 10 + i * 40 + w, 9, '#c94f8c');
    }
    oval(c, 0, y, 100, 96, '#ff8fc0'); c.save(); c.beginPath(); c.arc(0, y, 92, 0, TAU); c.clip(); c.strokeStyle = '#d9568f'; c.lineWidth = 7;
    for (i = -4; i < 5; i++) { c.beginPath(); c.arc(i * 44, y - 130, 130, 0, TAU); c.stroke(); } c.restore();
    oval(c, 0, y + 14, 66, 44, '#ffe3ef', 5); eyes(c, 0, y + 6, 28, 15, mood || 'sleep'); oval(c, 0, y + 38, 9, 7, INK, 0);
  }
  function jelly(c, t, mood) {
    var w = Math.sin(t * 4) * 12;
    oval(c, 0, -120, 150 + w, 140 - w, 'rgba(120,240,200,.55)'); oval(c, -58, -186, 28, 18, 'rgba(255,255,255,.8)', 0, -0.6);
    // Patinho de borracha dormindo dentro da bolha.
    oval(c, 0, -80, 66, 42, '#ffd94d', 5); oval(c, 26, -136, 38, 36, '#ffd94d', 5); path(c, [54, -138, 88, -126, 54, -118], '#ff8c3b', 4);
    if (mood === 'dizzy') dizzyEye(c, 34, -144, 8); else if (mood === 'awake') openEye(c, 34, -144, 9); else closedEye(c, 34, -140, 10);
  }
  function pillow(c, t) { c.save(); c.translate(0, -230); c.rotate(t * 5); pillowBody(c, 88, 62, '#fff'); path(c, [-40, -30, 40, 30], null, 5, 1); path(c, [40, -30, -40, 30], null, 5, 1); c.restore(); }

  function foe(c, type, look, t, dizzy, hits) {
    var m = dizzy > 0 ? 'dizzy' : null;
    if (type === 0) neighbor(c, look, t, true, m); else if (type === 1) bat(c, t, m); else if (type === 2) mushroom(c, t, m);
    else if (type === 3) spider(c, t, m); else if (type === 4) pillow(c, t); else if (type === 5) neighbor(c, look, t, true, m, hits > 1); else jelly(c, t, m);
  }

  // Chefes: pés em (0,0), uns 620 de altura.
  function boss(c, w, t, dizzy, happy) {
    var m = happy ? 'awake' : dizzy > 0 ? 'dizzy' : 'sleep', b = Math.sin(t * 2) * 10, i;
    c.save(); if (dizzy > 0) c.rotate(Math.sin(t * 30) * 0.03);
    if (w === 0) { // Prefeito: faixa, cartola e bigode.
      limb(c, -150, -300, -270, -210 + b, 60, '#3d5aa8'); limb(c, 150, -300, 270, -210 - b, 60, '#3d5aa8'); oval(c, -284, -196 + b, 38, 38, '#9fd6a0'); oval(c, 284, -196 - b, 38, 38, '#9fd6a0');
      oval(c, 0, -190, 215, 200, '#4a6cc7'); path(c, [-150, -330, -90, -360, 175, -80, 120, -45], '#ffd34d'); oval(c, 0, -190, 14, 14, '#fff', 5);
      oval(c, -90, -10, 80, 30, '#33264d'); oval(c, 90, -10, 80, 30, '#33264d');
      oval(c, 0, -420, 140, 122, '#9fd6a0'); eyes(c, 0, -430, 52, 26, m); oval(c, 0, -398, 26, 20, '#7dbd80', 6);
      c.beginPath(); c.moveTo(0, -376); c.bezierCurveTo(40, -410, 100, -390, 122, -350); c.bezierCurveTo(70, -350, 30, -340, 0, -362); c.bezierCurveTo(-30, -340, -70, -350, -122, -350); c.bezierCurveTo(-100, -390, -40, -410, 0, -376); shape(c, '#e8e1da');
      box(c, -90, -680, 180, 160, 14, '#33264d'); c.fillStyle = '#ff6f8f'; c.fillRect(-86, -556, 172, 30); box(c, -140, -530, 280, 28, 14, '#33264d');
    } else if (w === 1) { // Urso.
      oval(c, 0, -190, 220, 210, '#8a5a3c'); oval(c, 0, -170, 140, 145, '#d9a878', 0); limb(c, -180, -270, -265, -170 + b, 74, '#8a5a3c'); limb(c, 180, -270, 265, -170 - b, 74, '#8a5a3c');
      oval(c, -100, -12, 78, 36, '#6e452d'); oval(c, 100, -12, 78, 36, '#6e452d');
      oval(c, -118, -540, 52, 52, '#8a5a3c'); oval(c, 118, -540, 52, 52, '#8a5a3c'); oval(c, 0, -450, 158, 132, '#8a5a3c'); oval(c, 0, -412, 80, 58, '#e8c49c', 5);
      oval(c, 0, -442, 28, 18, INK, 0); eyes(c, 0, -480, 62, 24, m); oval(c, 0, -390, 24, 16 + b, '#5b2a52', 5);
      c.beginPath(); c.moveTo(-105, -545); c.quadraticCurveTo(-20, -700, 130, -640); c.quadraticCurveTo(60, -610, 105, -545); c.closePath(); shape(c, '#5fc27e'); oval(c, 136, -634, 26, 26, '#fff');
    } else if (w === 2) { // Traça de óculos com asas de livro.
      for (var s = -1; s < 2; s += 2) { c.save(); c.scale(s, 1); c.translate(70, -330); c.rotate(Math.sin(t * 5) * 0.18);
        path(c, [0, -30, 250, -170, 290, 60, 0, 120], '#c0563f'); path(c, [10, -14, 234, -140, 268, 40, 10, 98], '#fff3d6', 4);
        for (i = 0; i < 5; i++) path(c, [40, 0 + i * 20, 220, -82 + i * 26], null, 4, 1); c.restore(); }
      for (i = 0; i < 4; i++) oval(c, 0, -80 - i * 62, 78 + i * 7, 50, i % 2 ? '#e9d5a8' : '#cfae78');
      oval(c, 0, -430, 135, 120, '#f1e0b8'); limb(c, -50, -535, -100, -630 + b, 8, INK); limb(c, 50, -535, 100, -630 - b, 8, INK); oval(c, -102, -636 + b, 18, 18, '#ff9f5a'); oval(c, 102, -636 - b, 18, 18, '#ff9f5a');
      oval(c, -56, -440, 50, 50, 'rgba(190,230,255,.7)', 9); oval(c, 56, -440, 50, 50, 'rgba(190,230,255,.7)', 9); eyes(c, 0, -436, 56, 24, m); oval(c, 0, -362, 18, 12 + b * 0.6, '#5b2a52', 5);
    } else if (w === 3) { // Máquina de travesseiros.
      limb(c, -190, -300, -300, -230 + b, 40, '#aeb9cc'); limb(c, 190, -300, 300, -230 - b, 40, '#aeb9cc'); oval(c, -314, -216 + b, 46, 46, '#ff9f5a'); oval(c, 314, -216 - b, 46, 46, '#ff9f5a');
      box(c, -170, -60, 340, 60, 26, '#5a4a6a'); for (i = 0; i < 4; i++) oval(c, -120 + i * 80, -30, 20, 20, '#aeb9cc', 5);
      c.save(); c.translate(0, -290); pillowBody(c, 235, 220 + b, '#ffd9e6'); c.restore(); box(c, -130, -200, 260, 96, 20, '#7de0d0'); for (i = 0; i < 3; i++) oval(c, -80 + i * 80, -152, 22, 22, ['#ff6f8f', '#ffd34d', '#8fe36b'][(i + (t * 2 | 0)) % 3], 5);
      eyes(c, 0, -350, 78, 34, m); oval(c, 0, -268, 34, 18 + b, '#5b2a52', 6); limb(c, 0, -505, 0, -590, 14, '#aeb9cc'); oval(c, 0, -606, 28, 28, Math.sin(t * 6) > 0 ? '#ff5b6e' : '#ffb3bd');
    } else { // Rei Bocejo: nuvem de sono com coroa e manto.
      path(c, [-120, -400, -290, 0, 290, 0, 120, -400], '#7a3bb0'); for (i = 0; i < 7; i++) oval(c, -270 + i * 90, -8, 52, 34, '#fff');
      limb(c, -150, -300, -280, -330 + b * 2, 60, '#7a3bb0'); limb(c, 150, -300, 280, -330 - b * 2, 60, '#7a3bb0'); oval(c, -296, -334 + b * 2, 38, 38, '#b7a8f5'); oval(c, 296, -334 - b * 2, 38, 38, '#b7a8f5');
      oval(c, -110, -400, 85, 75, '#b7a8f5'); oval(c, 110, -400, 85, 75, '#b7a8f5'); oval(c, 0, -440, 160, 140, '#b7a8f5'); oval(c, -80, -400, 80, 66, '#b7a8f5', 0); oval(c, 80, -400, 80, 66, '#b7a8f5', 0);
      eyes(c, 0, -470, 60, 30, m); if (happy) { c.beginPath(); c.arc(0, -400, 48, 0, Math.PI); c.closePath(); shape(c, '#c23b5e', 6); } else oval(c, 0, -385, 48, 40 + b * 1.6, '#4a1d5c', 8);
      path(c, [-110, -560, -130, -690, -62, -625, 0, -715, 62, -625, 130, -690, 110, -560], '#ffd34d'); for (i = -1; i < 2; i++) oval(c, i * 62, -588, 14, 14, ['#ff5b6e', '#5ad0ff', '#8fe36b'][i + 1], 4);
    }
    c.restore();
  }

  var CUTS = ['#5ce1ff', '#ffe14d', '#ff8ad1', '#a5ff6b'];
  // Sinal do golpe pedido: cor e forma diferentes para cada um.
  function mark(c, cut, r, pulse) {
    oval(c, 0, 0, r * 1.25, r * 1.25, 'rgba(26,12,58,.82)', 0);
    c.save();
    if (cut === 3) {
      c.lineWidth = r * 0.16; c.strokeStyle = CUTS[3]; c.beginPath(); c.arc(0, 0, r * (0.95 - 0.35 * pulse), 0, TAU); c.stroke(); oval(c, 0, 0, r * 0.32, r * 0.32, CUTS[3], 0);
    } else {
      c.rotate(cut === 0 ? 0 : cut === 1 ? Math.PI / 2 : Math.PI * 0.75);
      var o = cut === 1 ? pulse * r * 0.25 - r * 0.1 : 0; c.fillStyle = CUTS[cut];
      c.beginPath(); c.moveTo(r + o, 0); c.lineTo(r * 0.35 + o, -r * 0.55); c.lineTo(r * 0.35 + o, -r * 0.2);
      if (cut === 1) { c.lineTo(-r * 0.9 + o, -r * 0.2); c.lineTo(-r * 0.9 + o, r * 0.2); }
      else { c.lineTo(-r * 0.35, -r * 0.2); c.lineTo(-r * 0.35, -r * 0.55); c.lineTo(-r, 0); c.lineTo(-r * 0.35, r * 0.55); c.lineTo(-r * 0.35, r * 0.2); }
      c.lineTo(r * 0.35 + o, r * 0.2); c.lineTo(r * 0.35 + o, r * 0.55); c.closePath(); c.fill();
    }
    c.restore();
  }

  function sun(c, x, y, r, on) {
    c.save(); c.translate(x, y); c.globalAlpha *= on ? 1 : 0.35;
    for (var i = 0; i < 8; i++) { c.rotate(TAU / 8); path(c, [-r * 0.22, -r * 0.8, r * 0.22, -r * 0.8, 0, -r * 1.25], on ? '#ff9f3b' : '#8d83a8', 0); }
    oval(c, 0, 0, r * 0.78, r * 0.78, on ? '#ffd34d' : '#a79fc0', 3); if (on) { oval(c, -r * 0.25, -r * 0.1, r * 0.09, r * 0.13, INK, 0); oval(c, r * 0.25, -r * 0.1, r * 0.09, r * 0.13, INK, 0); c.beginPath(); c.arc(0, r * 0.1, r * 0.28, 0.2, Math.PI - 0.2); shape(c, null, 3); }
    c.restore();
  }

  // --- cenários, desenhados uma vez só ---
  var SKY = [['#241a5c', '#6a4bb0', '#f29a8e'], ['#0c2b3f', '#1f6b62', '#b6d77a'], ['#2a1458', '#6b3fa8', '#ffb5d8'], ['#4a1f52', '#b8517a', '#ffc27a'], ['#0f1240', '#3b3494', '#c79bff']];
  var GROUND = [['#5a8f5a', '#3f6f4c'], ['#2f6b4a', '#1d4a3a'], ['#8a62c0', '#5f3f96'], ['#a8607a', '#7a3f62'], ['#4b4a86', '#2f2d63']];
  var ROAD = [['#e8c79a', '#c99f72'], ['#b58f62', '#8a6a48'], ['#f5e3c0', '#d3b98c'], ['#d6dbe8', '#a4acc4'], ['#d94f6a', '#a8324f']];
  var HORIZON = 330;

  function scene(w) {
    var cv = document.createElement('canvas'); cv.width = 1280; cv.height = 720;
    var c = cv.getContext('2d'), r = rnd(77 + w * 13), i, x, y, g = c.createLinearGradient(0, 0, 0, HORIZON + 30);
    g.addColorStop(0, SKY[w][0]); g.addColorStop(0.6, SKY[w][1]); g.addColorStop(1, SKY[w][2]); c.fillStyle = g; c.fillRect(0, 0, 1280, 720);
    if (w !== 3) {
      for (i = 0; i < 70; i++) { c.fillStyle = 'rgba(255,255,255,' + (0.3 + r() * 0.6) + ')'; c.beginPath(); c.arc(r() * 1280, r() * 230, 0.8 + r() * 1.8, 0, TAU); c.fill(); }
      var mx = [1050, 220, 960, 0, 240][w]; oval(c, mx, 100, 90, 90, 'rgba(255,244,200,.14)', 0); oval(c, mx, 100, 56, 56, '#fff2c4', 0); oval(c, mx - 18, 90, 10, 10, '#eedda0', 0); oval(c, mx + 16, 116, 14, 14, '#eedda0', 0);
    }
    if (w === 0) {
      hill(c, 300, 60, '#4c3c8f', r); hill(c, 325, 34, '#3d4f86', r);
      for (i = 0; i < 11; i++) { x = i * 124 - 20 + r() * 20; if (Math.abs(x + 50 - 640) > 130) house(c, x, HORIZON + 26, 92 + r() * 24, 80 + r() * 60, r); }
    } else if (w === 1) {
      hill(c, 310, 70, '#1a5058', r);
      for (i = 0; i < 26; i++) { x = i * 52 - 10; if (Math.abs(x - 640) > 110) tree(c, x + r() * 20, HORIZON + 14 + r() * 22, 0.5 + r() * 0.35, r); }
    } else if (w === 2) {
      for (i = 0; i < 6; i++) { x = 70 + i * 225; y = 110 + r() * 100; island(c, x, y, 0.55 + r() * 0.35, r); }
      for (i = 0; i < 12; i++) { x = i * 112 - 20; if (Math.abs(x + 50 - 640) > 120) shelf(c, x, HORIZON + 30, 96, 130 + r() * 90, r); }
    } else if (w === 3) {
      c.strokeStyle = 'rgba(60,20,60,.35)'; c.lineWidth = 5; for (i = 0; i < 9; i++) { c.beginPath(); c.moveTo(i * 160, 0); c.lineTo(i * 160, HORIZON); c.stroke(); }
      for (i = 0; i < 4; i++) { box(c, 60 + i * 320, 70, 150, 130, 70, '#ffdf9e', 9); c.fillStyle = 'rgba(255,255,255,.35)'; c.fillRect(130 + i * 320, 74, 8, 122); }
      for (i = 0; i < 3; i++) limb(c, -20, 235 + i * 26, 1300, 225 + i * 26, 12, ['#ff9f5a', '#7de0d0', '#c9a2ff'][i]);
      for (i = 0; i < 9; i++) { x = 40 + i * 150; if (Math.abs(x - 640) > 130) { box(c, x - 46, HORIZON - 70 - r() * 30, 92, 130, 16, hsl(330 + r() * 70, 55, 62)); oval(c, x, HORIZON - 30, 24, 24, '#ffe9a8', 5); } }
    } else {
      hill(c, 315, 60, '#2a2a72', r); castle(c, 640, HORIZON + 12);
      for (i = 0; i < 8; i++) { x = 60 + i * 165; if (Math.abs(x - 640) > 260) { oval(c, x, HORIZON + 10, 70, 34, '#8f86e0', 0); oval(c, x + 40, HORIZON + 4, 50, 28, '#a9a0f0', 0); } }
    }
    g = c.createLinearGradient(0, HORIZON, 0, 720); g.addColorStop(0, GROUND[w][0]); g.addColorStop(1, GROUND[w][1]); c.fillStyle = g; c.fillRect(0, HORIZON + 22, 1280, 400);
    g = c.createLinearGradient(0, HORIZON, 0, 720); g.addColorStop(0, ROAD[w][1]); g.addColorStop(1, ROAD[w][0]); path(c, [585, HORIZON + 22, 695, HORIZON + 22, 1330, 740, -50, 740], g, 0);
    c.strokeStyle = 'rgba(42,23,70,.16)';
    for (i = 1; i < 9; i++) { var f = 1 / (1 + 2.6 * (1 - i / 9)); y = 285 + 385 * f; c.lineWidth = 6 * f; c.beginPath(); c.moveTo(0, y); c.moveTo(640 - (y - 300) * 1.65, y); c.lineTo(640 + (y - 300) * 1.65, y); c.stroke(); }
    for (i = 0; i < 40; i++) { y = HORIZON + 40 + r() * r() * 340; x = r() * 1280; if (Math.abs(x - 640) > (y - 290) * 1.75) tuft(c, w, x, y, (y - 260) / 400, r); }
    return cv;
  }
  function hill(c, y, h, color, r) { c.beginPath(); c.moveTo(0, 400); c.lineTo(0, y); var p = r() * 6; for (var x = 0; x <= 1280; x += 20) c.lineTo(x, y - (Math.sin(x / 130 + p) + Math.sin(x / 57 + p * 2) * 0.4) * h * 0.5); c.lineTo(1280, 400); c.closePath(); shape(c, color, 0); }
  function house(c, x, y, w, h, r) {
    box(c, x, y - h, w, h, 6, hsl(r() * 360, 45, 58), 5); path(c, [x - 14, y - h + 4, x + w / 2, y - h - 54, x + w + 14, y - h + 4], hsl(r() * 40 + 340, 55, 45), 5);
    for (var i = 0; i < 2; i++) box(c, x + 14 + i * (w - 52), y - h + 20, 24, 26, 5, r() > 0.35 ? '#ffe28a' : '#4a3f7a', 4); box(c, x + w / 2 - 13, y - 42, 26, 42, 9, '#6b3f2a', 4);
  }
  function tree(c, x, y, s, r) { c.save(); c.translate(x, y); c.scale(s, s); limb(c, 0, 0, 0, -120, 26, '#6b4a34'); var h = 120 + r() * 50; oval(c, -44, -160, 62, 56, hsl(h, 38, 32), 6); oval(c, 46, -168, 62, 56, hsl(h, 38, 34), 6); oval(c, 0, -222, 76, 68, hsl(h, 40, 39), 6); oval(c, 0, -180, 60, 40, hsl(h, 40, 38), 0); c.restore(); }
  function shelf(c, x, y, w, h, r) { box(c, x, y - h, w, h, 6, '#7a4a32', 6); for (var yy = y - h + 10; yy < y - 34; yy += 42) { var xx = x + 9; c.fillStyle = '#3d2140'; c.fillRect(x + 8, yy, w - 16, 34); while (xx < x + w - 20) { var bw = 8 + r() * 8; c.fillStyle = hsl(r() * 360, 60, 62); c.fillRect(xx, yy + 4 + r() * 8, bw, 34); xx += bw + 1.5; } c.fillStyle = '#7a4a32'; c.fillRect(x + 4, yy + 34, w - 8, 8); } }
  function island(c, x, y, s, r) { c.save(); c.translate(x, y); c.scale(s, s); path(c, [-90, 0, 90, 0, 40, 60, 0, 88, -50, 55], '#6d4a96', 5); oval(c, 0, 0, 96, 22, '#a5d86e', 5); for (var i = 0; i < 4; i++) box(c, -46 + (i % 2) * 6, -26 - i * 22, 88, 22, 5, hsl(r() * 360, 60, 62), 4); c.restore(); }
  function castle(c, x, y) {
    for (var i = -2; i < 3; i++) { var h = 210 - Math.abs(i) * 38, w = i ? 74 : 110, cx = x + i * 88; box(c, cx - w / 2, y - h, w, h, 4, i % 2 ? '#6a5cc0' : '#7d6fd6', 5); path(c, [cx - w / 2 - 12, y - h + 4, cx, y - h - 84, cx + w / 2 + 12, y - h + 4], '#e0608a', 5); box(c, cx - 11, y - h + 26, 22, 36, 11, '#ffe28a', 4); }
    box(c, x - 34, y - 84, 68, 90, 32, '#2a1746', 5);
  }
  function tuft(c, w, x, y, s, r) {
    c.save(); c.translate(x, y); c.scale(s, s);
    if (w === 0) { for (var i = 0; i < 5; i++) oval(c, Math.cos(i * TAU / 5) * 11, -20 + Math.sin(i * TAU / 5) * 11, 8, 8, hsl(r() * 360, 80, 78), 0); oval(c, 0, -20, 7, 7, '#ffd34d', 0); }
    else if (w === 1) { box(c, -7, -26, 14, 26, 6, '#e9f5d0', 0); c.beginPath(); c.arc(0, -24, 24, Math.PI, TAU); c.closePath(); shape(c, hsl(160 + r() * 60, 80, 66), 0); }
    else if (w === 2) { c.rotate(r() - 0.5); box(c, -26, -14, 52, 14, 3, hsl(r() * 360, 60, 66), 3); c.fillStyle = '#fff'; c.fillRect(-20, -5, 44, 4); }
    else if (w === 3) { c.rotate(r() * 6); oval(c, 0, 0, 22, 7, 'rgba(255,255,255,.75)', 0); }
    else star(c, 0, -12, 13, 'rgba(255,240,170,.7)', 0, r());
    c.restore();
  }

  return { TAU: TAU, INK: INK, CUTS: CUTS, hsl: hsl, oval: oval, box: box, path: path, limb: limb, star: star, shape: shape, neighbor: neighbor, foe: foe, boss: boss, mark: mark, sun: sun, scene: scene, pillowBody: pillowBody };
})();
