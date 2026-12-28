import crypto from "node:crypto";
import http from "node:http";
import { Firestore } from "@google-cloud/firestore";

const PORT = Number(process.env.PORT || 8080);
const DATABASE_ID = process.env.FIRESTORE_DATABASE_ID || "yt-guard-sync-db";
const COLLECTION = "paired_devices";

const firestore = new Firestore({ databaseId: DATABASE_ID });

const PAIR_CODE_REGEX = /^[A-Z2-9]{6}$/;
const PIN_REGEX = /^\d{4}$/;
const MAX_BODY_BYTES = 16 * 1024;
const MAX_FAILED_PIN_ATTEMPTS = 5;
const LOCKOUT_MS = 60_000;
const ONLINE_WINDOW_MS = 45_000;

function json(res, status, payload) {
  const body = JSON.stringify(payload);
  res.writeHead(status, {
    "Content-Type": "application/json; charset=utf-8",
    "Content-Length": Buffer.byteLength(body),
    "Cache-Control": "no-store",
  });
  res.end(body);
}

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let total = 0;
    req.on("data", (chunk) => {
      total += chunk.length;
      if (total > MAX_BODY_BYTES) {
        reject(new Error("BODY_TOO_LARGE"));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => {
      try {
        const text = Buffer.concat(chunks).toString("utf8");
        resolve(text ? JSON.parse(text) : {});
      } catch {
        reject(new Error("INVALID_JSON"));
      }
    });
    req.on("error", reject);
  });
}

function normalizePairCode(raw) {
  return String(raw || "")
    .trim()
    .toUpperCase()
    .replace(/[^A-Z0-9]/g, "");
}

function hashPin(pin, salt) {
  return crypto.createHash("sha256").update(`${salt}:${pin}`, "utf8").digest("hex");
}

function safeEqualHex(a, b) {
  if (typeof a !== "string" || typeof b !== "string" || a.length === 0 || a.length !== b.length) {
    return false;
  }
  return crypto.timingSafeEqual(Buffer.from(a, "utf8"), Buffer.from(b, "utf8"));
}

function sanitizeText(raw, maxLen) {
  return String(raw || "").trim().slice(0, maxLen);
}

function clampInt(raw, min, max, fallback = 0) {
  const n = Number(raw);
  if (!Number.isFinite(n)) return fallback;
  return Math.max(min, Math.min(max, Math.round(n)));
}

async function verifyParentPinOrFail(docRef, data, pin, nowMs) {
  if (!PIN_REGEX.test(String(pin || ""))) {
    return { ok: false, status: 400, error: "INVALID_PIN_FORMAT", message: "Mã PIN phải gồm đúng 4 chữ số." };
  }

  const lockoutUntil = Number(data.parentLockoutUntilMs || 0);
  if (lockoutUntil > nowMs) {
    const remainingSec = Math.ceil((lockoutUntil - nowMs) / 1000);
    return {
      ok: false,
      status: 429,
      error: "LOCKED_OUT",
      remainingSeconds: remainingSec,
      message: `Nhập sai mã PIN quá nhiều lần. Vui lòng thử lại sau ${remainingSec} giây.`,
    };
  }

  const computed = hashPin(pin, String(data.pinSalt || ""));
  if (safeEqualHex(computed, String(data.pinHash || ""))) {
    if (Number(data.failedPinAttempts || 0) > 0 || lockoutUntil > 0) {
      await docRef.update({ failedPinAttempts: 0, parentLockoutUntilMs: 0 });
    }
    return { ok: true };
  }

  const nextFails = Number(data.failedPinAttempts || 0) + 1;
  if (nextFails >= MAX_FAILED_PIN_ATTEMPTS) {
    const until = nowMs + LOCKOUT_MS;
    await docRef.update({ failedPinAttempts: 0, parentLockoutUntilMs: until });
    return {
      ok: false,
      status: 429,
      error: "LOCKED_OUT",
      remainingSeconds: Math.ceil(LOCKOUT_MS / 1000),
      message: "Nhập sai mã PIN 5 lần liên tiếp. Tạm khóa 60 giây.",
    };
  }

  await docRef.update({ failedPinAttempts: nextFails });
  const remainingAttempts = MAX_FAILED_PIN_ATTEMPTS - nextFails;
  return {
    ok: false,
    status: 401,
    error: "WRONG_PIN",
    remainingAttempts,
    message: `Mã PIN không đúng (còn ${remainingAttempts} lần thử).`,
  };
}

function buildParentStatusPayload(pairCode, data, nowMs) {
  const lastSeenMs = Number(data.lastSeenMs || 0);
  const ageMs = lastSeenMs > 0 ? Math.max(0, nowMs - lastSeenMs) : Number.MAX_SAFE_INTEGER;
  const isOnline = lastSeenMs > 0 && ageMs <= ONLINE_WINDOW_MS;
  return {
    ok: true,
    pairCode,
    childName: String(data.childName || "Máy của bé"),
    youtubeMinutes: Number(data.youtubeMinutes || 0),
    youtubeKidsMinutes: Number(data.youtubeKidsMinutes || 0),
    watchedMinutes: Number(data.watchedMinutes || 0),
    dailyLimitMinutes: Number(data.dailyLimitMinutes || 60),
    bonusMinutesToday: Number(data.bonusMinutesToday || 0),
    effectiveLimitMinutes: Number(data.effectiveLimitMinutes || 60),
    isWatchingYouTube: isOnline ? Boolean(data.isWatchingYouTube) : false,
    activeAppName: isOnline ? String(data.activeAppName || "") : "",
    isDailyLimitReached: Boolean(data.isDailyLimitReached),
    isEyeBreakActive: isOnline ? Boolean(data.isEyeBreakActive) : false,
    isOnline,
    lastSeenMs,
    lastSeenSecondsAgo: lastSeenMs > 0 ? Math.floor(ageMs / 1000) : -1,
    remoteLocked: Boolean(data.remoteLocked),
    remoteLockMessage: String(data.remoteLockMessage || ""),
    remoteLockedAtMs: Number(data.remoteLockedAtMs || 0),
    commandVersion: Number(data.commandVersion || 0),
    serverTimeMs: nowMs,
  };
}

async function handleChildSync(body, res) {
  const pairCode = normalizePairCode(body.pairCode);
  const childToken = sanitizeText(body.childToken, 128);
  const pinSalt = sanitizeText(body.pinSalt, 128);
  const pinHash = sanitizeText(body.pinHash, 128);

  if (!PAIR_CODE_REGEX.test(pairCode)) {
    return json(res, 400, { ok: false, error: "INVALID_PAIR_CODE" });
  }
  if (childToken.length < 16 || pinSalt.length < 8 || pinHash.length !== 64) {
    return json(res, 400, { ok: false, error: "INVALID_AUTH_MATERIAL" });
  }

  const nowMs = Date.now();
  const docRef = firestore.collection(COLLECTION).doc(pairCode);
  const snap = await docRef.get();

  const childTokenHash = crypto.createHash("sha256").update(childToken, "utf8").digest("hex");
  const telemetry = {
    childName: sanitizeText(body.childName, 40) || "Máy của bé",
    pinSalt,
    pinHash,
    youtubeMinutes: clampInt(body.youtubeMinutes, 0, 1440, 0),
    youtubeKidsMinutes: clampInt(body.youtubeKidsMinutes, 0, 1440, 0),
    watchedMinutes: clampInt(body.watchedMinutes, 0, 1440, 0),
    dailyLimitMinutes: clampInt(body.dailyLimitMinutes, 1, 1440, 60),
    bonusMinutesToday: clampInt(body.bonusMinutesToday, 0, 720, 0),
    effectiveLimitMinutes: clampInt(body.effectiveLimitMinutes, 1, 1440, 60),
    isWatchingYouTube: Boolean(body.isWatchingYouTube),
    activeAppName: sanitizeText(body.activeAppName, 40),
    isDailyLimitReached: Boolean(body.isDailyLimitReached),
    isEyeBreakActive: Boolean(body.isEyeBreakActive),
    appVersion: sanitizeText(body.appVersion, 24),
    lastSeenMs: nowMs,
  };

  if (!snap.exists) {
    await docRef.set({
      ...telemetry,
      childTokenHash,
      remoteLocked: false,
      remoteLockMessage: "",
      remoteLockedAtMs: 0,
      commandVersion: 0,
      failedPinAttempts: 0,
      parentLockoutUntilMs: 0,
      createdAtMs: nowMs,
    });
    return json(res, 200, {
      ok: true,
      remoteLocked: false,
      remoteLockMessage: "",
      remoteLockedAtMs: 0,
      commandVersion: 0,
      serverTimeMs: nowMs,
    });
  }

  const existing = snap.data() || {};
  if (!safeEqualHex(childTokenHash, String(existing.childTokenHash || ""))) {
    return json(res, 403, { ok: false, error: "PAIR_CODE_CONFLICT" });
  }

  await docRef.update(telemetry);

  return json(res, 200, {
    ok: true,
    remoteLocked: Boolean(existing.remoteLocked),
    remoteLockMessage: String(existing.remoteLockMessage || ""),
    remoteLockedAtMs: Number(existing.remoteLockedAtMs || 0),
    commandVersion: Number(existing.commandVersion || 0),
    serverTimeMs: nowMs,
  });
}

async function handleChildAckPinUnlock(body, res) {
  const pairCode = normalizePairCode(body.pairCode);
  const childToken = sanitizeText(body.childToken, 128);
  const pin = String(body.pin || "");

  if (!PAIR_CODE_REGEX.test(pairCode) || childToken.length < 16) {
    return json(res, 400, { ok: false, error: "INVALID_REQUEST" });
  }

  const nowMs = Date.now();
  const docRef = firestore.collection(COLLECTION).doc(pairCode);
  const snap = await docRef.get();
  if (!snap.exists) {
    return json(res, 404, { ok: false, error: "NOT_FOUND" });
  }

  const data = snap.data() || {};
  const childTokenHash = crypto.createHash("sha256").update(childToken, "utf8").digest("hex");
  if (!safeEqualHex(childTokenHash, String(data.childTokenHash || ""))) {
    return json(res, 403, { ok: false, error: "FORBIDDEN" });
  }

  const pinCheck = await verifyParentPinOrFail(docRef, data, pin, nowMs);
  if (!pinCheck.ok) {
    return json(res, pinCheck.status, pinCheck);
  }

  const nextVersion = Number(data.commandVersion || 0) + 1;
  await docRef.update({
    remoteLocked: false,
    remoteLockMessage: "",
    remoteLockedAtMs: 0,
    commandVersion: nextVersion,
  });

  return json(res, 200, {
    ok: true,
    remoteLocked: false,
    commandVersion: nextVersion,
    serverTimeMs: nowMs,
  });
}

async function handleParentStatus(body, res) {
  const pairCode = normalizePairCode(body.pairCode);
  const pin = String(body.pin || "");

  if (!PAIR_CODE_REGEX.test(pairCode)) {
    return json(res, 400, {
      ok: false,
      error: "INVALID_PAIR_CODE",
      message: "Mã ghép nối phải gồm đúng 6 ký tự (VD: AB23CD).",
    });
  }

  const nowMs = Date.now();
  const docRef = firestore.collection(COLLECTION).doc(pairCode);
  const snap = await docRef.get();
  if (!snap.exists) {
    return json(res, 404, {
      ok: false,
      error: "NOT_FOUND",
      message: "Không tìm thấy máy con với mã này. Hãy mở app trên máy con để đồng bộ trước.",
    });
  }

  const data = snap.data() || {};
  const pinCheck = await verifyParentPinOrFail(docRef, data, pin, nowMs);
  if (!pinCheck.ok) {
    return json(res, pinCheck.status, pinCheck);
  }

  return json(res, 200, buildParentStatusPayload(pairCode, data, nowMs));
}

async function handleParentLock(body, res) {
  const pairCode = normalizePairCode(body.pairCode);
  const pin = String(body.pin || "");
  const locked = Boolean(body.locked);
  const message = sanitizeText(body.message, 160);

  if (!PAIR_CODE_REGEX.test(pairCode)) {
    return json(res, 400, {
      ok: false,
      error: "INVALID_PAIR_CODE",
      message: "Mã ghép nối phải gồm đúng 6 ký tự.",
    });
  }

  const nowMs = Date.now();
  const docRef = firestore.collection(COLLECTION).doc(pairCode);
  const snap = await docRef.get();
  if (!snap.exists) {
    return json(res, 404, {
      ok: false,
      error: "NOT_FOUND",
      message: "Không tìm thấy máy con với mã ghép nối này.",
    });
  }

  const data = snap.data() || {};
  const pinCheck = await verifyParentPinOrFail(docRef, data, pin, nowMs);
  if (!pinCheck.ok) {
    return json(res, pinCheck.status, pinCheck);
  }

  const nextVersion = Number(data.commandVersion || 0) + 1;
  const updateFields = {
    remoteLocked: locked,
    remoteLockMessage: locked ? message : "",
    remoteLockedAtMs: locked ? nowMs : 0,
    commandVersion: nextVersion,
  };
  await docRef.update(updateFields);

  return json(res, 200, buildParentStatusPayload(pairCode, { ...data, ...updateFields }, nowMs));
}

const server = http.createServer(async (req, res) => {
  try {
    const url = new URL(req.url || "/", `http://${req.headers.host || "localhost"}`);
    const pathname = url.pathname;

    if (req.method === "GET" && (pathname === "/" || pathname === "/health")) {
      return json(res, 200, { ok: true, service: "youtube-time-guard-sync", version: "1.1.0" });
    }

    if (req.method !== "POST") {
      return json(res, 405, { ok: false, error: "METHOD_NOT_ALLOWED" });
    }

    const body = await readJsonBody(req);

    if (pathname === "/api/child/sync") {
      return await handleChildSync(body, res);
    }
    if (pathname === "/api/child/ack-pin-unlock") {
      return await handleChildAckPinUnlock(body, res);
    }
    if (pathname === "/api/parent/status") {
      return await handleParentStatus(body, res);
    }
    if (pathname === "/api/parent/lock") {
      return await handleParentLock(body, res);
    }

    return json(res, 404, { ok: false, error: "ROUTE_NOT_FOUND" });
  } catch (err) {
    if (err && (err.message === "BODY_TOO_LARGE" || err.message === "INVALID_JSON")) {
      return json(res, 400, { ok: false, error: err.message });
    }
    console.error("Unhandled request error:", err);
    return json(res, 500, { ok: false, error: "INTERNAL_ERROR" });
  }
});

server.listen(PORT, "0.0.0.0", () => {
  console.log(`YouTube Time Guard Sync API listening on port ${PORT} (db=${DATABASE_ID})`);
});
