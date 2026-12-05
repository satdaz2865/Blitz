#!/usr/bin/env node
// Regenerates the Android assets from the HTML edition sources:
//   HTML/font-data.js  -> rom.bin (256 glyphs x 8 bytes) + sprites.bin (32 glyphs x 8 bytes)
//   HTML/audio-data.js -> engine.wav, hit.wav, crash.wav (base64-embedded PCM recordings)
const fs = require("fs");
const path = require("path");

const root = path.resolve(__dirname, "..", "..");
const src = path.join(root, "HTML");
const out = path.resolve(__dirname, "..", "app", "src", "main", "assets");

function numbers(block) {
  return block
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean)
    .map((s) => Number(s));
}

const fontSrc = fs.readFileSync(path.join(src, "font-data.js"), "utf8");
const rom = numbers(fontSrc.match(/const romBytes = Object\.freeze\(\[([\s\S]*?)\]\)/)[1]);
const sprites = numbers(fontSrc.match(/const customSprites = Object\.freeze\(\[([\s\S]*?)\]\)/)[1]);
if (rom.length !== 2048) throw new Error("unexpected rom glyph data: " + rom.length);
if (sprites.length !== 256) throw new Error("unexpected sprite glyph data: " + sprites.length);

fs.mkdirSync(out, { recursive: true });
fs.writeFileSync(path.join(out, "rom.bin"), Buffer.from(rom));
fs.writeFileSync(path.join(out, "sprites.bin"), Buffer.from(sprites));

const audioSrc = fs.readFileSync(path.join(src, "audio-data.js"), "utf8");
for (const match of audioSrc.matchAll(/(\w+): "([A-Za-z0-9+/=]+)"/g)) {
  const name = match[1];
  const bytes = Buffer.from(match[2], "base64");
  if (bytes.slice(0, 4).toString("latin1") !== "RIFF") throw new Error(name + " is not a WAV");
  fs.writeFileSync(path.join(out, name + ".wav"), bytes);
  console.log("wrote", path.join(out, name + ".wav"), bytes.length + " bytes");
}
console.log("wrote rom.bin + sprites.bin into", out);
