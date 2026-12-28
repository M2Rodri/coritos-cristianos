// Uso: node scripts/probar_pagina.cjs
const assert = require('node:assert');
const reconocer = require('../pagina/celular.js');

const ANDROID = 'Mozilla/5.0 (Linux; Android 12; SM-A325M) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36';
const IPHONE = 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_6 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Mobile/15E148 Safari/604.1';
const MAC = 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15';

for (const [userAgent, maxTouchPoints, clase, equipo] of [
  [ANDROID, 5, 'es-android'],
  [ANDROID.replace('SM-A325M', 'SM-A325M; wv'), 5, 'es-integrado'],
  [`${ANDROID} Instagram 390.0.0.0 Android`, 5, 'es-integrado'],
  [IPHONE, 5, 'es-iphone', 'iPhone'],
  [IPHONE.replace('Version/26.0', 'CriOS/140.0.0.0'), 5, 'es-iphone', 'iPhone'],
  [MAC, 5, 'es-iphone', 'iPad'],
  [MAC, 0, 'es-otro'],
  ['Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/140.0.0.0 Safari/537.36', 10, 'es-otro'],
]) {
  const hallado = reconocer({ userAgent, maxTouchPoints });
  assert.strictEqual(hallado.clase, clase, userAgent);
  assert.strictEqual(hallado.equipo, equipo, userAgent);
}
console.log('La página reconoce bien cada equipo.');
