/**
 * LedgeKit Zero-Server Crypto & Google Drive appDataFolder Client
 * - Runs 100% in the browser; never contacts any LedgeKit server.
 * - Reads/writes `ledgekit-backup.json` in the user's private Google Drive `appDataFolder`,
 *   matching GoogleDriveAuthManager.kt on Android.
 * - Implements byte-for-byte compatible PBKDF2-HMAC-SHA256 (210,000 iters) + AES-256-GCM
 *   passphrase encryption/decryption matching LedgeKitKeystoreManager.kt (`ledgekit_passphrase_gcm_v1`).
 */

export const BACKUP_FILENAME = 'ledgekit-backup.json';
export const PASSPHRASE_ENVELOPE_FORMAT = 'ledgekit_passphrase_gcm_v1';
export const PBKDF2_ITERATIONS = 210000;
export const DRIVE_SCOPES = 'email profile https://www.googleapis.com/auth/drive.appdata';

// Public Web OAuth Client ID from LedgeKit's Google Cloud Project (not a secret).
// Once set here, users sign in with 1-click Google Account Login without ever seeing a Client ID.
export const DEFAULT_GOOGLE_WEB_CLIENT_ID = '933073771758-nl8gnvhdd8rrj0fv0evitch1eve4u1i8.apps.googleusercontent.com';
const LS_CLIENT_ID = 'ledgekit_web_oauth_client_id';

export function getSavedOAuthClientId() {
  const urlParams = new URLSearchParams(window.location.search);
  const fromUrl = (urlParams.get('client_id') || '').trim();
  if (fromUrl && fromUrl.endsWith('.apps.googleusercontent.com')) {
    localStorage.setItem(LS_CLIENT_ID, fromUrl);
    return fromUrl;
  }
  return (DEFAULT_GOOGLE_WEB_CLIENT_ID || localStorage.getItem(LS_CLIENT_ID) || '').trim();
}

export function saveOAuthClientId(clientId) {
  const clean = (clientId || '').trim();
  if (!clean) {
    localStorage.removeItem(LS_CLIENT_ID);
  } else {
    localStorage.setItem(LS_CLIENT_ID, clean);
  }
}

/* ---------------- Web Crypto API: ledgekit_passphrase_gcm_v1 ---------------- */

function b64ToBytes(b64) {
  const bin = atob(b64.replace(/\s+/g, ''));
  const arr = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) arr[i] = bin.charCodeAt(i);
  return arr;
}

function bytesToB64(bytes) {
  let bin = '';
  const arr = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  for (let i = 0; i < arr.length; i++) bin += String.fromCharCode(arr[i]);
  return btoa(bin);
}

export function isPassphraseEncryptedBackup(rawText) {
  try {
    const obj = JSON.parse((rawText || '').trim());
    return obj && obj.format === PASSPHRASE_ENVELOPE_FORMAT;
  } catch {
    return false;
  }
}

async function deriveAesKey(passphrase, saltBytes, iterations) {
  const enc = new TextEncoder();
  const baseKey = await crypto.subtle.importKey(
    'raw',
    enc.encode(passphrase),
    'PBKDF2',
    false,
    ['deriveKey']
  );
  return crypto.subtle.deriveKey(
    { name: 'PBKDF2', salt: saltBytes, iterations, hash: 'SHA-256' },
    baseKey,
    { name: 'AES-GCM', length: 256 },
    false,
    ['encrypt', 'decrypt']
  );
}

export async function decryptBackupWithPassphrase(envelopeText, passphrase) {
  const obj = JSON.parse(envelopeText.trim());
  if (obj.format !== PASSPHRASE_ENVELOPE_FORMAT) {
    throw new Error('Not a passphrase-encrypted LedgeKit backup.');
  }
  const iterations = Math.min(1000000, Math.max(10000, Number(obj.iterations) || PBKDF2_ITERATIONS));
  const salt = b64ToBytes(obj.salt);
  const iv = b64ToBytes(obj.iv);
  const ct = b64ToBytes(obj.ciphertext);
  const key = await deriveAesKey(passphrase, salt, iterations);
  const plainBuf = await crypto.subtle.decrypt(
    { name: 'AES-GCM', iv, tagLength: 128 },
    key,
    ct
  );
  return new TextDecoder().decode(plainBuf);
}

export async function encryptBackupWithPassphrase(plainJson, passphrase) {
  if (!passphrase || passphrase.length < 6) {
    throw new Error('Backup passphrase must be at least 6 characters.');
  }
  const salt = crypto.getRandomValues(new Uint8Array(16));
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const key = await deriveAesKey(passphrase, salt, PBKDF2_ITERATIONS);
  const ctBuf = await crypto.subtle.encrypt(
    { name: 'AES-GCM', iv, tagLength: 128 },
    key,
    new TextEncoder().encode(plainJson)
  );
  return JSON.stringify(
    {
      format: PASSPHRASE_ENVELOPE_FORMAT,
      kdf: 'PBKDF2WithHmacSHA256',
      iterations: PBKDF2_ITERATIONS,
      salt: bytesToB64(salt),
      iv: bytesToB64(iv),
      ciphertext: bytesToB64(new Uint8Array(ctBuf))
    },
    null,
    2
  );
}

/* ---------------- Google Identity Services + Drive v3 ---------------- */

export function requestGoogleAccessToken(clientId) {
  return new Promise((resolve, reject) => {
    if (!clientId) {
      reject(new Error('Enter your Google OAuth Web Client ID first.'));
      return;
    }
    if (!window.google || !window.google.accounts || !window.google.accounts.oauth2) {
      reject(new Error('Google Sign-In library is still loading. Please try again in a second.'));
      return;
    }
    const tokenClient = window.google.accounts.oauth2.initTokenClient({
      client_id: clientId,
      scope: DRIVE_SCOPES,
      callback: (resp) => {
        if (resp.error) {
          reject(new Error(resp.error_description || resp.error));
        } else if (resp.access_token) {
          resolve(resp.access_token);
        } else {
          reject(new Error('No access token returned by Google.'));
        }
      },
      error_callback: (err) => {
        reject(new Error(err?.message || 'Google sign-in popup was closed or blocked.'));
      }
    });
    tokenClient.requestAccessToken({ prompt: '' });
  });
}

export async function fetchGoogleUserProfile(accessToken) {
  const res = await fetch('https://www.googleapis.com/oauth2/v3/userinfo', {
    headers: { Authorization: `Bearer ${accessToken}` }
  });
  if (!res.ok) throw new Error(`Google profile fetch failed (HTTP ${res.status})`);
  const data = await res.json();
  return {
    email: (data.email || '').trim(),
    name: (data.name || data.email || 'LedgeKit User').trim(),
    picture: data.picture || ''
  };
}

export async function listDriveBackupFiles(accessToken) {
  const url =
    `https://www.googleapis.com/drive/v3/files?spaces=appDataFolder` +
    `&q=${encodeURIComponent(`name='${BACKUP_FILENAME}'`)}` +
    `&orderBy=modifiedTime%20desc&pageSize=10&fields=files(id,name,modifiedTime,headRevisionId,size)`;
  const res = await fetch(url, {
    headers: { Authorization: `Bearer ${accessToken}` }
  });
  if (res.status === 401) throw new Error('Google session expired. Please reconnect Drive.');
  if (!res.ok) throw new Error(`Drive list failed (HTTP ${res.status})`);
  const data = await res.json();
  return Array.isArray(data.files) ? data.files : [];
}

export async function findDriveBackupFile(accessToken) {
  const files = await listDriveBackupFiles(accessToken);
  return files.length > 0 ? files[0] : null;
}

export async function downloadDriveBackup(accessToken) {
  const file = await findDriveBackupFile(accessToken);
  if (!file) return { file: null, rawText: null };
  const res = await fetch(
    `https://www.googleapis.com/drive/v3/files/${encodeURIComponent(file.id)}?alt=media`,
    { headers: { Authorization: `Bearer ${accessToken}` } }
  );
  if (res.status === 401) throw new Error('Google session expired. Please reconnect Drive.');
  if (!res.ok) throw new Error(`Drive download failed (HTTP ${res.status})`);
  const rawText = await res.text();
  return { file, rawText };
}

export async function uploadDriveBackup(accessToken, payloadText, { expectedRevisionId = null, expectedModifiedTime = null } = {}) {
  const existing = await findDriveBackupFile(accessToken);
  if (existing && existing.id) {
    const revMismatch = expectedRevisionId && existing.headRevisionId && existing.headRevisionId !== expectedRevisionId;
    const modMismatch = !expectedRevisionId && expectedModifiedTime && existing.modifiedTime && existing.modifiedTime !== expectedModifiedTime;
    if (revMismatch || modMismatch) {
      const err = new Error('Remote Drive backup changed mid-sync');
      err.code = 'DRIVE_REVISION_CONFLICT';
      throw err;
    }
    const res = await fetch(
      `https://www.googleapis.com/upload/drive/v3/files/${encodeURIComponent(existing.id)}?uploadType=media`,
      {
        method: 'PATCH',
        headers: {
          Authorization: `Bearer ${accessToken}`,
          'Content-Type': 'application/json; charset=UTF-8'
        },
        body: payloadText
      }
    );
    if (res.status === 401) throw new Error('Google session expired. Please reconnect Drive.');
    if (!res.ok) throw new Error(`Drive update failed (HTTP ${res.status})`);
    return await res.json();
  }

  // Create new file inside appDataFolder via multipart upload
  const boundary = 'ledgekit_web_' + Date.now();
  const metadata = JSON.stringify({
    name: BACKUP_FILENAME,
    parents: ['appDataFolder'],
    mimeType: 'application/json'
  });
  const multipartBody =
    `--${boundary}\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n${metadata}\r\n` +
    `--${boundary}\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n${payloadText}\r\n` +
    `--${boundary}--`;

  const res = await fetch(
    'https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart',
    {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${accessToken}`,
        'Content-Type': `multipart/related; boundary=${boundary}`
      },
      body: multipartBody
    }
  );
  if (res.status === 401) throw new Error('Google session expired. Please reconnect Drive.');
  if (!res.ok) throw new Error(`Drive upload failed (HTTP ${res.status})`);
  const created = await res.json();

  // Verify no simultaneous first upload created a duplicate backup file (N1 parity with Android)
  let allFiles = null;
  try {
    allFiles = await listDriveBackupFiles(accessToken);
  } catch {
    // Ignore transient post-create list errors so an already-succeeded upload isn't reported as failed
    return created;
  }
  if (allFiles.length > 1) {
    // If another older canonical file exists (tie-break by id), best-effort delete only our duplicate
    if (created?.id) {
      const sorted = [...allFiles].sort((a, b) => {
        const ta = a.modifiedTime ? Date.parse(a.modifiedTime) : Number.MAX_SAFE_INTEGER;
        const tb = b.modifiedTime ? Date.parse(b.modifiedTime) : Number.MAX_SAFE_INTEGER;
        if (ta !== tb) return ta - tb;
        return String(a.id || '').localeCompare(String(b.id || ''));
      });
      const canonicalId = sorted[0]?.id;
      if (canonicalId && canonicalId !== created.id) {
        try {
          await fetch(`https://www.googleapis.com/drive/v3/files/${encodeURIComponent(created.id)}`, {
            method: 'DELETE',
            headers: { Authorization: `Bearer ${accessToken}` }
          });
        } catch {
          // Best-effort cleanup; caller will retry and merge
        }
      }
    }
    const err = new Error(`Concurrent first upload detected (${allFiles.length} files)`);
    err.code = 'DRIVE_REVISION_CONFLICT';
    throw err;
  }
  return created;
}

/* ---------------- Local Download Helpers ---------------- */

export function triggerFileDownload(filename, content, mimeType = 'application/json') {
  const blob = new Blob([content], { type: mimeType });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 2500);
}

const SS_DRIVE_SESSION = 'ledgekit_drive_session_v1';
const LS_LAST_SYNC_META = 'ledgekit_last_sync_meta_v1';

export function saveDriveSession({ accessToken, email, name, expiresInSec = 3300 }) {
  try {
    const expiresAt = Date.now() + Math.max(300, Number(expiresInSec || 3300) - 180) * 1000;
    sessionStorage.setItem(SS_DRIVE_SESSION, JSON.stringify({ accessToken, email, name, expiresAt }));
  } catch { /* ignore */ }
}

export function loadDriveSession() {
  try {
    const raw = sessionStorage.getItem(SS_DRIVE_SESSION);
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    if (!parsed?.accessToken || !parsed?.expiresAt || Date.now() >= parsed.expiresAt) {
      sessionStorage.removeItem(SS_DRIVE_SESSION);
      return null;
    }
    return parsed;
  } catch {
    return null;
  }
}

export function clearDriveSession() {
  try { sessionStorage.removeItem(SS_DRIVE_SESSION); } catch { /* ignore */ }
}

export function saveLastSyncMeta({ email, name, lastSyncMillis }) {
  try {
    localStorage.setItem(LS_LAST_SYNC_META, JSON.stringify({
      email: email || '',
      name: name || '',
      lastSyncMillis: lastSyncMillis || Date.now()
    }));
  } catch { /* ignore */ }
}

export function loadLastSyncMeta() {
  try {
    const raw = localStorage.getItem(LS_LAST_SYNC_META);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

export function clearLastSyncMeta() {
  try { localStorage.removeItem(LS_LAST_SYNC_META); } catch { /* ignore */ }
}
