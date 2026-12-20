/* ============================================================================
   LedgeKit Web — Full Statement Importer & Reconciler (100% Browser-Only)
   Exact parity with LedgeKit Android StatementImportParser + Reconciler:
   - File extraction: PDF (with password prompt via PDF.js), XLSX/XLS (SheetJS),
     CSV/TSV, TXT, HTML — all parsed locally in browser memory.
   - Multi-format parsers: CSV/XLSX tables, GPay/PhonePe/Paytm/CRED multi-line
     PDF blocks, BHIM/Bank tabular rows, and UPI SMS / freeform text.
   - Reconciler: exact Ref/UTR dedupe, same-day exact amount match, same-day
     ±₹10.00 near match, UPI ID auto-categorization, split legs, bulk tags.
   ============================================================================ */

const EMAIL_HANDLES = new Set([
  'gmail', 'yahoo', 'outlook', 'hotmail', 'icloud', 'protonmail',
  'live', 'msn', 'ymail', 'rediffmail', 'aol', 'zoho'
]);

const NEAR_AMOUNT_TOLERANCE_PAISE = 1000; // ±₹10.00 on same calendar day

/* ---------------- Lazy Browser Script Loaders ---------------- */

function loadExternalScript(src) {
  return new Promise((resolve, reject) => {
    const existing = document.querySelector(`script[src="${src}"]`);
    if (existing) {
      if (existing.dataset.loaded === '1') return resolve();
      existing.addEventListener('load', () => resolve(), { once: true });
      existing.addEventListener('error', () => reject(new Error(`Failed to load ${src}`)), { once: true });
      return;
    }
    const s = document.createElement('script');
    s.src = src;
    s.async = true;
    s.onload = () => { s.dataset.loaded = '1'; resolve(); };
    s.onerror = () => reject(new Error(`Failed to load ${src}`));
    document.head.appendChild(s);
  });
}

async function ensurePdfJs() {
  if (window.pdfjsLib) return window.pdfjsLib;
  await loadExternalScript('https://cdnjs.cloudflare.com/ajax/libs/pdf.js/3.11.174/pdf.min.js');
  if (!window.pdfjsLib) throw new Error('PDF.js failed to initialize.');
  window.pdfjsLib.GlobalWorkerOptions.workerSrc =
    'https://cdnjs.cloudflare.com/ajax/libs/pdf.js/3.11.174/pdf.worker.min.js';
  return window.pdfjsLib;
}

async function ensureSheetJs() {
  if (window.XLSX) return window.XLSX;
  await loadExternalScript('https://cdn.sheetjs.com/xlsx-0.20.3/package/dist/xlsx.full.min.js');
  if (!window.XLSX) throw new Error('SheetJS failed to initialize.');
  return window.XLSX;
}

/* ---------------- File Extraction (PDF / XLSX / CSV / TXT / HTML) ---------------- */

export async function extractStatementFile(file, password = null) {
  const name = file?.name || 'statement';
  const lower = name.toLowerCase();

  if (lower.endsWith('.pdf')) {
    const pdfjsLib = await ensurePdfJs();
    const buf = await file.arrayBuffer();
    try {
      const task = pdfjsLib.getDocument({ data: new Uint8Array(buf), password: password || undefined });
      const doc = await task.promise;
      const pages = [];
      for (let i = 1; i <= doc.numPages; i++) {
        const page = await doc.getPage(i);
        const content = await page.getTextContent();
        // Reconstruct visual lines by Y coordinate so tabular PDFs stay aligned
        const lineBuckets = new Map();
        for (const item of content.items) {
          const str = (item.str || '').trim();
          if (!str) continue;
          const y = Math.round((item.transform?.[5] || 0) / 3) * 3;
          const x = item.transform?.[4] || 0;
          if (!lineBuckets.has(y)) lineBuckets.set(y, []);
          lineBuckets.get(y).push({ x, str });
        }
        const sortedYs = Array.from(lineBuckets.keys()).sort((a, b) => b - a);
        const pageLines = sortedYs.map((y) =>
          lineBuckets.get(y).sort((a, b) => a.x - b.x).map((it) => it.str).join(' ')
        );
        pages.push(pageLines.join('\n'));
      }
      return { status: 'ok', text: pages.join('\n'), fileName: name };
    } catch (err) {
      const isPassErr =
        err?.name === 'PasswordException' ||
        String(err?.message || '').toLowerCase().includes('password');
      if (isPassErr) {
        return {
          status: 'password_required',
          fileName: name,
          wrongPassword: Boolean(password)
        };
      }
      throw err;
    }
  }

  if (lower.endsWith('.xlsx') || lower.endsWith('.xls')) {
    const XLSX = await ensureSheetJs();
    const buf = await file.arrayBuffer();
    const wb = XLSX.read(new Uint8Array(buf), { type: 'array', cellDates: false });
    const allCsv = [];
    for (const sheetName of wb.SheetNames) {
      const ws = wb.Sheets[sheetName];
      const csv = XLSX.utils.sheet_to_csv(ws, { blankrows: false });
      if (csv && csv.trim()) allCsv.push(csv);
    }
    return { status: 'ok', text: allCsv.join('\n'), fileName: name };
  }

  let text = await file.text();
  if (lower.endsWith('.html') || lower.endsWith('.htm')) {
    const doc = new DOMParser().parseFromString(text, 'text/html');
    const rows = Array.from(doc.querySelectorAll('tr')).map((tr) =>
      Array.from(tr.querySelectorAll('th,td')).map((td) => td.textContent.trim()).join('\t')
    );
    text = rows.length >= 2 ? rows.join('\n') : (doc.body?.innerText || text);
  }
  return { status: 'ok', text, fileName: name };
}

/* ---------------- Source & Entity Helpers ---------------- */

export function detectSourceLabel(text, fileName = '') {
  const headerSample = `${fileName || ''}\n${(text || '').slice(0, 900)}`.toLowerCase();
  if (headerSample.includes('icici') || /cclaststatement|ccstatement/i.test(fileName || '')) return 'ICICI Bank Credit Card';
  if (headerSample.includes('hdfc')) return 'HDFC Bank';
  if (headerSample.includes('state bank') || /\bsbi\b/.test(headerSample)) return 'SBI';
  if (headerSample.includes('axis bank') || /\baxis\b/.test(headerSample)) return 'Axis Bank';
  if (headerSample.includes('kotak')) return 'Kotak Mahindra';
  if (headerSample.includes('idfc')) return 'IDFC FIRST';
  if (headerSample.includes('federal bank')) return 'Federal Bank';
  if (headerSample.includes('google pay') || headerSample.includes('googlepay') || headerSample.includes('gpay')) return 'Google Pay';
  if (headerSample.includes('phonepe')) return 'PhonePe';
  if (headerSample.includes('npci bhim') || /\bbhim\b/.test(headerSample)) return 'BHIM UPI';
  if (headerSample.includes('paytm')) return 'Paytm';
  if (headerSample.includes('pluxee') || headerSample.includes('sodexo')) return 'Pluxee';
  if (headerSample.includes('amazon pay') && !headerSample.includes('wallet load')) return 'Amazon Pay';
  if (/\bcred\b/.test(headerSample) && !headerSample.includes('credit')) return 'CRED';
  if (fileName && /\.(csv|tsv|xlsx|xls)$/i.test(fileName)) return fileName;
  return fileName || 'Bank / UPI Statement';
}

export function extractUpiId(...texts) {
  const re = /(?<![a-z0-9._-])([a-z0-9][a-z0-9._-]{1,63}@[a-z][a-z0-9]{1,24})(?![a-z0-9.])/gi;
  for (const raw of texts) {
    if (!raw) continue;
    let m;
    while ((m = re.exec(String(raw))) !== null) {
      const cand = m[1].trim().toLowerCase();
      const handle = cand.split('@')[1] || '';
      if (handle && !EMAIL_HANDLES.has(handle)) return cand;
    }
  }
  return null;
}

export function extractReferenceId(text) {
  if (!text) return null;
  const explicit = text.match(/(?:UTR\s*No\.?|UPI\s*Ref(?:erence)?\s*(?:No\.?|ID)?|UPI\s*Transaction\s*ID|Ref(?:erence)?\s*(?:No\.?|ID)?|RRN|Txn\s*ID)\s*[:#-]?\s*([A-Za-z0-9]{6,28})/i);
  if (explicit) return explicit[1].trim();
  const digits = text.match(/\b(\d{10,20})\b/);
  return digits ? digits[1] : null;
}

/* ---------------- Date & Amount Parsing ---------------- */

const MONTHS = {
  jan: 0, january: 0, feb: 1, february: 1, mar: 2, march: 2, apr: 3, april: 3,
  may: 4, jun: 5, june: 5, jul: 6, july: 6, aug: 7, august: 7,
  sep: 8, sept: 8, september: 8, oct: 9, october: 9, nov: 10, november: 10, dec: 11, december: 11
};

function parseFlexibleDate(str, timeStr = '') {
  if (!str) return null;
  const s = String(str).trim().replace(/,/g, ' ').replace(/\s+/g, ' ');
  let year = null, month = null, day = null;

  // YYYY-MM-DD or YYYY/MM/DD
  let m = s.match(/^(\d{4})[-/](\d{1,2})[-/](\d{1,2})$/);
  if (m) {
    year = Number(m[1]); month = Number(m[2]) - 1; day = Number(m[3]);
  }
  // DD/MM/YYYY or DD-MM-YYYY or DD/MM/YY
  if (year === null) {
    m = s.match(/^(\d{1,2})[-/](\d{1,2})[-/](\d{2,4})$/);
    if (m) {
      day = Number(m[1]); month = Number(m[2]) - 1; year = Number(m[3]);
      if (year < 100) year += 2000;
      if (month > 11 && day <= 12) { const tmp = day; day = month + 1; month = tmp - 1; }
    }
  }
  // DD MMM YYYY or DD-MMM-YYYY
  if (year === null) {
    m = s.match(/^(\d{1,2})[\s-]+([A-Za-z]{3,9})[\s-]+(\d{2,4})$/);
    if (m && MONTHS[m[2].toLowerCase()] !== undefined) {
      day = Number(m[1]); month = MONTHS[m[2].toLowerCase()]; year = Number(m[3]);
      if (year < 100) year += 2000;
    }
  }
  // MMM DD YYYY
  if (year === null) {
    m = s.match(/^([A-Za-z]{3,9})[\s-]+(\d{1,2})[\s-]+(\d{2,4})$/);
    if (m && MONTHS[m[1].toLowerCase()] !== undefined) {
      month = MONTHS[m[1].toLowerCase()]; day = Number(m[2]); year = Number(m[3]);
      if (year < 100) year += 2000;
    }
  }
  if (year === null || month < 0 || month > 11 || day < 1 || day > 31) return null;

  let hh = 12, mm = 0, ss = 0;
  const tm = String(timeStr || '').match(/(\d{1,2}):(\d{2})(?::(\d{2}))?\s*([AaPp][Mm])?/);
  if (tm) {
    hh = Number(tm[1]); mm = Number(tm[2]); ss = Number(tm[3] || 0);
    const ap = (tm[4] || '').toUpperCase();
    if (ap === 'PM' && hh < 12) hh += 12;
    if (ap === 'AM' && hh === 12) hh = 0;
  }
  const dt = new Date(year, month, day, hh, mm, ss, 0);
  return isNaN(dt.getTime()) ? null : dt.getTime();
}

function parseAmountToPaise(raw) {
  if (raw === null || raw === undefined) return 0;
  const cleaned = String(raw)
    .replace(/\b(?:Dr|Cr|DEBIT|CREDIT)\.?/gi, '')
    .replace(/[₹,\s]|Rs\.?|INR/gi, '')
    .replace(/[^\d.-]/g, '')
    .replace(/\.+$/, '');
  if (!cleaned || cleaned === '-' || cleaned === '.') return 0;
  const num = Number(cleaned);
  if (!isFinite(num)) return 0;
  return Math.round(Math.abs(num) * 100);
}

/* ---------------- Stage 1: CSV / TSV / XLSX Table Parser ---------------- */

function parseCsvRows(text, delim) {
  const rows = [];
  let row = [];
  let cell = '';
  let inQuotes = false;
  for (let i = 0; i < text.length; i++) {
    const ch = text[i];
    if (inQuotes) {
      if (ch === '"' && text[i + 1] === '"') { cell += '"'; i++; }
      else if (ch === '"') inQuotes = false;
      else cell += ch;
    } else {
      if (ch === '"') inQuotes = true;
      else if (ch === delim) { row.push(cell.trim()); cell = ''; }
      else if (ch === '\n' || ch === '\r') {
        if (ch === '\r' && text[i + 1] === '\n') i++;
        row.push(cell.trim());
        if (row.some((c) => c.length > 0)) rows.push(row);
        row = []; cell = '';
      } else cell += ch;
    }
  }
  if (cell.length > 0 || row.length > 0) {
    row.push(cell.trim());
    if (row.some((c) => c.length > 0)) rows.push(row);
  }
  return rows;
}

function tryParseDelimitedTable(text) {
  const lines = text.split(/\r?\n/).filter((l) => l.trim().length > 0);
  if (lines.length < 2) return [];
  const commaCount = lines.slice(0, 15).reduce((s, l) => s + (l.split(',').length - 1), 0);
  const tabCount = lines.slice(0, 15).reduce((s, l) => s + (l.split('\t').length - 1), 0);
  const delim = tabCount > commaCount ? '\t' : ',';
  if (Math.max(commaCount, tabCount) < 3) return [];

  const rows = parseCsvRows(text, delim);
  if (rows.length < 2) return [];

  // Find header row
  let headerIdx = -1;
  let cols = {};
  for (let i = 0; i < Math.min(rows.length, 30); i++) {
    const rowJoined = rows[i].join(' ');
    if (isSummaryOrMetaLine(rowJoined) && !/transaction\s+date/i.test(rowJoined)) continue;
    const lower = rows[i].map((c) => c.toLowerCase());
    const dateCol = lower.findIndex((c) => /^\s*(date|txn date|value date|transaction date)\s*$/.test(c) || /\b(txn date|value date|transaction date)\b/.test(c));
    const descCol = lower.findIndex((c) => /(narration|description|particulars|merchant|title|remark|details|payee)/.test(c));
    const debitCol = lower.findIndex((c) => /(debit|withdrawal|dr\b|paid|outflow)/.test(c) && !/credit/.test(c));
    const creditCol = lower.findIndex((c) => /(credit|deposit|cr\b|received|inflow)/.test(c) && !/debit/.test(c));
    const amtCol = lower.findIndex((c) => /(amount|amt)/.test(c) && !/due|minimum|total/i.test(c));
    const typeCol = lower.findIndex((c) => /\b(type|dr\/cr|cr\/dr|polarity|direction)\b/.test(c));
    const refCol = lower.findIndex((c) => /(ref|utr|chq|cheque|rrn|txn id|transaction id)/.test(c));
    if (dateCol >= 0 && (debitCol >= 0 || creditCol >= 0 || amtCol >= 0)) {
      headerIdx = i;
      cols = { dateCol, descCol, debitCol, creditCol, amtCol, typeCol, refCol };
      break;
    }
  }
  if (headerIdx < 0) return [];

  const out = [];
  for (let i = headerIdx + 1; i < rows.length; i++) {
    const r = rows[i];
    const dateRaw = r[cols.dateCol] || '';
    const dateParts = dateRaw.split(/\s+/);
    const dateMillis = parseFlexibleDate(dateRaw) || parseFlexibleDate(dateParts[0], dateParts.slice(1).join(' '));
    if (!dateMillis) continue;

    let amountPaise = 0;
    let type = 'EXPENSE';
    if (cols.debitCol >= 0 || cols.creditCol >= 0) {
      const dr = cols.debitCol >= 0 ? parseAmountToPaise(r[cols.debitCol]) : 0;
      const cr = cols.creditCol >= 0 ? parseAmountToPaise(r[cols.creditCol]) : 0;
      if (cr > 0 && dr === 0) { amountPaise = cr; type = 'INCOME'; }
      else if (dr > 0) { amountPaise = dr; type = 'EXPENSE'; }
    }
    if (amountPaise === 0 && cols.amtCol >= 0) {
      const rawAmt = r[cols.amtCol] || '';
      amountPaise = parseAmountToPaise(rawAmt);
      const tHint = (cols.typeCol >= 0 ? r[cols.typeCol] : '') + ' ' + rawAmt;
      if (/\b(cr\.?|credit|received|income|deposit)\b/i.test(tHint) || /^\s*\+/.test(rawAmt)) {
        type = 'INCOME';
      } else {
        type = 'EXPENSE';
      }
    }
    if (amountPaise <= 0) continue;

    const rawDesc = (cols.descCol >= 0 ? r[cols.descCol] : r.filter((_, idx) => idx !== cols.dateCol).join(' ')) || 'Statement entry';
    if (isSummaryOrMetaLine(rawDesc)) continue;
    const iciciInfo = extractIciciUpiNarration(rawDesc);
    const refRaw = cols.refCol >= 0 ? r[cols.refCol] : '';
    const ref = iciciInfo?.rrn || ((refRaw && refRaw.length >= 6) ? refRaw : extractReferenceId(rawDesc));
    const upiId = extractUpiId(rawDesc, refRaw);

    out.push({
      title: cleanMerchantTitle(rawDesc),
      amountPaise,
      type,
      dateMillis,
      referenceId: ref,
      upiId,
      rawLine: r.join(' | ')
    });
  }
  return out;
}

/* ---------------- Stage 2: Multi-Line Payment App Block Parser (GPay / PhonePe / Paytm) ---------------- */

function tryParseMultiLineBlocks(text) {
  const body = stripBeforeTransactionTable(text);
  const lines = body.split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
  const blockStartRe = /^((?:\d{1,2}\s*[A-Za-z]{3,9},?\s*\d{4})|(?:[A-Za-z]{3,9}\s+\d{1,2},?\s*\d{4})|(?:\d{1,2}[/-]\d{1,2}[/-]\d{2,4})|(?:\d{4}-\d{2}-\d{2}))(?:\s+(.*))?$/;
  const blocks = [];
  let current = null;

  for (const line of lines) {
    // Skip date range headers like "01 Nov 2026 - 30 Nov 2026"
    if (/\b\d{1,2}\s+[A-Za-z]{3,9},?\s+\d{4}\s*[-–to]+\s*\d{1,2}\s+[A-Za-z]{3,9},?\s+\d{4}\b/i.test(line)) continue;
    const m = line.match(blockStartRe);
    if (m && parseFlexibleDate(m[1])) {
      if (current) blocks.push(current);
      current = { dateStr: m[1], lines: m[2] ? [m[2]] : [] };
    } else if (current) {
      current.lines.push(line);
    }
  }
  if (current) blocks.push(current);
  if (blocks.length < 2) return [];

  const out = [];
  for (const b of blocks) {
    const joined = b.lines.join(' ');
    if (isSummaryOrMetaLine(joined)) continue;
    if (/\b(failed|declined|pending)\b/i.test(joined) && !/\b(success|completed|paid)\b/i.test(joined)) continue;

    const trailingDrCr = joined.match(/\b([\d,]+(?:\.\d{1,2})?)\s+(Dr|Cr|DEBIT|CREDIT)\.?(?:\s|$)/i);
    const amtMatch =
      trailingDrCr ||
      joined.match(/(?:₹|Rs\.?|INR)\s*([\d,]+(?:\.\d{1,2})?)/i) ||
      joined.match(/\b(?:DEBIT|CREDIT|DR|CR)\s*(?:₹|Rs\.?|INR)?\s*([\d,]+(?:\.\d{1,2})?)/i);
    if (!amtMatch) continue;
    const amountPaise = parseAmountToPaise(amtMatch[1]);
    if (amountPaise <= 0) continue;

    const timeMatch = joined.match(/\b(\d{1,2}:\d{2}(?::\d{2})?\s*(?:[AaPp][Mm])?)\b/);
    const dateMillis = parseFlexibleDate(b.dateStr, timeMatch ? timeMatch[1] : '');
    if (!dateMillis) continue;

    let isIncome = false;
    if (trailingDrCr) {
      isIncome = /^cr/i.test(trailingDrCr[2]);
    } else {
      isIncome = /\b(received from|credited|refund|cashback|credit\b|\bcr\.?\b)/i.test(joined) &&
                 !/\b(paid to|debited|sent to|debit\b|\bdr\.?\b)/i.test(joined);
    }
    const type = isIncome ? 'INCOME' : 'EXPENSE';

    const iciciInfo = extractIciciUpiNarration(joined);
    let title = '';
    if (iciciInfo?.merchant) {
      title = iciciInfo.merchant;
    } else {
      const payeeM = joined.match(/(?:Paid to|Received from|Sent to|Transfer to|Payment to)\s+(.+?)(?:\s+(?:UPI|UTR|Transaction|Txn|Ref|DEBIT|CREDIT|₹|Rs\.?|INR|\d{10})|$)/i);
      if (payeeM) title = payeeM[1];
      else {
        const beforeAmt = trailingDrCr ? joined.slice(0, trailingDrCr.index).trim() : '';
        title = beforeAmt || b.lines.find((l) =>
          !/^\d{1,2}:\d{2}/.test(l) &&
          !/^(UPI|UTR|Transaction|Txn|Ref|Paid by|Credited to)/i.test(l) &&
          !/^(?:₹|Rs\.?|INR)\s*[\d,]+/.test(l)
        ) || joined;
      }
    }

    const refId = iciciInfo?.rrn || extractReferenceId(joined);
    out.push({
      title: cleanMerchantTitle(title),
      amountPaise,
      type,
      dateMillis,
      referenceId: refId,
      upiId: extractUpiId(joined),
      rawLine: `${b.dateStr} ${joined}`.slice(0, 260)
    });
  }
  return out;
}

/* ---------------- Stage 3 & 4: Tabular Bank Rows & Universal UPI SMS Fallback ---------------- */

function parseLineFallback(text) {
  const lines = text.split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
  const out = [];
  const todayMs = Date.now();

  for (const line of lines) {
    if (line.length < 4 || isSummaryOrMetaLine(line)) continue;

    // Extract amount
    let amtMatch =
      line.match(/(?:₹|Rs\.?|INR)\s*([\d,]+(?:\.\d{1,2})?)/i) ||
      line.match(/\b([\d,]+(?:\.\d{1,2})?)\s*(?:DR|CR|DEBIT|CREDIT)\b/i) ||
      line.match(/\b(?:debited|credited|paid|spent|received)\s+(?:by|for|with|of)?\s*(?:₹|Rs\.?|INR)?\s*([\d,]+(?:\.\d{1,2})?)/i);
    if (!amtMatch) continue;
    const amountPaise = parseAmountToPaise(amtMatch[1]);
    if (amountPaise <= 0) continue;

    // Extract date
    const dateToken =
      line.match(/\b(\d{4}-\d{2}-\d{2})\b/) ||
      line.match(/\b(\d{1,2}[-/]\d{1,2}[-/]\d{2,4})\b/) ||
      line.match(/\b(\d{1,2}\s+[A-Za-z]{3,9},?\s+\d{2,4})\b/) ||
      line.match(/\b([A-Za-z]{3,9}\s+\d{1,2},?\s+\d{2,4})\b/);
    const timeToken = line.match(/\b(\d{1,2}:\d{2}(?::\d{2})?\s*(?:[AaPp][Mm])?)\b/);
    const dateMillis = dateToken
      ? (parseFlexibleDate(dateToken[1], timeToken ? timeToken[1] : '') || todayMs)
      : todayMs;

    const isIncome = /\b(credited|received|salary|refund|cashback|deposit|income|\bcr\b)\b/i.test(line) &&
                     !/\b(debited|paid|spent|purchase|withdrawn|debit|\bdr\b)\b/i.test(line);
    const type = isIncome ? 'INCOME' : 'EXPENSE';

    const ref = extractReferenceId(line);
    const upiId = extractUpiId(line);

    let title = line
      .replace(dateToken ? dateToken[0] : '', ' ')
      .replace(timeToken ? timeToken[0] : '', ' ')
      .replace(/(?:₹|Rs\.?|INR)\s*[\d,]+(?:\.\d{1,2})?/gi, ' ')
      .replace(/(?:UTR|UPI\s*Ref|Ref|Reference|RRN|Txn\s*ID)\s*[:#-]?\s*[A-Za-z0-9]+/gi, ' ')
      .replace(/\b(DR|CR|DEBIT|CREDIT|SUCCESS|COMPLETED|UPI|IMPS|NEFT|RTGS)\b/gi, ' ');

    out.push({
      title: cleanMerchantTitle(title),
      amountPaise,
      type,
      dateMillis,
      referenceId: ref,
      upiId,
      rawLine: line.slice(0, 260)
    });
  }
  return out;
}


const SUMMARY_META_RE = /\b(previous\s+balance|total\s+amount\s+due|minimum\s+amount\s+due|purchases\s+and\s+other\s+charges|payments\s+and\s+other\s+credits|total\s+credit\s+limit|available\s+credit\s+limit|total\s+cash\s+limit|cash\s+advances|statement\s+date|payment\s+due\s+date|statement\s+period|opening\s+balance|closing\s+balance|brought\s+forward|carried\s+forward|card\s+holder\s+name|credit\s+limit|available\s+limit|total\s+due|min\.?\s+due)\b/i;

function isSummaryOrMetaLine(text) {
  if (!text) return true;
  const t = String(text).trim();
  if (t.length < 3) return true;
  if (SUMMARY_META_RE.test(t)) return true;
  if (/^(?:view\s+last\s+statement|transaction\s+details|transaction\s+date\b|date\s+details\s+amount|sr\.?\s*no\b|page\s+\d+(?:\s+of\s+\d+)?$)/i.test(t)) return true;
  return false;
}

function stripBeforeTransactionTable(text) {
  const lines = String(text || '').split(/\r?\n/);
  for (let i = 0; i < Math.min(lines.length, 40); i++) {
    const l = lines[i].trim();
    if (/^(?:transaction\s+date|txn\s+date|date)\b.*\b(?:details|narration|description|particulars)\b.*\b(?:amount|debit|withdrawal)/i.test(l)) {
      return lines.slice(i + 1).join('\n');
    }
  }
  return text;
}

function extractIciciUpiNarration(raw) {
  const joined = String(raw || '').replace(/\r?\n/g, ' ').replace(/\s+/g, ' ').trim();
  // 1. Standard ICICI RuPay UPI CC format (including wrapped digits inside _UPI-<digits>-<merchant>)
  const m = joined.match(/UPI-(\d{10,16})-[A-Za-z0-9X_\s-]+?_UPI-\s*([\d\s]{8,20})-([^0-9\n][^|\n]*?)(?:\s+\d[\d,]*(?:\.\d{1,2})?\s+(?:Dr|Cr)\.?|\s+\d{10,16}\b|$)/i);
  if (m) {
    const rrn = m[1].trim();
    const merchant = m[3]
      .replace(/\b\d[\d,]*(?:\.\d{1,2})?\s*(?:Dr|Cr)\.?\b.*$/i, '')
      .replace(/\s+\d{1,4}\s+\d{10,16}\b.*$/, '')
      .replace(/\s+/g, ' ')
      .trim();
    if (merchant.length >= 2) {
      return { merchant, rrn };
    }
  }
  // 2. Page-break split ICICI UPI format: "UPI-214842391268-..._UPI-214842 80 Dr. 1 14736698995 391268-KONGU ME"
  const rrnHead = joined.match(/UPI-(\d{10,16})-/i);
  if (rrnHead) {
    const rrn = rrnHead[1];
    const tailM = joined.match(/(?:Dr|Cr)\.?\s+\d{1,5}\s+\d{9,16}\s+(\d{3,10})-([A-Za-z][A-Za-z0-9\s&'.]{1,40})$/i);
    if (tailM && rrn.endsWith(tailM[1])) {
      return { merchant: tailM[2].trim(), rrn };
    }
  }
  // Simpler fallback: _UPI-<digits with optional spaces>-<merchant>
  const m2 = joined.match(/_UPI-\s*([\d\s]{8,20})-([A-Za-z][A-Za-z0-9\s&'.]{1,40})/i);
  if (m2) {
    const rrn = m2[1].replace(/\s+/g, '');
    const merchant = m2[2]
      .replace(/\b\d[\d,]*(?:\.\d{1,2})?\s*(?:Dr|Cr)\.?\b.*$/i, '')
      .replace(/\s+/g, ' ')
      .trim();
    if (merchant.length >= 2) return { merchant, rrn };
  }
  return null;
}

function cleanMerchantTitle(raw) {
  const icici = extractIciciUpiNarration(raw);
  if (icici?.merchant) return icici.merchant.slice(0, 64);

  let s = String(raw || '')
    .replace(/\r?\n/g, ' ')
    // Strip leading date strings (e.g. "20 Dec 2026")
    .replace(/^\s*\d{1,2}\s+[A-Za-z]{3,9},?\s+\d{2,4}\s+/, '')
    // Strip currency/amount tokens (e.g. "₹35", "Rs. 145.50", "INR 500")
    .replace(/(?:₹|Rs\.?|INR)\s*[\d,]+(?:\.\d{1,2})?/gi, ' ')
    // Strip reference / UTR / RRN / Txn IDs
    .replace(/\b(?:Ref|UTR|RRN|Txn(?:\s*ID)?)\s*[:#-]?\s*[A-Za-z0-9]{4,}/gi, ' ')
    // Strip trailing amount + Dr./Cr. + reward points + 10-20 digit ref number
    .replace(/\b\d[\d,]*(?:\.\d{1,2})?\s*(?:Dr|Cr)\.?(?:\s+\d{1,5})?(?:\s+\d{10,20})?\s*$/i, '')
    .replace(/^[xX*]{3,}\d*\s*/, '')
    .replace(/\b(?:UPI|IMPS|NEFT|RTGS|POS|ECOM|ATM)[/\-\s]+/gi, '')
    // Normalize padded city suffixes like "PAZHAMUDIR               -KARUR"
    .replace(/\s+-\s*([A-Za-z]+)/g, ' - $1')
    .replace(/^[-–—.\s]+/, '')
    .replace(/[^\w\s&'.@/-]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
  if (!s) return 'Imported transaction';
  if (s.length > 64) s = s.slice(0, 64).trim();
  return s;
}

export function parseStatementText(rawText, fileName = '') {
  const sourceLabel = detectSourceLabel(rawText, fileName);
  let entries = tryParseDelimitedTable(rawText);
  if (entries.length === 0) entries = tryParseMultiLineBlocks(rawText);
  if (entries.length === 0) entries = parseLineFallback(rawText);
  return { sourceLabel, entries };
}

/* ---------------- Reconciler (Exact Android Parity) ---------------- */

function dayKey(ms) {
  const d = new Date(ms);
  return `${d.getFullYear()}-${d.getMonth()}-${d.getDate()}`;
}

export function reconcileStatementEntries(entries, store) {
  const existingTxs = store.data.transactions || [];
  const defaultWalletId = store.selectedWalletId !== 'all'
    ? Number(store.selectedWalletId)
    : (store.data.wallets[0]?.id || 1);

  // Build historical UPI ID -> categoryId and normalized title -> categoryId maps
  const upiCatMap = new Map();
  const titleCatMap = new Map();
  for (const tx of existingTxs) {
    const upi = extractUpiId(tx.note, tx.title);
    if (upi && !upiCatMap.has(`${tx.type}:${upi}`)) {
      upiCatMap.set(`${tx.type}:${upi}`, tx.categoryId);
    }
    const normTitle = (tx.title || '').toLowerCase().trim();
    if (normTitle.length >= 3 && !titleCatMap.has(`${tx.type}:${normTitle}`)) {
      titleCatMap.set(`${tx.type}:${normTitle}`, tx.categoryId);
    }
  }

  return entries.map((e, idx) => {
    const dk = dayKey(e.dateMillis);

    // 1. Exact Reference / UTR match
    const refMatch = e.referenceId
      ? existingTxs.find((t) =>
          (t.sourceOrderId && t.sourceOrderId.includes(e.referenceId)) ||
          (t.note && t.note.includes(e.referenceId))
        )
      : null;

    // 2. Same-day exact amount match
    const exactMatch = !refMatch
      ? existingTxs.find((t) =>
          dayKey(t.dateMillis) === dk &&
          t.type === e.type &&
          t.amountPaise === e.amountPaise
        )
      : null;

    // 3. Same-day ±₹10.00 near match
    let nearMatch = null;
    if (!refMatch && !exactMatch) {
      let bestDiff = Infinity;
      for (const t of existingTxs) {
        if (dayKey(t.dateMillis) !== dk || t.type !== e.type) continue;
        const diff = Math.abs(t.amountPaise - e.amountPaise);
        if (diff > 0 && diff <= NEAR_AMOUNT_TOLERANCE_PAISE && diff < bestDiff) {
          bestDiff = diff;
          nearMatch = t;
        }
      }
    }

    const matchedTx = refMatch || exactMatch || nearMatch || null;
    let matchStatus = 'NEW';
    let matchReason = '';
    if (refMatch) {
      matchStatus = 'DUPLICATE_REFERENCE';
      matchReason = `Ref ${e.referenceId} already in LedgeKit`;
    } else if (exactMatch) {
      matchStatus = 'POSSIBLE_DUPLICATE';
      matchReason = 'Same amount & date already in LedgeKit';
    } else if (nearMatch) {
      matchStatus = 'NEAR_MATCH';
      const diffRs = (Math.abs(nearMatch.amountPaise - e.amountPaise) / 100).toFixed(2).replace(/\.00$/, '');
      matchReason = `Same day within ±₹${diffRs} of "${nearMatch.title}"`;
    }

    // Auto-pick category from UPI history -> title history -> store heuristic
    const normTitle = (e.title || '').toLowerCase().trim();
    const categoryId =
      (e.upiId && upiCatMap.get(`${e.type}:${e.upiId}`)) ||
      titleCatMap.get(`${e.type}:${normTitle}`) ||
      store.guessCategoryId(e.title, e.type);

    const noteParts = [];
    if (e.referenceId) noteParts.push(`Ref: ${e.referenceId}`);
    if (e.upiId) noteParts.push(`UPI: ${e.upiId}`);

    return {
      id: `imp_${Date.now()}_${idx}_${Math.random().toString(36).slice(2, 6)}`,
      title: e.title,
      amountPaise: e.amountPaise,
      type: e.type,
      dateMillis: e.dateMillis,
      walletId: matchedTx?.walletId || defaultWalletId,
      categoryId,
      referenceId: e.referenceId || '',
      upiId: e.upiId || '',
      note: noteParts.join(' • '),
      rawLine: e.rawLine || '',
      matchStatus,
      matchReason,
      matchedTxId: matchedTx?.id || null,
      matchedTx: matchedTx || null,
      selected: matchStatus === 'NEW',
      splitParentId: null
    };
  });
}

/* ---------------- Bulk & In-Place Row Helpers ---------------- */

export function applyCategoryEdit(items, updatedItem, applyToSameUpiId = true) {
  const targetUpi = (updatedItem.upiId || '').trim().toLowerCase();
  let peerCount = 0;
  const next = items.map((item) => {
    if (item.id === updatedItem.id) return updatedItem;
    if (
      applyToSameUpiId &&
      targetUpi &&
      (item.upiId || '').trim().toLowerCase() === targetUpi &&
      item.type === updatedItem.type
    ) {
      const sameAmt = item.amountPaise === updatedItem.amountPaise;
      const nextTitle = sameAmt && updatedItem.title.trim() ? updatedItem.title.trim() : item.title;
      if (item.categoryId !== updatedItem.categoryId || item.title !== nextTitle) {
        peerCount++;
      }
      return { ...item, categoryId: updatedItem.categoryId, title: nextTitle };
    }
    return item;
  });
  return { items: next, peerCount };
}

export function splitStatementItem(items, targetId, parts) {
  const valid = parts.filter((p) => p.amountPaise > 0);
  if (valid.length < 2) return items;
  const out = [];
  for (const item of items) {
    if (item.id !== targetId) {
      out.push(item);
      continue;
    }
    valid.forEach((p, i) => {
      const extraTags = (p.tags || []).map((t) => (t.startsWith('#') ? t : `#${t}`)).join(' ');
      const note = [item.note, extraTags].filter(Boolean).join(' ').trim();
      out.push({
        ...item,
        id: `${item.id}_split_${i + 1}`,
        title: (p.title || item.title).trim(),
        amountPaise: p.amountPaise,
        categoryId: Number(p.categoryId || item.categoryId),
        note,
        referenceId: item.referenceId ? `${item.referenceId}-S${i + 1}` : '',
        matchStatus: 'NEW',
        matchReason: `Split ${i + 1}/${valid.length}`,
        matchedTx: null,
        matchedTxId: null,
        selected: true,
        splitParentId: item.id
      });
    });
  }
  return out;
}

export function applyTagsToItems(items, selectedIds, rawTags) {
  const cleanTags = rawTags
    .map((t) => t.trim().replace(/^#+/, '').replace(/\s+/g, '_'))
    .filter(Boolean)
    .map((t) => `#${t}`);
  if (!cleanTags.length) return items;
  const idSet = new Set(selectedIds);
  return items.map((item) => {
    if (!idSet.has(item.id)) return item;
    let note = item.note || '';
    for (const tag of cleanTags) {
      if (!new RegExp(`(?:^|\\s)${tag.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}(?:\\s|$)`, 'i').test(note)) {
        note = `${note} ${tag}`.trim();
      }
    }
    return { ...item, note };
  });
}
