// Treino do dia: a barra com 3 anilhas (A, B, C); a acesa é o próximo treino.
const ORDER = ["A", "B", "C"];
const PLAN = {
  A: { short: "Pernas e glúteos", full: "Pernas, glúteos e abdômen", list: [["Quadril na bola", "2x20 s"], ["Posterior sentado", "2x20 s"], ["Tornozelo", "1x15"], ["Prancha no bosu", "3x30 s"], ["Agachamento", "3x10"], ["Afundo com step", "3x10"], ["Flexora sentado", "3x10"], ["Adutor", "3x10"], ["Elevação pélvica", "3x10"], ["Panturrilha", "3x10"]] },
  B: { short: "Peito, costas e braços", full: "Peito, costas, ombros, tríceps e bíceps", list: [["Abrir o braço", "1x15"], ["Bastão em pé", "1x15"], ["Bastão ao alto", "1x15"], ["Prancha lateral", "3x30 s"], ["Supino inclinado", "3x10"], ["Crucifixo", "3x10"], ["Remada baixa", "3x10"], ["Puxada fechada", "3x10"], ["Remada alta", "3x10"], ["Elevação lateral", "3x10"], ["Tríceps coice", "3x10"], ["Rosca na fita", "3x10"]] },
  C: { short: "Costas e bíceps", full: "Costas, ombros, bíceps e abdômen", list: [["Rolo nas costas", "1x15"], ["Quadril na bola", "2x20 s"], ["Rotação do ombro", "2x15"], ["Abdominal no bosu", "3x30"], ["Puxada neutra", "3x10"], ["Remada no banco", "3x10"], ["Empurrar halteres", "3x10"], ["Rosca simultânea", "3x10"], ["Rosca martelo", "3x10"]] },
};
const M = Modifier, { Normal, Medium, SemiBold, Bold } = FontWeight;
const K = { ground: ColorProvider("#EDF0F5", "#22262E"), ink: ColorProvider("#14171C", "#F2F4F7"), soft: ColorProvider("#55585D", "#BABCC0"), line: ColorProvider("#9B9EA3", "#71747A"), accent: ColorProvider("#1F4FD1", "#9DBBFF"), onAccent: ColorProvider("#EDF0F5", "#22262E"), track: ColorProvider("#C8CBD0", "#454950") };
// SYSTEM
const edge = ctx => (ctx.width < 150 || ctx.height < 130 ? 16 : 20);
const say = (text, size, weight, color, m = M, more) => Text(String(text), m, { fontSize: size, fontWeight: weight, color, letterSpacing: 0, maxLines: 1, overflow: TextOverflow.Ellipsis, ...(more?.maxLines > 1 && size < 20 ? { lineHeight: size * 1.3 } : {}), ...more });
const heroSize = (value, room, most = 34) => [48, 34, 28].find(s => s <= most && [...String(value)].reduce((w, c) => w + (/[a-z .,:]/.test(c) ? 0.52 : c > '\u2E7F' ? 1 : 0.6), 0) * s <= room * 0.92) ?? 20;
const pill = (text, onClick, fill, ink, m = M, high = 40, icon, enabled = true) => Button(m.height(high), { onClick, enabled, shape: CircleShape, colors: ButtonDefaults.buttonColors({ containerColor: fill, contentColor: ink }), contentPadding: PaddingValues({ start: icon ? 12 : 14, end: icon ? 16 : 14 }) }, icon ? [Icon(icon, M.size(20), { bold: true }), Spacer(M.width(6))] : null, say(text, 15, FontWeight.SemiBold));
const quiet = (K, text, onClick, size = 15, m = M, high = 32) => OutlinedButton(m.height(high), { onClick, shape: CircleShape, border: BorderStroke(1, K.line), colors: ButtonDefaults.outlinedButtonColors({ contentColor: K.ink }), contentPadding: PaddingValues({ horizontal: 12 }) }, say(text, size, FontWeight.Medium));
const fits = (room, pitch, ctx) => Math.max(1, Math.floor(room / (pitch * Math.min(ctx.fontScale, 1.2)) + (ctx.fontScale > 1 ? 0.15 : 0)));
// DATES
const DAY = 86400000;
const dayAt = (year, month, day) => Date.UTC(year, month - 1, day) / DAY;
const FORMATS = new Map(), formatOf = (locale, options) => { const key = locale + JSON.stringify(options); if (!FORMATS.has(key)) FORMATS.set(key, new Intl.DateTimeFormat(locale, options)); return FORMATS.get(key); };
const dayOf = (when, zone) => {
  if (typeof when === "string" && /^\d{4}-\d{2}-\d{2}([T ][\d:.]+)?$/.test(when)) return dayAt(+when.slice(0, 4), +when.slice(5, 7), +when.slice(8, 10));
  if (typeof when === "number" && Math.abs(when) < 1e7) return when;
  const date = new Date(typeof when === "number" && when >= 1e9 && when < 4e9 ? when * 1000 : when ?? NaN), p = {};
  if (isNaN(date)) return NaN;
  for (const { type, value } of formatOf("en-US", { timeZone: zone, year: "numeric", month: "numeric", day: "numeric" }).formatToParts(date)) p[type] = +value;
  return dayAt(p.year, p.month, p.day);
};
const partsOf = day => { const d = new Date(day * DAY); return { year: d.getUTCFullYear(), month: d.getUTCMonth() + 1, n: d.getUTCDate(), weekday: d.getUTCDay() }; };
const midnights = (now, n = 3) => Array.from({ length: n }, (_, i) => { const d = new Date(now); return { at: new Date(d.getFullYear(), d.getMonth(), d.getDate() + i + 1).getTime() + 1000, state: {} }; });
// TREINO. log: { "dia": "A" }, um treino por dia.
const facts = ctx => {
  const s = ctx.state, today = dayOf(ctx.now, ctx.timeZone), days = Object.keys(s.log).map(Number).sort((a, b) => b - a), last = days[0];
  const lastW = last === undefined ? null : s.log[last], next = s.pick ?? (lastW ? ORDER[(ORDER.indexOf(lastW) + 1) % 3] : "A"), p = last === undefined ? null : partsOf(last);
  return { today, days, last, lastW, next, done: s.log[today] ?? null, date: p ? p.n + "/" + String(p.month).padStart(2, "0") : "" };
};

widget = {
  initialState: { log: {}, pick: null },
  refreshMinutes: 720,
  timeline(ctx) { return midnights(ctx.now); },
  actions: {
    done(ctx) {
      const f = facts(ctx);
      if (f.done) return;
      const keep = f.days.slice(0, 120);
      ctx.state.log = { ...Object.fromEntries(keep.map(d => [d, ctx.state.log[d]])), [f.today]: f.next };
      ctx.state.pick = null;
    },
    undo(ctx) {
      const f = facts(ctx);
      if (!f.done) return;
      const log = { ...ctx.state.log };
      delete log[f.today];
      ctx.state.log = log;
      ctx.state.pick = f.done;
    },
    pick(ctx, a) { if (ORDER.includes(a?.w)) ctx.state.pick = a.w; },
  },
  control: ctx => { const f = facts(ctx); return f.done ? { title: "Feito hoje", value: "Treino " + f.done, icon: "check", action: "done" } : { title: "Concluir treino", value: "Treino " + f.next, icon: "checkCircle", action: "done" }; },
  lockScreen: {
    circular: ctx => { const f = facts(ctx); return Box(M.fillMaxSize().semantics({ contentDescription: "Próximo treino: " + f.next }), { contentAlignment: Alignment.Center },
      Column(M.padding(10), { horizontalAlignment: Alignment.CenterHorizontally }, Text("Treino", { fontSize: 11, lineHeight: 13, letterSpacing: 0, maxLines: 1 }), Text(f.next, { fontSize: 20, fontWeight: Bold, lineHeight: 22, letterSpacing: 0 }))); },
    rectangular: ctx => { const f = facts(ctx); return Row(M.fillMaxSize().padding({ start: 18, end: 6 }), { verticalAlignment: Alignment.CenterVertically },
      Column(M.weight(1).padding({ vertical: 8 }), Text(ctx.width < 150 ? (f.done ? "Feito" : "Treino") : f.done ? "Feito hoje" : "Próximo", { fontSize: 12, letterSpacing: 0, maxLines: 1 }), Text((ctx.width < 150 ? "" : "Treino ") + (f.done ?? f.next), { fontSize: 17, fontWeight: Bold, letterSpacing: 0, maxLines: 1 })),
      f.done ? Icon("check", M.padding(12).size(20), { contentDescription: "Feito" }) : IconButton({ onClick: action("done") }, Icon("checkCircle", { contentDescription: "Concluir treino" }))); },
  },
  render(ctx) {
    const W = ctx.width, H = ctx.height, E = edge(ctx), f = facts(ctx), plan = PLAN[f.next], size = ctx.size, flat = size === "wide" && H < 160, wide = size === "wide";
    const col = wide ? (W - 2 * E - 16) / 2 : W - 2 * E;
    const low = size === "tall" && H < 330;
    const label = say(f.done && (size === "small" || low) ? f.done + " feito hoje" : low && f.date ? "Último " + f.date : col < 120 ? "Próximo" : "Próximo treino", W < 150 ? 13 : 15, Normal, K.soft);
    const room = size === "large" ? col - 114 : col, title = say("Treino " + f.next, heroSize("Treino B", room, H < 230 ? 28 : 34), Bold, K.ink);
    const muscles = (text, lines) => say(text, W < 180 ? 13 : 15, Normal, K.soft, M, { maxLines: lines, minLines: W < 210 || wide ? lines : 1 });
    const past = f.done ? "Treino " + f.done + " feito hoje" : f.last === undefined ? "Ainda sem registro" : "Último: " + f.lastW + ", " + f.date;
    const main = (m, high = 40) => f.done ? quiet(K, "Desfazer", action("undo"), 15, m, high) : pill("Feito", action("done"), K.accent, K.onAccent, m, high, W < 150 ? null : "check");
    // A barra: corre atrás das anilhas; cada anilha é um treino e pode ser escolhida.
    const barbell = (m, w, gap, inset, total) => Box(m, { contentAlignment: Alignment.Center },
      Canvas(M.size(total, 24), d => {
        const half = (3 * w + 2 * gap) / 2, c = total / 2, side = c - half, caps = side >= 22;
        for (const x of [0, c + half, c - half + w, c - half + 2 * w + gap]) { const out = x === 0 || x === c + half; d.drawRect({ color: K.line, topLeft: Offset(x, 8), size: Size(out ? side : gap, 8) }); }
        if (caps) for (const x of [c - half - 12, c + half + 4]) d.drawRoundRect({ color: K.accent, topLeft: Offset(x, 0), size: Size(8, 24), cornerRadius: CornerRadius(4) });
      }),
      Row(M.fillMaxSize().padding({ horizontal: inset }), { horizontalArrangement: Arrangement.spacedBy(gap, Alignment.CenterHorizontally) }, ORDER.map(k => {
        const on = k === f.next;
        return Box(M.width(w).fillMaxHeight().background(on ? K.accent : K.track, RoundedCornerShape(12)).selectable(on, action("pick", { w: k })).semantics({ contentDescription: "Treino " + k + (on ? ", próximo" : "") }), { contentAlignment: Alignment.Center },
          say(k, 20, Bold, on ? K.onAccent : K.ink));
      })));
    const plateW = (room, most) => Math.min(most, Math.floor((room - 8) / 3));
    const root = child => Surface({ color: K.ground, contentColor: K.ink }, child);

    if (flat) return root(Row(M.fillMaxSize().padding({ horizontal: E, vertical: 16 }), { verticalAlignment: Alignment.CenterVertically, horizontalArrangement: Arrangement.spacedBy(12) },
      Column(M.weight(1), say("Treino " + f.next, 20, Bold, K.ink), say(plan.short, 13, Normal, K.soft, M, { maxLines: H < 130 ? 1 : 2 })),
      W >= 330 ? barbell(M.width(136).fillMaxHeight(), 34, 4, 0, 136) : null, main(M)));
    if (wide) return root(Row(M.fillMaxSize().padding(E), { horizontalArrangement: Arrangement.spacedBy(12) },
      Column(M.weight(1).fillMaxHeight(), Column(M.fillMaxWidth(), { verticalArrangement: Arrangement.spacedBy(4) }, H >= 190 ? label : null, title, muscles(plan.short, 2)), Spacer(M.weight(1)), main(M.fillMaxWidth())),
      Column(M.width(Math.max(108, col)).fillMaxHeight(), { verticalArrangement: Arrangement.spacedBy(10), horizontalAlignment: Alignment.CenterHorizontally },
        barbell(M.fillMaxWidth().weight(1), plateW(Math.max(108, col) - (col > 130 ? 24 : 0), 56), 4, 0, Math.max(108, col)), say(past, 13, Normal, K.soft, M, { maxLines: 2 }))));
    const inset = W < 176 ? 12 : E, pw = plateW(W - 2 * inset - (W < 176 ? 0 : 24), 72);
    if (size === "small") return root(Column(M.fillMaxSize().padding({ vertical: E }),
      Column(M.padding({ horizontal: E }).fillMaxWidth(), { verticalArrangement: Arrangement.spacedBy(4) }, H >= 236 ? label : null, title, H >= 190 ? muscles(plan.short, 2) : null),
      barbell(M.fillMaxWidth().weight(1).padding({ vertical: 8 }), pw, 4, inset, W), main(M.padding({ horizontal: E }).fillMaxWidth(), H < 180 ? 36 : 40)));
    // tall e large: cabeçalho, barra, exercícios do treino
    const large = size === "large", plates = H >= 380 ? 64 : 44, k = Math.min(plan.list.length, fits(H - 2 * E - plates - (large ? 118 : low ? 152 : 176), large ? 36 : 38, ctx));
    const row = (i, [name, sets]) => Row(M.fillMaxWidth().fillParentMaxHeight(1 / k), { verticalAlignment: Alignment.CenterVertically, horizontalArrangement: Arrangement.spacedBy(8) },
      say(name, large ? 15 : 13, SemiBold, K.ink, M.weight(1), { maxLines: large ? 1 : 2 }), large || W >= 170 ? say(sets, large ? 15 : 13, Normal, K.soft, M.padding({ end: 2 })) : null);
    const head = Column(large ? M.weight(1) : M.fillMaxWidth(), { verticalArrangement: Arrangement.spacedBy(4) }, label, title, large ? null : muscles(plan.short, 2));
    return root(Column(M.fillMaxSize().padding({ vertical: E }),
      Row(M.padding({ horizontal: E }).fillMaxWidth(), { verticalAlignment: Alignment.CenterVertically, horizontalArrangement: Arrangement.spacedBy(12) }, head, large ? main(M) : null),
      large ? say(plan.full, 15, Normal, K.soft, M.padding({ horizontal: E, top: 4 }), { maxLines: 2, minLines: W < 380 ? 2 : 1 }) : null,
      barbell(M.fillMaxWidth().padding({ vertical: 10 }).height(plates), pw, 4, inset, W),
      low ? null : say(past, 13, Normal, K.soft, M.padding({ horizontal: E, bottom: 4 }), { maxLines: 2, minLines: W < 150 ? 2 : 1 }),
      LazyColumn(M.weight(1).padding({ horizontal: E }), itemsIndexed(plan.list, { key: i => f.next + i }, row)),
      large ? null : main(M.padding({ horizontal: E, top: 8 }).fillMaxWidth())));
  },
};
