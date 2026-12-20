import { FilesetResolver, HandLandmarker } from "./vendor/vision_bundle.mjs";

const STORAGE_KEY = "lisan_custom_signs_v2";
const PREFS_KEY = "lisan_prefs_v2";
const SINGLE_LEN = 73;
const TWO_LEN = 150;
const HOLD_MS = 600;
const GRACE_MS = 200;
const COOLDOWN_MS = 1600;
const TARGET_FRAMES = 30;
const FRAME_INTERVAL_MS = 55;

const CONNECTIONS = [
  [0, 1], [1, 2], [2, 3], [3, 4],
  [0, 5], [5, 6], [6, 7], [7, 8],
  [5, 9], [9, 10], [10, 11], [11, 12],
  [9, 13], [13, 14], [14, 15], [15, 16],
  [13, 17], [17, 18], [18, 19], [19, 20],
  [0, 17]
];

const STARTER_SIGNS = [
  { id: "builtin_hello", english: "Hello", amharic: "ሰላም", cue: "Open palm upright, 5 fingers spread" },
  { id: "builtin_yes", english: "Yes", amharic: "አዎ", cue: "Thumb up, 4 fingers curled" },
  { id: "builtin_no", english: "No", amharic: "አይ", cue: "Thumb down, 4 fingers curled" },
  { id: "builtin_help", english: "Help", amharic: "እርዳታ", cue: "Closed fist upright, thumb tucked" },
  { id: "builtin_water", english: "Water", amharic: "ውሃ", cue: "Index, middle, ring up (W shape)" },
  { id: "builtin_food", english: "Food", amharic: "ምግብ", cue: "Thumb, index, middle tips pinched" },
  { id: "builtin_pain", english: "Pain", amharic: "ህመም", cue: "Index finger pointing up" },
  { id: "builtin_thank_you", english: "Thank You", amharic: "አመሰግናለሁ", cue: "Flat hand held sideways" },
  { id: "builtin_stop", english: "Stop", amharic: "ቁም", cue: "Open palm upright, 4 fingers together" },
  { id: "builtin_please", english: "Please", amharic: "እባክህ", cue: "Index and middle up (V shape)" }
];

const STARTER_BY_ID = Object.fromEntries(STARTER_SIGNS.map((s) => [s.id, s]));

const ui = {
  statusText: document.getElementById("cameraStatusText"),
  video: document.getElementById("cameraVideo"),
  canvas: document.getElementById("overlayCanvas"),
  cover: document.getElementById("videoCover"),
  cameraMessage: document.getElementById("cameraMessage"),
  holdBarFill: document.getElementById("holdBarFill"),
  toggleCameraBtn: document.getElementById("toggleCameraBtn"),
  switchCameraBtn: document.getElementById("switchCameraBtn"),
  cameraSelect: document.getElementById("cameraSelect"),
  mirrorBtn: document.getElementById("mirrorBtn"),
  autoSpeakBtn: document.getElementById("autoSpeakBtn"),
  speakWordBtn: document.getElementById("speakWordBtn"),
  detectedEnglish: document.getElementById("detectedEnglish"),
  detectedAmharic: document.getElementById("detectedAmharic"),
  autoAddCheckbox: document.getElementById("autoAddCheckbox"),
  sentenceWell: document.getElementById("sentenceWell"),
  speakSentenceBtn: document.getElementById("speakSentenceBtn"),
  undoBtn: document.getElementById("undoBtn"),
  clearSentenceBtn: document.getElementById("clearSentenceBtn"),
  recordStatus: document.getElementById("recordStatus"),
  englishInput: document.getElementById("englishInput"),
  amharicInput: document.getElementById("amharicInput"),
  recordBtn: document.getElementById("recordBtn"),
  saveSignBtn: document.getElementById("saveSignBtn"),
  exportBtn: document.getElementById("exportBtn"),
  importBtn: document.getElementById("importBtn"),
  importInput: document.getElementById("importInput"),
  customSignsList: document.getElementById("customSignsList"),
  starterTableBody: document.getElementById("starterTableBody"),
  noticeBar: document.getElementById("noticeBar")
};

const ctx = ui.canvas.getContext("2d");

const app = {
  landmarker: null,
  stream: null,
  running: false,
  rafId: null,
  lastVideoTime: -1,
  facingMode: "user",
  deviceId: "",
  devices: [],
  mirrored: true,
  autoSpeak: true,
  autoAdd: true,
  confirmedSign: null,
  highlightedRowId: null,
  sentence: [],
  customSigns: [],
  samples: [],
  recordedHands: null,
  countdownValue: 0,
  countdownTimer: null,
  capturing: false,
  lastCaptureMs: 0,
  noticeTimer: null
};

const hold = {
  signId: null,
  candidate: null,
  startMs: 0,
  lastSeenMs: 0,
  lockedId: null,
  lockedAtMs: 0,
  absentAtMs: 0,

  reset() {
    this.signId = null;
    this.candidate = null;
    this.startMs = 0;
    this.lastSeenMs = 0;
    this.lockedId = null;
    this.lockedAtMs = 0;
    this.absentAtMs = 0;
  },

  step(candidate, now) {
    if (!candidate) {
      if (this.absentAtMs === 0) this.absentAtMs = now;
      if (this.lockedId && now - this.absentAtMs >= 380) this.lockedId = null;
      if (this.signId && now - this.lastSeenMs <= GRACE_MS) {
        return {
          candidate: this.candidate,
          progress: Math.min(1, (now - this.startMs) / HOLD_MS),
          confirmed: null
        };
      }
      this.signId = null;
      this.candidate = null;
      return { candidate: null, progress: 0, confirmed: null };
    }

    this.absentAtMs = 0;
    const id = candidate.sign.id;

    if (this.lockedId === id) {
      if (now - this.lockedAtMs < COOLDOWN_MS) {
        return { candidate, progress: 1, confirmed: null };
      }
      this.lockedId = null;
    } else if (this.lockedId) {
      this.lockedId = null;
    }

    if (this.signId !== id) {
      this.signId = id;
      this.candidate = candidate;
      this.startMs = now;
      this.lastSeenMs = now;
      return { candidate, progress: 0, confirmed: null };
    }

    this.candidate = candidate;
    this.lastSeenMs = now;
    const elapsed = now - this.startMs;
    const progress = Math.min(1, elapsed / HOLD_MS);

    if (elapsed >= HOLD_MS) {
      this.lockedId = id;
      this.lockedAtMs = now;
      this.signId = null;
      return { candidate, progress: 1, confirmed: candidate.sign };
    }

    return { candidate, progress, confirmed: null };
  }
};

function dist2(a, b) {
  return Math.hypot(a.x - b.x, a.y - b.y);
}

function dist3(a, b) {
  const dx = a.x - b.x;
  const dy = a.y - b.y;
  const dz = a.z - b.z;
  return Math.sqrt(dx * dx + dy * dy + dz * dz);
}

function extractOneHand(lm, mirrorX = false) {
  if (!lm || lm.length < 21) return null;
  const wrist = lm[0];
  const scale = Math.max(0.05, dist3(wrist, lm[9]));
  const xSign = mirrorX ? -1 : 1;
  const vec = new Array(SINGLE_LEN);
  let k = 0;

  for (let i = 0; i < 21; i++) {
    vec[k++] = ((lm[i].x - wrist.x) * xSign) / scale;
    vec[k++] = (lm[i].y - wrist.y) / scale;
    vec[k++] = (lm[i].z - wrist.z) / scale;
  }
  for (const tip of [4, 8, 12, 16, 20]) {
    vec[k++] = dist3(lm[tip], wrist) / scale;
  }
  for (const tip of [8, 12, 16, 20]) {
    vec[k++] = dist3(lm[4], lm[tip]) / scale;
  }
  vec[k] = dist3(lm[8], lm[12]) / scale;
  return vec;
}

function extractTwoHands(hands, mirrorX = false) {
  if (!hands || hands.length < 2) return null;
  const sorted = hands.slice(0, 2).sort((a, b) => a[0].x - b[0].x);
  const first = mirrorX ? sorted[1] : sorted[0];
  const second = mirrorX ? sorted[0] : sorted[1];

  const vA = extractOneHand(first, mirrorX);
  const vB = extractOneHand(second, mirrorX);
  if (!vA || !vB) return null;

  const avgScale = Math.max(0.05, (dist3(first[0], first[9]) + dist3(second[0], second[9])) * 0.5);
  const xSign = mirrorX ? -1 : 1;

  return [
    ...vA,
    ...vB,
    ((second[0].x - first[0].x) * xSign) / avgScale,
    (second[0].y - first[0].y) / avgScale,
    (second[0].z - first[0].z) / avgScale,
    dist3(first[8], second[8]) / avgScale
  ];
}

function vectorDistance(a, b) {
  if (a.length !== b.length || a.length === 0) return Infinity;
  let sum = 0;
  for (let i = 0; i < a.length; i++) {
    let w = 1;
    if (a.length === TWO_LEN && i >= SINGLE_LEN * 2) w = 1.8;
    else if (a.length === TWO_LEN && ((i >= 63 && i < 73) || (i >= 136 && i < 146))) w = 1.5;
    else if (a.length === SINGLE_LEN && i >= 63) w = 1.6;
    const d = a[i] - b[i];
    sum += d * d * w;
  }
  return Math.sqrt(sum / a.length);
}

function matchCustom(normalVec, mirroredVec, pool, threshold) {
  let best = null;
  let bestDist = Infinity;

  for (const sign of pool) {
    const dists = [];
    for (const sample of sign.samples) {
      if (sample.length !== normalVec.length) continue;
      dists.push(Math.min(vectorDistance(normalVec, sample), vectorDistance(mirroredVec, sample)));
    }
    if (dists.length === 0) continue;
    dists.sort((a, b) => a - b);
    const k = Math.min(5, dists.length);
    const avg = dists.slice(0, k).reduce((acc, v) => acc + v, 0) / k;
    if (avg < bestDist) {
      bestDist = avg;
      best = sign;
    }
  }

  if (best && bestDist <= threshold) {
    const confidence = Math.max(0.6, Math.min(0.99, 1 - (bestDist / threshold) * 0.4));
    return {
      sign: { id: best.id, english: best.english, amharic: best.amharic || "" },
      confidence
    };
  }
  return null;
}

function isExtended(w, mcp, pip, tip) {
  const tipD = dist2(w, tip);
  return tipD > dist2(w, pip) * 1.12 && tipD > dist2(w, mcp) * 1.35;
}

function isCurled(w, pip, tip) {
  return dist2(w, tip) < dist2(w, pip) * 1.06;
}

function classifyStarter(lm) {
  const w = lm[0];
  const palm = Math.max(0.05, dist2(w, lm[9]));

  const idxExt = isExtended(w, lm[5], lm[6], lm[8]);
  const midExt = isExtended(w, lm[9], lm[10], lm[12]);
  const ringExt = isExtended(w, lm[13], lm[14], lm[16]);
  const pnkExt = isExtended(w, lm[17], lm[18], lm[20]);

  const idxCurl = isCurled(w, lm[6], lm[8]);
  const midCurl = isCurled(w, lm[10], lm[12]);
  const ringCurl = isCurled(w, lm[14], lm[16]);
  const pnkCurl = isCurled(w, lm[18], lm[20]);

  const thumbOut =
    dist2(lm[4], lm[5]) > palm * 0.58 && dist2(lm[4], lm[17]) > dist2(lm[3], lm[17]) * 0.95;

  const dx = lm[9].x - w.x;
  const dy = lm[9].y - w.y;
  const sideways = Math.abs(dx) > Math.abs(dy) * 1.15;
  const upright = dy < -palm * 0.45;

  if (
    dist2(lm[4], lm[8]) / palm < 0.36 &&
    dist2(lm[4], lm[12]) / palm < 0.48 &&
    dist2(lm[8], w) > palm * 1.05 &&
    !ringExt &&
    !pnkExt
  ) {
    return { sign: STARTER_BY_ID.builtin_food, confidence: 0.9 };
  }

  if (idxExt && midExt && ringExt && pnkExt) {
    if (sideways) return { sign: STARTER_BY_ID.builtin_thank_you, confidence: 0.91 };
    if (upright) {
      const spread = (dist2(lm[8], lm[12]) + dist2(lm[12], lm[16]) + dist2(lm[16], lm[20])) / (3 * palm);
      const thumbTucked = dist2(lm[4], lm[5]) < palm * 0.62 || dist2(lm[4], lm[13]) < palm * 0.95;
      if (spread < 0.34 && thumbTucked) return { sign: STARTER_BY_ID.builtin_stop, confidence: 0.9 };
      if (spread >= 0.3 && thumbOut) return { sign: STARTER_BY_ID.builtin_hello, confidence: 0.93 };
      return spread < 0.3
        ? { sign: STARTER_BY_ID.builtin_stop, confidence: 0.86 }
        : { sign: STARTER_BY_ID.builtin_hello, confidence: 0.85 };
    }
  }

  if (idxExt && midExt && ringExt && !pnkExt) return { sign: STARTER_BY_ID.builtin_water, confidence: 0.92 };
  if (idxExt && midExt && !ringExt && !pnkExt) return { sign: STARTER_BY_ID.builtin_please, confidence: 0.92 };
  if (idxExt && !midExt && !ringExt && !pnkExt) return { sign: STARTER_BY_ID.builtin_pain, confidence: 0.92 };

  if (idxCurl && midCurl && ringCurl && pnkCurl) {
    const thumbDy = lm[4].y - lm[2].y;
    const thumbExt = dist2(lm[4], lm[1]) > palm * 0.65 && dist2(lm[4], lm[6]) > palm * 0.45;
    if (thumbExt && thumbDy < -palm * 0.35 && lm[4].y < lm[5].y) {
      return { sign: STARTER_BY_ID.builtin_yes, confidence: 0.94 };
    }
    if (thumbExt && thumbDy > palm * 0.35 && lm[4].y > lm[17].y) {
      return { sign: STARTER_BY_ID.builtin_no, confidence: 0.94 };
    }
    if (!thumbExt || Math.abs(thumbDy) < palm * 0.32) {
      return { sign: STARTER_BY_ID.builtin_help, confidence: 0.89 };
    }
  }

  return null;
}

function classifyHands(hands) {
  if (!hands || hands.length === 0) return null;

  if (hands.length >= 2) {
    const twoCustom = app.customSigns.filter((s) => s.handCount === 2);
    if (twoCustom.length > 0) {
      const nVec = extractTwoHands(hands, false);
      const mVec = extractTwoHands(hands, true);
      if (nVec && mVec) {
        const hit = matchCustom(nVec, mVec, twoCustom, 0.48);
        if (hit) return hit;
      }
    }
  }

  const oneCustom = app.customSigns.filter((s) => s.handCount === 1);
  if (oneCustom.length > 0) {
    let bestCustom = null;
    for (const lm of hands) {
      const nVec = extractOneHand(lm, false);
      const mVec = extractOneHand(lm, true);
      if (!nVec || !mVec) continue;
      const hit = matchCustom(nVec, mVec, oneCustom, 0.42);
      if (hit && (!bestCustom || hit.confidence > bestCustom.confidence)) bestCustom = hit;
    }
    if (bestCustom) return bestCustom;
  }

  let bestStarter = null;
  for (const lm of hands) {
    const hit = classifyStarter(lm);
    if (hit && (!bestStarter || hit.confidence > bestStarter.confidence)) bestStarter = hit;
  }
  return bestStarter;
}

function findAmharicVoice() {
  if (!("speechSynthesis" in window)) return null;
  return window.speechSynthesis.getVoices().find((v) => v.lang && v.lang.toLowerCase().startsWith("am")) || null;
}

function speakBilingual(english, amharic) {
  if (!("speechSynthesis" in window)) return;
  window.speechSynthesis.cancel();

  if (english) {
    const en = new SpeechSynthesisUtterance(english);
    en.lang = "en-US";
    en.rate = 0.95;
    window.speechSynthesis.speak(en);
  }
  const amVoice = findAmharicVoice();
  if (amharic && amVoice) {
    const am = new SpeechSynthesisUtterance(amharic);
    am.lang = amVoice.lang;
    am.voice = amVoice;
    am.rate = 0.95;
    window.speechSynthesis.speak(am);
  }
}

function setStatus(text, tone = "") {
  ui.statusText.textContent = text;
  ui.statusText.className = tone ? `camera-status ${tone}` : "camera-status";
}

function showNotice(message) {
  ui.noticeBar.textContent = message;
  ui.noticeBar.hidden = false;
  clearTimeout(app.noticeTimer);
  app.noticeTimer = setTimeout(() => {
    ui.noticeBar.hidden = true;
  }, 2400);
}

async function loadLandmarker() {
  if (app.landmarker) return true;
  setStatus("Loading model");
  ui.cameraMessage.textContent = "Loading local model";
  ui.cover.hidden = false;

  try {
    const vision = await FilesetResolver.forVisionTasks("./vendor/wasm");
    app.landmarker = await HandLandmarker.createFromOptions(vision, {
      baseOptions: { modelAssetPath: "./vendor/hand_landmarker.task" },
      runningMode: "VIDEO",
      numHands: 2,
      minHandDetectionConfidence: 0.55,
      minHandPresenceConfidence: 0.55,
      minTrackingConfidence: 0.55
    });
    return true;
  } catch (err) {
    setStatus("Model missing", "error");
    ui.cameraMessage.textContent = "Missing offline files in ./vendor/. Download MediaPipe WASM and hand_landmarker.task.";
    ui.cover.hidden = false;
    console.error(err);
    return false;
  }
}

function isMobile() {
  return /Android|iPhone|iPad|iPod/i.test(navigator.userAgent);
}

async function refreshCameras() {
  if (!navigator.mediaDevices || !navigator.mediaDevices.enumerateDevices) return;
  try {
    const all = await navigator.mediaDevices.enumerateDevices();
    app.devices = all.filter((d) => d.kind === "videoinput");
    if (isMobile()) {
      ui.switchCameraBtn.hidden = app.devices.length < 2;
      ui.cameraSelect.hidden = true;
    } else if (app.devices.length > 1) {
      ui.switchCameraBtn.hidden = true;
      ui.cameraSelect.hidden = false;
      ui.cameraSelect.innerHTML = "";
      app.devices.forEach((dev, i) => {
        const opt = document.createElement("option");
        opt.value = dev.deviceId;
        opt.textContent = dev.label || `Camera ${i + 1}`;
        if (dev.deviceId === app.deviceId) opt.selected = true;
        ui.cameraSelect.appendChild(opt);
      });
    } else {
      ui.switchCameraBtn.hidden = true;
      ui.cameraSelect.hidden = true;
    }
  } catch {
    app.devices = [];
  }
}

async function startCamera() {
  if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
    setStatus("Camera unavailable", "error");
    ui.cameraMessage.textContent = "Camera access requires localhost or HTTPS.";
    ui.cover.hidden = false;
    return;
  }

  const ready = await loadLandmarker();
  if (!ready) return;

  stopStreamOnly();

  const constraints = {
    video: app.deviceId
      ? { deviceId: { exact: app.deviceId }, width: { ideal: 960 }, height: { ideal: 720 } }
      : { facingMode: { ideal: app.facingMode }, width: { ideal: 960 }, height: { ideal: 720 } },
    audio: false
  };

  try {
    app.stream = await navigator.mediaDevices.getUserMedia(constraints);
    ui.video.srcObject = app.stream;
    await ui.video.play();

    const track = app.stream.getVideoTracks()[0];
    const settings = track ? track.getSettings() : {};
    if (settings.deviceId) app.deviceId = settings.deviceId;
    if (settings.facingMode) {
      app.facingMode = settings.facingMode;
      app.mirrored = settings.facingMode !== "environment";
      syncMirror();
    }

    await refreshCameras();

    app.running = true;
    app.lastVideoTime = -1;
    hold.reset();
    ui.cover.hidden = true;
    ui.toggleCameraBtn.textContent = "Stop Camera";
    ui.toggleCameraBtn.className = "btn btn-danger";
    setStatus("Camera active · 0 hands", "active");
    tick();
  } catch (err) {
    let msg = "Could not start camera.";
    if (err.name === "NotAllowedError" || err.name === "PermissionDeniedError") {
      msg = "Camera permission blocked. Allow camera access and retry.";
    } else if (err.name === "NotFoundError" || err.name === "DevicesNotFoundError") {
      msg = "No camera found on this device.";
    } else if (err.name === "NotReadableError") {
      msg = "Camera is in use by another app.";
    }
    setStatus("Camera error", "error");
    ui.cameraMessage.textContent = msg;
    ui.cover.hidden = false;
  }
}

function stopStreamOnly() {
  if (app.rafId) {
    cancelAnimationFrame(app.rafId);
    app.rafId = null;
  }
  if (app.stream) {
    app.stream.getTracks().forEach((t) => t.stop());
    app.stream = null;
  }
  ui.video.srcObject = null;
  ctx.clearRect(0, 0, ui.canvas.width, ui.canvas.height);
}

function stopCamera() {
  stopStreamOnly();
  cancelRecording();
  app.running = false;
  hold.reset();
  ui.toggleCameraBtn.textContent = "Start Camera";
  ui.toggleCameraBtn.className = "btn btn-teal";
  ui.cameraMessage.textContent = "Camera off";
  ui.cover.hidden = false;
  ui.holdBarFill.style.width = "0%";
  ui.holdBarFill.classList.remove("locked");
  setStatus("Camera off");
  highlightStarterRow(null);
}

function drawSkeleton(hands, amber) {
  const rect = ui.canvas.getBoundingClientRect();
  const dpr = Math.min(window.devicePixelRatio || 1, 2);
  const w = Math.max(1, Math.round(rect.width * dpr));
  const h = Math.max(1, Math.round(rect.height * dpr));
  if (ui.canvas.width !== w || ui.canvas.height !== h) {
    ui.canvas.width = w;
    ui.canvas.height = h;
  }

  ctx.clearRect(0, 0, w, h);
  if (!hands || hands.length === 0) return;

  const vw = ui.video.videoWidth || w;
  const vh = ui.video.videoHeight || h;
  const scale = Math.max(w / vw, h / vh);
  const dw = vw * scale;
  const dh = vh * scale;
  const ox = (w - dw) * 0.5;
  const oy = (h - dh) * 0.5;

  ctx.lineWidth = 2 * dpr;
  ctx.strokeStyle = amber ? "#d99b26" : "#2ea89b";
  ctx.fillStyle = "#e6edf3";

  for (const lm of hands) {
    const pt = (p) => [ox + (app.mirrored ? 1 - p.x : p.x) * dw, oy + p.y * dh];

    ctx.beginPath();
    for (const [a, b] of CONNECTIONS) {
      const [ax, ay] = pt(lm[a]);
      const [bx, by] = pt(lm[b]);
      ctx.moveTo(ax, ay);
      ctx.lineTo(bx, by);
    }
    ctx.stroke();

    for (const p of lm) {
      const [x, y] = pt(p);
      ctx.beginPath();
      ctx.arc(x, y, 2.5 * dpr, 0, Math.PI * 2);
      ctx.fill();
    }
  }
}

function tick() {
  if (!app.running) return;
  const now = performance.now();

  if (ui.video.readyState >= 2 && ui.video.currentTime !== app.lastVideoTime) {
    app.lastVideoTime = ui.video.currentTime;
    const result = app.landmarker.detectForVideo(ui.video, now);
    const hands = result.landmarks || [];
    const countLabel = hands.length === 1 ? "1 hand" : `${hands.length} hands`;
    setStatus(`Camera active · ${countLabel}`, "active");

    if (app.capturing) {
      captureFrame(hands, now);
      drawSkeleton(hands, true);
      ui.holdBarFill.style.width = `${Math.round((app.samples.length / TARGET_FRAMES) * 100)}%`;
      ui.holdBarFill.classList.remove("locked");
    } else if (app.countdownValue > 0) {
      drawSkeleton(hands, true);
      ui.holdBarFill.style.width = "0%";
    } else {
      const candidate = classifyHands(hands);
      const step = hold.step(candidate, now);

      drawSkeleton(hands, step.progress > 0.05 && step.progress < 1);
      ui.holdBarFill.style.width = `${Math.round(step.progress * 100)}%`;
      ui.holdBarFill.classList.toggle("locked", step.progress >= 1);
      highlightStarterRow(step.candidate ? step.candidate.sign.id : null);

      if (step.confirmed) {
        app.confirmedSign = step.confirmed;
        renderReadout(step.confirmed);
        if (app.autoAdd) {
          app.sentence.push(step.confirmed);
          renderSentence();
        }
        if (app.autoSpeak) {
          speakBilingual(step.confirmed.english, step.confirmed.amharic);
        }
      }
    }
  }

  app.rafId = requestAnimationFrame(tick);
}

function captureFrame(hands, now) {
  if (hands.length === 0 || now - app.lastCaptureMs < FRAME_INTERVAL_MS) return;

  let handCount = app.recordedHands;
  let vec = null;
  if (handCount === null) {
    if (hands.length >= 2) {
      handCount = 2;
      vec = extractTwoHands(hands, false);
    } else {
      handCount = 1;
      vec = extractOneHand(hands[0], false);
    }
  } else if (handCount === 2) {
    vec = extractTwoHands(hands, false);
  } else {
    vec = extractOneHand(hands[0], false);
  }

  if (!vec) return;
  app.lastCaptureMs = now;
  app.recordedHands = handCount;
  app.samples.push(vec);
  updateTrainerUI();

  if (app.samples.length >= TARGET_FRAMES) {
    app.capturing = false;
    updateTrainerUI();
    showNotice(`Recorded 30 frames (${handCount} ${handCount === 1 ? "hand" : "hands"})`);
  }
}

function startRecording() {
  if (!app.running) {
    showNotice("Start Camera first");
    return;
  }
  cancelRecording();
  app.samples = [];
  app.recordedHands = null;
  app.countdownValue = 2;
  updateTrainerUI();

  app.countdownTimer = setInterval(() => {
    app.countdownValue--;
    if (app.countdownValue <= 0) {
      clearInterval(app.countdownTimer);
      app.countdownTimer = null;
      app.capturing = true;
      app.lastCaptureMs = 0;
    }
    updateTrainerUI();
  }, 1000);
}

function cancelRecording() {
  if (app.countdownTimer) {
    clearInterval(app.countdownTimer);
    app.countdownTimer = null;
  }
  app.countdownValue = 0;
  app.capturing = false;
  updateTrainerUI();
}

function updateTrainerUI() {
  const count = app.samples.length;
  if (app.countdownValue > 0) {
    ui.recordStatus.textContent = `Starting in ${app.countdownValue}`;
    ui.recordBtn.textContent = `Wait ${app.countdownValue}`;
    ui.recordBtn.disabled = true;
  } else if (app.capturing) {
    ui.recordStatus.textContent = `Recording ${count} / ${TARGET_FRAMES}`;
    ui.recordBtn.textContent = "Recording";
    ui.recordBtn.disabled = true;
  } else {
    const handInfo = app.recordedHands
      ? ` · ${app.recordedHands} ${app.recordedHands === 1 ? "hand" : "hands"}`
      : "";
    ui.recordStatus.textContent = `${count} / ${TARGET_FRAMES}${handInfo}`;
    ui.recordBtn.textContent = "Record";
    ui.recordBtn.disabled = false;
  }

  const hasWord = ui.englishInput.value.trim().length > 0;
  ui.saveSignBtn.disabled = !(hasWord && count >= TARGET_FRAMES && app.recordedHands && !app.capturing);
}

function renderReadout(sign) {
  if (!sign) {
    ui.detectedEnglish.textContent = "No sign";
    ui.detectedEnglish.classList.add("muted");
    ui.detectedAmharic.textContent = "";
    ui.speakWordBtn.disabled = true;
    return;
  }
  ui.detectedEnglish.textContent = sign.english;
  ui.detectedEnglish.classList.remove("muted");
  ui.detectedAmharic.textContent = sign.amharic || "";
  ui.speakWordBtn.disabled = false;
}

function renderSentence() {
  const hasWords = app.sentence.length > 0;
  ui.speakSentenceBtn.disabled = !hasWords;
  ui.undoBtn.disabled = !hasWords;
  ui.clearSentenceBtn.disabled = !hasWords;

  ui.sentenceWell.innerHTML = "";
  if (!hasWords) {
    const empty = document.createElement("span");
    empty.className = "muted-text";
    empty.textContent = "Empty";
    ui.sentenceWell.appendChild(empty);
    return;
  }

  for (const w of app.sentence) {
    const item = document.createElement("span");
    item.className = "word-item";
    item.textContent = w.english;
    if (w.amharic) {
      const am = document.createElement("span");
      am.className = "word-item-am";
      am.lang = "am";
      am.textContent = w.amharic;
      item.appendChild(am);
    }
    ui.sentenceWell.appendChild(item);
  }
  ui.sentenceWell.scrollLeft = ui.sentenceWell.scrollWidth;
}

function renderStarterTable() {
  ui.starterTableBody.innerHTML = "";
  for (const sign of STARTER_SIGNS) {
    const tr = document.createElement("tr");
    tr.dataset.id = sign.id;

    const tdSign = document.createElement("td");
    tdSign.className = "col-sign";
    tdSign.textContent = sign.english;

    const tdAm = document.createElement("td");
    tdAm.className = "col-am";
    tdAm.lang = "am";
    tdAm.textContent = sign.amharic;

    const tdCue = document.createElement("td");
    tdCue.className = "col-cue";
    tdCue.textContent = sign.cue;

    const tdAct = document.createElement("td");
    tdAct.className = "col-act";
    const btn = document.createElement("button");
    btn.type = "button";
    btn.className = "btn btn-sm";
    btn.textContent = "Speak";
    btn.addEventListener("click", () => speakBilingual(sign.english, sign.amharic));
    tdAct.appendChild(btn);

    tr.append(tdSign, tdAm, tdCue, tdAct);
    ui.starterTableBody.appendChild(tr);
  }
}

function highlightStarterRow(id) {
  if (app.highlightedRowId === id) return;
  app.highlightedRowId = id;
  for (const row of ui.starterTableBody.querySelectorAll("tr")) {
    row.classList.toggle("active-row", row.dataset.id === id);
  }
}

function loadCustomSigns() {
  try {
    const parsed = JSON.parse(localStorage.getItem(STORAGE_KEY) || "[]");
    if (Array.isArray(parsed)) {
      app.customSigns = parsed.filter(
        (s) => s && typeof s.english === "string" && Array.isArray(s.samples) && s.samples.length > 0
      );
    }
  } catch {
    app.customSigns = [];
  }
}

function saveCustomSignsStore() {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(app.customSigns));
  } catch {
    showNotice("Storage full");
  }
}

function loadPrefs() {
  try {
    const prefs = JSON.parse(localStorage.getItem(PREFS_KEY) || "{}");
    if (typeof prefs.autoSpeak === "boolean") app.autoSpeak = prefs.autoSpeak;
    if (typeof prefs.autoAdd === "boolean") app.autoAdd = prefs.autoAdd;
  } catch {
    // Use defaults
  }
}

function savePrefs() {
  try {
    localStorage.setItem(PREFS_KEY, JSON.stringify({ autoSpeak: app.autoSpeak, autoAdd: app.autoAdd }));
  } catch {
    // Ignore storage errors
  }
}

function renderCustomSigns() {
  ui.exportBtn.disabled = app.customSigns.length === 0;
  ui.customSignsList.innerHTML = "";

  for (const sign of app.customSigns) {
    const row = document.createElement("div");
    row.className = "custom-row";

    const label = document.createElement("div");
    label.className = "custom-label";

    const en = document.createElement("span");
    en.className = "custom-en";
    en.textContent = sign.english;
    label.appendChild(en);

    if (sign.amharic) {
      const am = document.createElement("span");
      am.className = "custom-am";
      am.lang = "am";
      am.textContent = sign.amharic;
      label.appendChild(am);
    }

    const meta = document.createElement("span");
    meta.className = "custom-meta";
    meta.textContent = `${sign.handCount}H · ${sign.samples.length}f`;
    label.appendChild(meta);

    const actions = document.createElement("div");
    actions.className = "row-tight";

    const speakBtn = document.createElement("button");
    speakBtn.type = "button";
    speakBtn.className = "btn btn-sm";
    speakBtn.textContent = "Speak";
    speakBtn.addEventListener("click", () => speakBilingual(sign.english, sign.amharic));

    const delBtn = document.createElement("button");
    delBtn.type = "button";
    delBtn.className = "btn btn-sm";
    delBtn.textContent = "Delete";
    delBtn.addEventListener("click", () => {
      app.customSigns = app.customSigns.filter((s) => s.id !== sign.id);
      saveCustomSignsStore();
      renderCustomSigns();
      showNotice("Sign deleted");
    });

    actions.append(speakBtn, delBtn);
    row.append(label, actions);
    ui.customSignsList.appendChild(row);
  }
}

function saveTrainedSign() {
  const english = ui.englishInput.value.trim();
  const amharic = ui.amharicInput.value.trim();
  const handCount = app.recordedHands || 1;
  if (!english || app.samples.length < TARGET_FRAMES) return;

  const existingIdx = app.customSigns.findIndex(
    (s) => s.english.toLowerCase() === english.toLowerCase() && s.handCount === handCount
  );

  const record = {
    id: existingIdx >= 0 ? app.customSigns[existingIdx].id : `custom_${crypto.randomUUID()}`,
    english,
    amharic,
    handCount,
    samples: app.samples.slice(),
    createdAt: Date.now()
  };

  if (existingIdx >= 0) app.customSigns[existingIdx] = record;
  else app.customSigns.unshift(record);

  saveCustomSignsStore();
  ui.englishInput.value = "";
  ui.amharicInput.value = "";
  app.samples = [];
  app.recordedHands = null;
  updateTrainerUI();
  renderCustomSigns();
  showNotice(`Saved ${english}`);
}

function exportJson() {
  if (app.customSigns.length === 0) return;
  const payload = {
    app: "Lisan",
    version: 2,
    exportedAt: Date.now(),
    signs: app.customSigns
  };
  const blob = new Blob([JSON.stringify(payload, null, 2)], { type: "application/json" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = "lisan-signs.json";
  a.click();
  URL.revokeObjectURL(url);
  showNotice("Exported lisan-signs.json");
}

async function importJson(file) {
  try {
    const parsed = JSON.parse(await file.text());
    const list = Array.isArray(parsed.signs) ? parsed.signs : [];
    let added = 0;

    for (const item of list) {
      const english = typeof item.english === "string" ? item.english.trim() : "";
      if (!english || !Array.isArray(item.samples) || item.samples.length === 0) continue;

      const hands = item.handCount === 2 || item.samples[0].length === TWO_LEN ? 2 : 1;
      const expected = hands === 2 ? TWO_LEN : SINGLE_LEN;
      const valid = item.samples.filter((r) => Array.isArray(r) && r.length === expected);
      if (valid.length === 0) continue;

      const entry = {
        id: item.id || `custom_${crypto.randomUUID()}`,
        english,
        amharic: typeof item.amharic === "string" ? item.amharic.trim() : "",
        handCount: hands,
        samples: valid,
        createdAt: item.createdAt || Date.now()
      };

      const idx = app.customSigns.findIndex((s) => s.id === entry.id);
      if (idx >= 0) app.customSigns[idx] = entry;
      else app.customSigns.unshift(entry);
      added++;
    }

    if (added === 0) {
      showNotice("No valid signs in file");
      return;
    }

    saveCustomSignsStore();
    renderCustomSigns();
    showNotice(`Imported ${added} ${added === 1 ? "sign" : "signs"}`);
  } catch {
    showNotice("Invalid JSON file");
  }
}

function syncMirror() {
  ui.video.classList.toggle("mirrored", app.mirrored);
  ui.mirrorBtn.classList.toggle("active", app.mirrored);
  ui.mirrorBtn.setAttribute("aria-pressed", String(app.mirrored));
}

function syncPrefsUI() {
  ui.autoSpeakBtn.classList.toggle("active", app.autoSpeak);
  ui.autoSpeakBtn.setAttribute("aria-pressed", String(app.autoSpeak));
  ui.autoAddCheckbox.checked = app.autoAdd;
}

function bindEvents() {
  ui.toggleCameraBtn.addEventListener("click", () => {
    if (app.running) stopCamera();
    else startCamera();
  });

  ui.switchCameraBtn.addEventListener("click", () => {
    app.deviceId = "";
    app.facingMode = app.facingMode === "user" ? "environment" : "user";
    app.mirrored = app.facingMode === "user";
    syncMirror();
    if (app.running) startCamera();
  });

  ui.cameraSelect.addEventListener("change", () => {
    app.deviceId = ui.cameraSelect.value;
    if (app.running) startCamera();
  });

  ui.mirrorBtn.addEventListener("click", () => {
    app.mirrored = !app.mirrored;
    syncMirror();
  });

  ui.autoSpeakBtn.addEventListener("click", () => {
    app.autoSpeak = !app.autoSpeak;
    savePrefs();
    syncPrefsUI();
  });

  ui.speakWordBtn.addEventListener("click", () => {
    if (app.confirmedSign) speakBilingual(app.confirmedSign.english, app.confirmedSign.amharic);
  });

  ui.autoAddCheckbox.addEventListener("change", () => {
    app.autoAdd = ui.autoAddCheckbox.checked;
    savePrefs();
  });

  ui.speakSentenceBtn.addEventListener("click", () => {
    if (app.sentence.length === 0) return;
    const en = app.sentence.map((w) => w.english).join(" ");
    const am = app.sentence.map((w) => w.amharic).filter(Boolean).join(" ");
    speakBilingual(en, am);
  });

  ui.undoBtn.addEventListener("click", () => {
    app.sentence.pop();
    renderSentence();
  });

  ui.clearSentenceBtn.addEventListener("click", () => {
    app.sentence = [];
    renderSentence();
  });

  ui.englishInput.addEventListener("input", updateTrainerUI);
  ui.recordBtn.addEventListener("click", startRecording);
  ui.saveSignBtn.addEventListener("click", saveTrainedSign);
  ui.exportBtn.addEventListener("click", exportJson);
  ui.importBtn.addEventListener("click", () => ui.importInput.click());
  ui.importInput.addEventListener("change", () => {
    const file = ui.importInput.files && ui.importInput.files[0];
    if (file) importJson(file);
    ui.importInput.value = "";
  });
}

if ("serviceWorker" in navigator) {
  navigator.serviceWorker.register("./sw.js").catch(() => {});
}

loadPrefs();
loadCustomSigns();
renderStarterTable();
renderSentence();
renderCustomSigns();
renderReadout(null);
syncMirror();
syncPrefsUI();
updateTrainerUI();
bindEvents();
