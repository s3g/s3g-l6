import fs from "node:fs";
import path from "node:path";

const outputDir = process.argv[2];
if (!outputDir) throw new Error("usage: node generate-manual-diagrams.mjs OUTPUT_DIR");
fs.mkdirSync(outputDir, {recursive: true});

const W = 1280;
const H = 800;
const INK = "#171717";
const MID = "#70716f";
const SOFT = "#c8c9c6";
const SHADE = "#eeeeeb";
const PAPER = "#ffffff";
const GREEN = "#16824b";
const AMBER = "#a76500";
const FONT = "Arial, Helvetica, sans-serif";
const pages = ["MIX", "SENDS / EQ", "XFADE", "MOTION", "LFO SETUP", "SCENES", "SETUP"];

function esc(value) {
  return String(value).replaceAll("&", "&amp;").replaceAll("<", "&lt;")
      .replaceAll(">", "&gt;").replaceAll('"', "&quot;");
}

class Diagram {
  constructor(activePage, title, status = "CONNECT ZOOM L6 USB OR BLE MIDI") {
    this.nodes = [];
    this.rect(0, 0, W, H, PAPER, "none");
    this.rect(0, 0, W, 80, SHADE, "none");
    this.text(18, 49, "s3g  L6 CONTROLLER", 20, "start", INK, 600);
    let x = 280;
    const widths = [110, 165, 110, 125, 155, 130, 127];
    pages.forEach((page, i) => {
      this.button(x, 12, widths[i], 56, page, page === activePage);
      x += widths[i] + 10;
    });
    this.rect(0, 758, W, 42, SHADE, "none");
    this.text(18, 784, status, 12, "start", status.startsWith("L6") ? GREEN : AMBER, 500);
    this.text(1262, 784, "FACTORY MAP  /  CH 1  /  7-BIT CC", 11, "end", MID);
    this.title = title;
  }

  rect(x, y, w, h, fill = PAPER, stroke = INK, sw = 1) {
    this.nodes.push(`<rect x="${x}" y="${y}" width="${w}" height="${h}" fill="${fill}" stroke="${stroke}" stroke-width="${sw}"/>`);
  }

  line(x1, y1, x2, y2, stroke = INK, sw = 1) {
    this.nodes.push(`<line x1="${x1}" y1="${y1}" x2="${x2}" y2="${y2}" stroke="${stroke}" stroke-width="${sw}"/>`);
  }

  text(x, y, value, size = 11, anchor = "start", fill = INK, weight = 400) {
    this.nodes.push(`<text x="${x}" y="${y}" text-anchor="${anchor}" fill="${fill}" font-family="${FONT}" font-size="${size}" font-weight="${weight}">${esc(value)}</text>`);
  }

  panel(x, y, w, h, title) {
    this.rect(x, y, w, h, PAPER, INK, 1);
    this.rect(x, y, w, 30, SHADE, "none");
    this.line(x, y + 1, x + w, y + 1, INK, 2);
    this.text(x + 9, y + 21, title, 11, "start", INK, 500);
  }

  button(x, y, w, h, label, active = false) {
    this.rect(x, y, w, h, active ? "#d8d9d6" : PAPER, active ? INK : MID, active ? 2 : 1);
    this.text(x + w / 2, y + h / 2 + 4, label, 11, "middle", INK, active ? 600 : 400);
  }

  hSlider(x, y, w, h, value, label = "") {
    this.rect(x, y, w, h, PAPER, MID, 1);
    const cy = y + h / 2;
    this.line(x + 10, cy, x + w - 10, cy, SOFT, 4);
    const tx = x + 10 + Math.max(0, Math.min(1, value)) * (w - 20);
    this.rect(tx - 5, y + 5, 10, h - 10, MID, "none");
    if (label) this.text(x + w - 7, y + 15, label, 9, "end", MID);
  }

  vSlider(x, y, w, h, value, label = "") {
    this.rect(x, y, w, h, PAPER, MID, 1);
    const cx = x + w / 2;
    this.line(cx, y + 10, cx, y + h - 10, SOFT, 3);
    const ty = y + 10 + (1 - Math.max(0, Math.min(1, value))) * (h - 20);
    this.rect(x + 5, ty - 5, w - 10, 10, MID, "none");
    if (label) this.text(cx, y + h - 8, label, 9, "middle", MID);
  }

  save(filename, description) {
    const svg = `<?xml version="1.0" encoding="UTF-8"?>\n` +
      `<svg xmlns="http://www.w3.org/2000/svg" width="${W}" height="${H}" viewBox="0 0 ${W} ${H}" role="img" aria-labelledby="title desc" shape-rendering="geometricPrecision">\n` +
      `<title id="title">${esc(this.title)}</title>\n<desc id="desc">${esc(description)}</desc>\n` +
      this.nodes.join("\n") + `\n</svg>\n`;
    fs.writeFileSync(path.join(outputDir, filename), svg);
  }
}

function channelGeometry() {
  const gap = 12;
  const width = (1244 - gap * 5) / 6;
  return {gap, width};
}

function drawMix() {
  const d = new Diagram("MIX", "Mix page diagram");
  const {gap, width} = channelGeometry();
  const levels = [50, 45, 66, 0, 43, 33];
  const pans = [.22, .62, .88, .70, .78, .84];
  const panLabels = ["L28", "R19", "R49", "R32", "R39", "R45"];
  for (let ch = 0; ch < 6; ch++) {
    const x = 18 + ch * (width + gap);
    d.panel(x, 94, width, 650, `CH ${ch + 1}  /  PAIR ${Math.floor(ch / 2) + 1}`);
    d.text(x + 12, 146, "LEVEL  MANUAL", 10);
    d.vSlider(x + 32, 152, width - 64, 303, levels[ch] / 127, String(levels[ch]).padStart(3, "0"));
    const bw = (width - 28) / 3;
    d.button(x + 10, 486, bw, 50, "ARM");
    d.button(x + 14 + bw, 486, bw, 50, "PLAY");
    d.button(x + 18 + bw * 2, 486, width - 28 - bw * 2, 50, "CLR");
    d.text(x + 10, 560, "PAN", 10);
    d.hSlider(x + 10, 566, width - 20, 48, pans[ch], panLabels[ch]);
    d.button(x + 10, 627, width / 2 - 14, 48, "MUTE");
    d.button(x + width / 2 + 4, 627, width / 2 - 14, 48, "SOLO");
    if (ch < 2) d.text(x + width / 2, 716, "STEREO PAIR 1", 9, "middle", MID);
    else d.button(x + 10, 687, width - 20, 48, ch < 4 ? "MONO ×2" : "USB IN");
  }
  d.save("mix-drawing.svg", "Clean vector diagram of six Mix channel strips with varied fader and pan positions.");
}

const eqRows = ["HI", "MID F", "MID", "LOW"];
const eqValues = [
  [.70, .45, .56, .34], [.48, .62, .32, .53], [.68, .72, .80, .44],
  [.57, .63, .52, .69], [.76, .39, .33, .60], [.66, .48, .74, .82]
];

function drawSendsEq(dualMono) {
  const d = new Diagram("SENDS / EQ", dualMono ? "Dual-mono Sends and EQ page diagram" : "Stereo Sends and EQ page diagram");
  d.button(18, 94, 242, 54, "FX TYPE  ECHO");
  d.button(276, 94, 242, 54, "COMPRESSOR");
  d.button(534, 94, 208, 54, "STEREO AUX", !dualMono);
  d.text(760, 126, dualMono ? "DUAL MONO: AUX 1 + AUX 2 INDEPENDENT" : "PAIRED: ODD → AUX 1  /  EVEN → AUX 2", 10, "start", dualMono ? MID : AMBER);
  const {gap, width} = channelGeometry();
  for (let ch = 0; ch < 6; ch++) {
    const x = 18 + ch * (width + gap);
    d.panel(x, 160, width, 584, dualMono ? `CH ${ch + 1}  /  DUAL MONO` : `CH ${ch + 1}  /  PAIR ${Math.floor(ch / 2) + 1}`);
    eqRows.forEach((label, row) => {
      const y = 202 + row * 50;
      d.text(x + 10, y + 26, label, 9);
      d.hSlider(x + 49, y, width - 59, 42, eqValues[ch][row], row === 1 ? "910 Hz" : `${Math.round((eqValues[ch][row] - .5) * 30)} dB`);
    });
    if (dualMono) {
      d.text(x + 10, 421, "AUX 1", 9); d.hSlider(x + 10, 429, width - 20, 40, [.10,.18,.72,.08,.60,.14][ch], "");
      d.text(x + 10, 493, "AUX 2", 9); d.hSlider(x + 10, 501, width - 20, 40, [.08,.15,.12,.75,.10,.64][ch], "");
      d.text(x + 10, 565, "EFX SEND", 9); d.hSlider(x + 10, 573, width - 20, 40, [.52,.80,.03,.05,.02,.04][ch], "");
      d.text(x + width / 2, 652, "INDEPENDENT AUX 1 + AUX 2", 8, "middle", MID);
    } else {
      const side = ch % 2 === 0 ? "L → AUX 1" : "R → AUX 2";
      d.text(x + 10, 421, `ST ${Math.floor(ch / 2) * 2 + 1}/${Math.floor(ch / 2) * 2 + 2}  ${side}`, 8, "start", AMBER);
      d.hSlider(x + 10, 429, width - 20, 54, [.12,.12,.78,.78,.08,.08][ch], "");
      d.text(x + 10, 513, "EFX SEND", 9); d.hSlider(x + 10, 521, width - 20, 54, [.52,.80,.03,.05,.02,.04][ch], "");
      d.text(x + width / 2, 626, "LINKED SEND CONTROL", 9, "middle", MID);
      d.text(x + width / 2, 652, side, 9, "middle", AMBER);
    }
  }
  d.save(dualMono ? "sends-eq-dual-mono-drawing.svg" : "sends-eq-drawing.svg",
      dualMono ? "Clean vector diagram of separate AUX 1 and AUX 2 sends across six channels." : "Clean vector diagram of linked stereo AUX sends and four-band EQ across six channels.");
}

function drawXfade() {
  const d = new Diagram("XFADE", "Crossfader page diagram");
  d.panel(18, 94, 1244, 650, "CHANNEL CROSSFADER");
  d.button(54, 136, 214, 44, "A  /  CH 3", true);
  d.button(515, 136, 250, 44, "LINEAR");
  d.button(1012, 136, 214, 44, "B  /  CH 4", true);
  d.text(54, 230, "A TRIM", 12); d.hSlider(54, 244, 506, 48, .52, "66");
  d.text(720, 230, "B TRIM", 12); d.hSlider(720, 244, 506, 48, .63, "80");
  d.text(640, 370, "CROSSFADE", 14, "middle"); d.hSlider(86, 400, 1108, 110, .53, "67");
  d.text(86, 544, "A", 16); d.text(1194, 544, "B", 16, "end");
  d.text(86, 600, "CH 3  38", 18, "start", MID); d.text(1194, 600, "CH 4  26", 18, "end", MID);
  d.text(640, 690, "* EQUAL POWER IS AN APPROXIMATION IN THE L6'S 7-BIT LEVEL DOMAIN", 10, "middle", AMBER);
  d.save("xfade-drawing.svg", "Clean vector diagram of channel A and B selection, trims, curve, and crossfader.");
}

function drawMotion() {
  const d = new Diagram("MOTION", "Motion page diagram");
  d.panel(18, 94, 1244, 80, "MOTION TARGET BANK");
  const bankNames = ["LEVEL", "PAN", "EQ HIGH", "EQ MID", "EQ LOW", "MID FREQ", "ST AUX", "EFX"];
  const gap = 8, bankWidth = (1208 - gap * 7) / 8;
  bankNames.forEach((name, i) => d.button(36 + i * (bankWidth + gap), 136, bankWidth, 36, name, name === "PAN"));
  const laneGap = 12, laneWidth = (1244 - laneGap * 5) / 6;
  const values = [.28,.62,.84,.56,.70,.76];
  for (let ch = 0; ch < 6; ch++) {
    const x = 18 + ch * (laneWidth + laneGap);
    d.panel(x, 184, laneWidth, 560, `CH ${ch + 1}  /  MANUAL`);
    d.vSlider(x + 35, 226, laneWidth - 70, 274, values[ch], `R${Math.round(values[ch] * 64)}`);
    d.button(x + 10, 512, laneWidth - 20, 42, "TOUCH", true);
    const bw = (laneWidth - 28) / 3;
    d.button(x + 10, 566, bw, 46, "ARM"); d.button(x + 14 + bw, 566, bw, 46, "PLAY"); d.button(x + 18 + bw * 2, 566, laneWidth - 28 - bw * 2, 46, "CLR");
    d.text(x + laneWidth / 2, 650, "AUTOMATION OFF", 8, "middle", MID);
    d.text(x + laneWidth / 2, 688, "ARM, THEN MOVE", 8, "middle", MID);
  }
  d.save("motion-drawing.svg", "Clean vector diagram of the Motion Pan bank with six independent faders and automation controls.");
}

function drawLfo() {
  const d = new Diagram("LFO SETUP", "LFO setup page diagram");
  d.panel(18, 94, 1244, 650, "LFO SETUP");
  const gap = 10, slotWidth = (1184 - gap * 7) / 8;
  for (let i = 0; i < 8; i++) d.button(48 + i * (slotWidth + gap), 136, slotWidth, 48, String(i + 1), i === 0);
  d.text(48, 225, "SLOT 1  /  TARGET  CH1 PAN", 14, "start", INK, 500);
  d.text(48, 254, "MOTION SELECTION  CH2 PAN", 10, "start", MID);
  d.button(866, 202, 366, 48, "ASSIGN MOTION SELECTION");
  d.button(48, 284, 264, 54, "LFO ON"); d.button(326, 284, 264, 54, "SINE");
  d.button(604, 284, 264, 54, "BIPOLAR"); d.button(882, 284, 350, 54, "OFFSET");
  d.text(48, 385, "RATE  0.25 Hz", 11); d.hSlider(48, 400, 1184, 78, .32, "");
  d.text(48, 535, "DEPTH  19%", 11); d.hSlider(48, 550, 1184, 78, .19, "24");
  d.text(48, 682, "OFFSET APPLIES DEPTH AROUND / ABOVE / BELOW THE CURRENT VALUE.", 10, "start", MID);
  d.text(1232, 682, "EFFECTIVE VALUE  L28", 10, "end", MID);
  d.save("lfo-setup-drawing.svg", "Clean vector diagram of eight LFO slots, target assignment, shape, direction, rate, depth, and range.");
}

function drawScenes() {
  const d = new Diagram("SCENES", "Scenes page diagram");
  d.panel(18, 94, 1244, 650, "TABLET SCENES AND INTERPOLATION");
  d.button(48, 136, 176, 44, "STORE MODE"); d.text(246, 164, "SELECT A SLOT TO RECALL", 11, "start", MID);
  for (let i = 0; i < 8; i++) {
    const x = 48 + (i % 4) * 294, y = 202 + Math.floor(i / 4) * 104;
    d.button(x, y, 264, 72, i < 2 ? `SCENE ${i + 1}` : `EMPTY ${i + 1}`, i < 2);
  }
  d.text(48, 460, "MORPH TIME  10.00 s", 11); d.hSlider(48, 478, 1184, 52, .98, "");
  d.text(48, 606, "L6 HARDWARE SCENES", 11);
  ["SCENE A", "SCENE B", "SCENE C"].forEach((label, i) => d.button(276 + i * 200, 574, 178, 48, label));
  d.text(48, 686, "TABLET SCENES SEND THE KNOWN CC STATE. HARDWARE SCENES SEND PROGRAM CHANGE 0–2.", 10, "start", MID);
  d.save("scenes-drawing.svg", "Clean vector diagram of eight tablet scene slots, morph time, and three L6 hardware scenes.");
}

function drawSetup() {
  const d = new Diagram("SETUP", "Connected Setup page diagram", "L6  /  PORT 2");
  d.panel(18, 94, 608, 650, "MIDI CONNECTION"); d.panel(642, 94, 620, 650, "STATE SAFETY");
  d.text(48, 150, "L6  /  PORT 2", 14, "start", GREEN, 600);
  d.text(48, 188, "USB PORT 2  /  BLE MIDI IN + OUT", 10, "start", MID);
  d.button(48, 224, 252, 44, "RESCAN USB / BLE");
  d.text(48, 304, "BLE REQUIRES ANDROID NEARBY-DEVICES ACCESS.", 9, "start", MID);
  d.text(48, 342, "MIDI CHANNEL", 11); d.button(48, 366, 62, 44, "−");
  d.text(174, 401, "1", 25, "middle"); d.button(238, 366, 62, 44, "+");
  d.text(48, 452, "MATCH THIS TO THE L6 EDITOR MIDI CHANNEL.", 9, "start", MID);
  d.text(48, 532, "FACTORY CC MAP", 11);
  d.text(48, 568, "EQ 1–38  /  AUX 43–58  /  EFX 63–68", 9, "start", MID);
  d.text(48, 596, "PAN 73–78  /  LEVEL 83–88  /  MUTE 93–104", 9, "start", MID);
  d.text(48, 624, "MONO 109–110  /  USB 113–114  /  GLOBAL 117 + 119", 9, "start", MID);
  d.text(48, 666, "DISPLAY SKIN", 11);
  d.button(48, 680, 162, 48, "BLUE"); d.button(224, 680, 198, 48, "LIGHT GRAY", true); d.button(436, 680, 164, 48, "HIGH CONTRAST");

  d.text(672, 150, "CONNECTING NEVER PUSHES STORED VALUES.", 12, "start", GREEN, 600);
  d.text(672, 196, "USE THIS ONLY WHEN THE TABLET SHOULD BECOME", 10, "start", MID);
  d.text(672, 224, "THE AUTHORITATIVE MIX STATE.", 10, "start", MID);
  d.button(672, 274, 364, 54, "PUSH TABLET STATE");
  d.text(672, 470, "LIMITS", 11);
  d.text(672, 506, "• CONTROL RESOLUTION IS 0–127.", 10, "start", MID);
  d.text(672, 536, "• AUX LINK DOES NOT CHANGE L6 AUDIO TOPOLOGY.", 10, "start", MID);
  d.text(672, 566, "• CUSTOM L6 CC MAPS ARE NOT READ IN THIS BUILD.", 10, "start", MID);
  d.text(672, 596, "• MASTER, MONITOR AND EFX RETURN ARE NOT MIDI PARAMETERS.", 10, "start", MID);
  d.save("setup-connected-drawing.svg", "Clean vector diagram of Setup connected to L6 Port 2 with MIDI channel, three display skins, and guarded state push.");
}

drawMix();
drawSendsEq(false);
drawSendsEq(true);
drawXfade();
drawMotion();
drawLfo();
drawScenes();
drawSetup();
console.log(`Generated 8 clean SVG diagrams in ${outputDir}`);
