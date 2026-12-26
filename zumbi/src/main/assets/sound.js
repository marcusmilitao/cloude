// Sons e música feitos na hora; nenhum arquivo de áudio.
var Sound = (function () {
  'use strict';
  var A = window.AudioContext || window.webkitAudioContext, ac = null, out, noise, beat = 0, next = 0, song = -1;

  function start() {
    if (ac || !A) { if (ac && ac.resume) ac.resume(); return; }
    ac = new A(); out = ac.createGain(); out.gain.value = 0.5; out.connect(ac.destination);
    noise = ac.createBuffer(1, ac.sampleRate, ac.sampleRate); var d = noise.getChannelData(0);
    for (var i = 0; i < d.length; i++) d[i] = Math.random() * 2 - 1;
    setInterval(music, 60);
  }
  function env(at, len, vol) {
    var g = ac.createGain(); g.gain.setValueAtTime(0.0001, at); g.gain.linearRampToValueAtTime(vol, at + 0.008);
    g.gain.exponentialRampToValueAtTime(0.0001, at + len); g.connect(out); return g;
  }
  function tone(type, from, to, len, vol, delay) {
    var t = ac.currentTime + (delay || 0), o = ac.createOscillator(); o.type = type; o.frequency.setValueAtTime(from, t);
    o.frequency.exponentialRampToValueAtTime(to, t + len); o.connect(env(t, len, vol)); o.start(t); o.stop(t + len + 0.02);
  }
  function hiss(freq, len, vol) {
    var t = ac.currentTime, s = ac.createBufferSource(), f = ac.createBiquadFilter(); s.buffer = noise; f.type = 'bandpass'; f.frequency.value = freq; f.Q.value = 1.2;
    s.connect(f); f.connect(env(t, len, vol)); s.start(t, Math.random() * 0.5, len + 0.02);
  }
  var SCALE = [523, 587, 659, 784, 880, 1047, 1175, 1319, 1568, 1760];
  function run(notes, step, vol) { for (var i = 0; i < notes.length; i++) tone('triangle', notes[i], notes[i], 0.28, vol, i * step); }

  function play(k, v) {
    if (!ac) return;
    if (k === 'SWISH') hiss(1500, 0.14, 0.12);
    else if (k === 'WAKE') { var n = SCALE[Math.min(v, 9)]; tone('sine', 300, 900, 0.09, 0.35); tone('triangle', n, n, 0.3, 0.3, 0.04); tone('triangle', n * 1.5, n * 1.5, 0.3, 0.18, 0.1); hiss(3500, 0.12, 0.2); }
    else if (k === 'BONK') tone('sine', 220, 110, 0.22, 0.4);
    else if (k === 'CRACK') { tone('square', 900, 700, 0.25, 0.1); tone('triangle', 1350, 1300, 0.4, 0.2); }
    else if (k === 'BLOCK') { tone('sine', 180, 320, 0.15, 0.45); hiss(500, 0.2, 0.3); }
    else if (k === 'HURT') { tone('sawtooth', 420, 130, 0.8, 0.14); tone('sine', 430, 135, 0.8, 0.25); }
    else if (k === 'READY_SPECIAL') run([784, 988, 1175], 0.09, 0.25);
    else if (k === 'SPECIAL') { run([523, 659, 784, 1047, 1319, 1568, 2093], 0.07, 0.3); hiss(6000, 0.9, 0.12); }
    else if (k === 'BOSS_HIT') { tone('sine', 160, 60, 0.3, 0.5); tone('square', 660, 990, 0.16, 0.1); hiss(2500, 0.15, 0.25); }
    else if (k === 'BOSS_MARK') tone('triangle', 660, 880, 0.18, 0.22);
    else if (k === 'BOSS_THROW') tone('sine', 700, 250, 0.35, 0.3);
    else if (k === 'WAVE') run([659, 784], 0.12, 0.25);
    else if (k === 'WIN') run([523, 523, 659, 784, 659, 784, 1047], 0.14, 0.32);
    else if (k === 'LOSE') run([523, 440, 392, 330], 0.25, 0.25);
    else if (k === 'TICK') tone('triangle', 660, 660, 0.12, 0.3);
    else if (k === 'GO') tone('triangle', 1047, 1047, 0.35, 0.35);
  }

  // Melodias curtas por mundo, em graus de uma escala pentatônica; -1 é pausa.
  var TUNES = [[0, 2, 4, 2, 3, -1, 2, 1, 0, 2, 3, 4, 2, -1, 1, -1], [4, -1, 3, 2, 0, -1, 2, 3, 4, 5, 3, -1, 2, 0, 1, -1], [5, 4, 2, 4, 5, -1, 7, 5, 4, 2, 0, 2, 4, -1, 2, -1],
    [0, 0, 3, 0, 4, 0, 3, 2, 1, 1, 4, 1, 5, 4, 2, -1], [0, -1, 1, 2, 4, -1, 5, 4, 7, -1, 5, 4, 2, 1, 0, -1]];
  var PENTA = [0, 2, 4, 7, 9, 12, 14, 16], KEYS = [262, 220, 294, 247, 196], TEMPO = [0.24, 0.27, 0.25, 0.2, 0.22];
  function music() {
    if (song < 0 || !ac) { next = 0; return; }
    if (next < ac.currentTime) next = ac.currentTime + 0.05;
    while (next < ac.currentTime + 0.18) {
      var n = TUNES[song][beat % 16], d = next - ac.currentTime, root = KEYS[song];
      if (n >= 0) { var f = root * Math.pow(2, PENTA[n] / 12); tone('triangle', f * 2, f * 2, 0.3, 0.07, d); }
      if (beat % 4 === 0) { var b = root / 2 * [1, 1.335, 1.5, 1.125][(beat / 4 | 0) % 4]; tone('sine', b, b, 0.42, 0.13, d); }
      next += TEMPO[song]; beat++;
    }
  }
  return { start: start, play: play, song: function (w) { if (w !== song) { song = w; beat = 0; } } };
})();
