'use strict';

const fs = require('fs');
const analyzer = (() => { const module = {};
'use strict';

// Firmware Node 6. The native add-on delivers the original signed 16-bit
// little-endian stereo entertainment samples. Both verified routes use 48 kHz.
const SIZE = 2048;
const RATE = 48000;
const CENTERS = [60, 100, 160, 250, 400, 630, 1000, 1600, 2500, 4000, 8000, 16000];
const EDGES = CENTERS.slice(1).map((center, i) => Math.sqrt(center * CENTERS[i]));

function db(power) {
    return Math.max(-100, 10 * Math.log10(Math.max(1e-10, power)));
}

function channelPower(samples) {
    const real = new Float64Array(SIZE);
    const imaginary = new Float64Array(SIZE);
    let squares = 0;
    let reverse = 0;
    for (let i = 0; i < SIZE; i++) {
        const value = samples[i];
        squares += value * value;
        real[reverse] = value * (0.5 - 0.5 * Math.cos(2 * Math.PI * i / SIZE));
        let bit = SIZE >> 1;
        while (reverse & bit) { reverse ^= bit; bit >>= 1; }
        reverse ^= bit;
    }
    for (let width = 2; width <= SIZE; width *= 2) {
        for (let offset = 0; offset < width / 2; offset++) {
            const phase = -2 * Math.PI * offset / width;
            const cosine = Math.cos(phase), sine = Math.sin(phase);
            for (let left = offset; left < SIZE; left += width) {
                const right = left + width / 2;
                const r = real[right] * cosine - imaginary[right] * sine;
                const q = real[right] * sine + imaginary[right] * cosine;
                real[right] = real[left] - r; imaginary[right] = imaginary[left] - q;
                real[left] += r; imaginary[left] += q;
            }
        }
    }
    const bands = new Array(CENTERS.length).fill(0);
    let band = 0;
    for (let bin = 1; bin < SIZE / 2; bin++) {
        while (bin * RATE / SIZE >= EDGES[band]) band++;
        bands[band] += (real[bin] * real[bin] + imaginary[bin] * imaginary[bin]) / (SIZE * SIZE * 0.1875);
    }
    return { level: db(squares / SIZE), bands: bands };
}

function analyze(left, right) {
    const l = channelPower(left), r = channelPower(right);
    return [l.level, r.level].concat(l.bands.map((power, i) => db((power + r.bands[i]) / 2)));
}

module.exports = { analyze: analyze, size: SIZE };

return module.exports; })();
const ring = '/dev/shm/shm_key_ring_buff';
const header = Buffer.alloc(16);
const fd = fs.openSync(ring, 'r');
try { fs.readSync(fd, header, 0, 16, 0); } finally { fs.closeSync(fd); }
if (header[8] !== 0) throw new Error('Entertainment capture is already in use');

const native = require('/usr/lib/node_modules/mib_audio_input/mib-audio-input.node');
const left = new Float64Array(analyzer.size), right = new Float64Array(analyzer.size);
let offset = 0, format = false, lastOutput = 0, stopped = false, lastPcm = 0;
function refreshFormat() {
    try {
        const status = fs.readFileSync('/proc/asound/card0/pcm0p/sub0/hw_params', 'utf8');
        format = /format: S16_LE\b/.test(status) && /channels: 2\b/.test(status) && /rate: 48000\b/.test(status);
    } catch (error) { format = false; }
    if (!format) offset = 0;
    if (!format) lastPcm = 0;
    else if (!lastPcm) lastPcm = Date.now();
    else if (Date.now() - lastPcm > 5000) {
        console.error('[AUDIO] Playback PCM stalled; reopening capture');
        stop();
    }
}
function receive(data) {
    if (stopped || !format || !Buffer.isBuffer(data) || !data.length || data.length % 4) return;
    lastPcm = Date.now();
    for (let i = 0; i < data.length; i += 4) {
        left[offset] = data.readInt16LE(i) / 32768;
        right[offset] = data.readInt16LE(i + 2) / 32768;
        if (++offset !== analyzer.size) continue;
        offset = 0;
        const now = Date.now();
        if (now - lastOutput < 70) continue;
        lastOutput = now;
        console.log(analyzer.analyze(left, right).map(value => value.toFixed(2)).join(' '));
    }
}
const engine = native.channel({
    channel: 'SYS_AMP_ONLINE_APP_ENTERTAINMENT_INPUT', channelcount: 2,
    bitdepth: 16, samplerate: 44, audioformat: 'LPCM', byteorder: 'LE',
    buffered: false, debug: false
}, () => {}, receive, error => { console.error(String(error)); stop(); });
const watch = setInterval(refreshFormat, 250);
function stop() {
    if (stopped) return;
    stopped = true;
    clearInterval(watch);
    process.stdin.pause();
    engine.stop();
}
process.stdin.on('end', stop);
process.stdout.on('error', stop);
process.on('SIGINT', stop);
process.on('SIGTERM', stop);
process.stdin.resume();
refreshFormat();
engine.start();
