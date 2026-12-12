package com.ledgekit.app.ui.screens

import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.app.Dialog
import android.content.Context
import android.graphics.Bitmap
import android.os.Message
import android.view.ViewGroup
import android.widget.Toast
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.WebResourceRequest
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.ledgekit.app.accessibility.SwiggyCaptureController
import com.ledgekit.app.data.AppLogger
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.OrderVaultStore
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.data.VaultMergeResult
import com.ledgekit.app.data.VaultOrder
import com.ledgekit.app.data.VaultPlatform
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.formatDateWithYear
import com.ledgekit.app.ui.components.formatShortDate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.*

private enum class VaultSortMode(val label: String) {
    DATE_DESC("Date: Newest"),
    DATE_ASC("Date: Oldest"),
    AMOUNT_DESC("Amount: High"),
    AMOUNT_ASC("Amount: Low")
}

private const val MOBILE_CHROME_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
private const val DESKTOP_CHROME_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

/** Hosts allowed to feed the OrderVault JS bridge. Everything else is dropped. */
private val TRUSTED_VAULT_HOSTS = listOf(
    "swiggy.com", "zomato.com", "zeptonow.com", "zepto.com", "zepto.co.in", "blinkit.com",
    "instamart.in", "instamart.com", "flipkart.com", "amazon.in", "amazon.com"
)

private fun isTrustedVaultOrigin(url: String): Boolean {
    val parsed = runCatching { android.net.Uri.parse(url) }.getOrNull() ?: return false
    if (!"https".equals(parsed.scheme, ignoreCase = true)) return false
    val host = parsed.host?.lowercase() ?: return false
    return TRUSTED_VAULT_HOSTS.any { trusted -> host == trusted || host.endsWith(".$trusted") }
}

private fun shouldUseDesktopUa(platform: VaultPlatform): Boolean =
    platform == VaultPlatform.ZOMATO || platform == VaultPlatform.SWIGGY

private fun initialVaultUrl(platform: VaultPlatform): String {
    return when (platform) {
        VaultPlatform.ZOMATO -> "https://www.zomato.com/"
        VaultPlatform.SWIGGY -> {
            val cookies = runCatching {
                CookieManager.getInstance().getCookie("https://www.swiggy.com").orEmpty()
            }.getOrDefault("")
            if (cookies.contains("_is_logged_in=1") || cookies.contains("user_id=")) {
                "https://www.swiggy.com/my-account"
            } else {
                "https://www.swiggy.com/"
            }
        }
        else -> platform.ordersUrl
    }
}

private const val INTERCEPTOR_JS = """
(function() {
  if (window.__orderVaultHooked) return;
  window.__orderVaultHooked = true;
  const urlRe = /order|history|dapi|mapi|instamart|dash|webroutes|checkout|layout|consumer|account|graphql|bff/i;
  const resolveUrl = raw => {
    try { return new URL(raw, location.href).href; } catch (e) { return String(raw || ''); }
  };
  const recordOrderUrl = absUrl => {
    if (/(\/order\/all|\/dash\/|\/instamart\/|order_type=|\/orders?(?:\?|$|\/)|order\/history)/i.test(absUrl)) {
      window.__ovOrderApiUrls = window.__ovOrderApiUrls || [];
      if (!window.__ovOrderApiUrls.includes(absUrl)) window.__ovOrderApiUrls.push(absUrl);
    }
  };
  const toHeaderObj = h => {
    const out = {};
    if (!h) return out;
    try {
      if (typeof h.forEach === 'function') {
        h.forEach((v, k) => { out[k] = v; });
      } else if (Array.isArray(h)) {
        h.forEach(pair => { if (pair && pair.length >= 2) out[pair[0]] = pair[1]; });
      } else if (typeof h === 'object') {
        Object.keys(h).forEach(k => { out[k] = h[k]; });
      }
    } catch (e) {}
    return out;
  };
  const recordAuthReq = (url, method, headersObj) => {
    try {
      if (/bff-gateway\.zepto\.com\/api\/v\d+\/order/i.test(url)) {
        window.__ovZeptoReq = { url, method: method || 'GET', headers: headersObj || {} };
      } else if (/blinkit\.com\/v1\/layout\/order_history/i.test(url)) {
        window.__ovBlinkitReq = { url, method: method || 'POST', headers: headersObj || {} };
      } else if (/instamart\.(in|com)\/api\/instamart\//i.test(url)) {
        if (!window.__ovInstamartReq || /\/orders/i.test(url)) {
          window.__ovInstamartReq = { url, method: method || 'GET', headers: headersObj || {} };
        }
      }
    } catch (e) {}
  };
  const origFetch = window.fetch;
  window.fetch = async function(...args) {
    try {
      const req = args[0];
      const init = args[1] || {};
      const rawUrl = typeof req === 'string' ? req : (req && req.url) || '';
      const absUrl = resolveUrl(rawUrl);
      const reqHeaders = toHeaderObj(init.headers || (req && req.headers));
      const reqMethod = init.method || (req && req.method) || 'GET';
      recordAuthReq(absUrl, reqMethod, reqHeaders);
    } catch (e) {}
    const resp = await origFetch.apply(this, args);
    try {
      const rawUrl = typeof args[0] === 'string' ? args[0] : (args[0] && args[0].url) || '';
      const url = resolveUrl(rawUrl);
      recordOrderUrl(url);
      if (urlRe.test(url)) {
        const clone = resp.clone();
        clone.text().then(txt => {
          if (txt && txt.length > 40 && window.OrderVaultBridge) {
            window.OrderVaultBridge.onApiResponse(url, txt);
          }
        }).catch(() => {});
      }
    } catch (e) {}
    return resp;
  };
  const origOpen = XMLHttpRequest.prototype.open;
  const origSetHeader = XMLHttpRequest.prototype.setRequestHeader;
  const origSend = XMLHttpRequest.prototype.send;
  XMLHttpRequest.prototype.open = function(method, url) {
    this.__ovMethod = method || 'GET';
    this.__ovUrl = resolveUrl(url);
    this.__ovHeaders = {};
    return origOpen.apply(this, arguments);
  };
  XMLHttpRequest.prototype.setRequestHeader = function(k, v) {
    try {
      this.__ovHeaders = this.__ovHeaders || {};
      this.__ovHeaders[k] = v;
    } catch (e) {}
    return origSetHeader.apply(this, arguments);
  };
  XMLHttpRequest.prototype.send = function() {
    try {
      if (this.__ovUrl) recordAuthReq(this.__ovUrl, this.__ovMethod, this.__ovHeaders);
    } catch (e) {}
    this.addEventListener('load', function() {
      try {
        const url = this.__ovUrl || '';
        recordOrderUrl(url);
        if (urlRe.test(url) && this.responseText && window.OrderVaultBridge) {
          window.OrderVaultBridge.onApiResponse(url, this.responseText);
        }
      } catch (e) {}
    });
    return origSend.apply(this, arguments);
  };
})();
"""

private fun buildFetchAllJs(platform: VaultPlatform): String = """
(async function() {
  window.__ovStop = false;
  const sleep = ms => new Promise(r => setTimeout(r, ms));
  const report = msg => {
    if (window.OrderVaultBridge) window.OrderVaultBridge.onSyncStatus(msg);
  };
  const sendBody = (url, txt) => {
    if (txt && txt.length > 40 && window.OrderVaultBridge) {
      window.OrderVaultBridge.onApiResponse(url, txt);
    }
  };
  const host = (location.hostname || '').toLowerCase();
  let apiSucceeded = false;

  function isInstamartOrderObj(o) {
    if (!o || typeof o !== 'object') return false;
    const sig = [
      o.order_type, o.orderType, o.order_sub_type, o.orderSubType,
      o.business_line, o.businessLine, o.order_business_line, o.vertical, o.service_line
    ].filter(Boolean).join(' ').toLowerCase();
    if (/instamart|\bdash\b|grocery|quick_commerce/i.test(sig)) return true;
    if (o.order_job_id || o.dash_order_id) return true;
    if (o.store_info && typeof o.store_info === 'object' && Object.keys(o.store_info).length > 0) return true;
    if (o.storeInfo && typeof o.storeInfo === 'object' && Object.keys(o.storeInfo).length > 0) return true;
    const sn = String(o.store_name || o.storeName || o.restaurant_name || o.restaurantName || '').toLowerCase();
    return sn.includes('instamart');
  }

  async function paginateSwiggyEndpoint(baseUrl, label, markApiSucceeded = true) {
    let cursor = '';
    let cursorParam = 'order_id';
    let page = 1;
    let totalOrders = 0;
    let hasInstamartOrders = false;
    const seenCursors = new Set();
    const headers = {
      'Accept': 'application/json, text/plain, */*',
      '__fetch_req__': 'true'
    };
    while (!window.__ovStop && page <= 120) {
      const sep = baseUrl.includes('?') ? '&' : '?';
      const url = cursor
        ? baseUrl + sep + cursorParam + '=' + encodeURIComponent(cursor)
        : baseUrl;
      const resp = await fetch(url, { credentials: 'include', headers });
      if (!resp.ok) break;
      const txt = await resp.text();
      const tagUrl = /instamart/i.test(label)
        ? url + (url.includes('?') ? '&' : '?') + 'ov=instamart'
        : url;
      sendBody(tagUrl, txt);
      let data = null;
      try { data = JSON.parse(txt); } catch (e) { break; }
      if (data && typeof data.statusCode === 'number' && data.statusCode !== 0 && data.statusCode !== 200) {
        break;
      }
      const root = (data && data.data) ? data.data : data;
      const orders = Array.isArray(root && root.orders) ? root.orders
        : Array.isArray(root && root.order_details) ? root.order_details
        : Array.isArray(root && root.dash_orders) ? root.dash_orders
        : Array.isArray(root && root.order_list) ? root.order_list
        : Array.isArray(root && root.items) ? root.items
        : [];
      if (!orders.length) break;
      totalOrders += orders.length;
      if (orders.some(isInstamartOrderObj)) hasInstamartOrders = true;
      if (markApiSucceeded || hasInstamartOrders) apiSucceeded = true;
      report(label + ': page ' + page + ' (' + totalOrders + ' orders)');

      let nextCursor = '';
      if (root && (root.next_page_token || root.nextPageToken)) {
        nextCursor = String(root.next_page_token || root.nextPageToken);
        cursorParam = root.next_page_token ? 'next_page_token' : 'nextPageToken';
      } else if (root && (root.next_cursor || root.cursor)) {
        nextCursor = String(root.next_cursor || root.cursor);
        cursorParam = root.next_cursor ? 'next_cursor' : 'cursor';
      } else if (root && root.last_order_id) {
        nextCursor = String(root.last_order_id);
        cursorParam = 'order_id';
      } else {
        const lastObj = orders[orders.length - 1] || {};
        nextCursor = String(
          lastObj.order_id || lastObj.orderId || lastObj.order_job_id ||
          lastObj.job_id || (lastObj.order_details && lastObj.order_details.order_id) ||
          lastObj.id || ''
        );
        cursorParam = 'order_id';
      }
      if (!nextCursor || seenCursors.has(nextCursor)) break;
      seenCursors.add(nextCursor);
      cursor = nextCursor;
      page++;
      await sleep(550);
    }
    return { ok: totalOrders > 0, hasInstamart: hasInstamartOrders };
  }

  try {
    if (host.includes('instamart.in') || host.includes('instamart.com')) {
      report('Fetching Instamart orders...');
      const imReq = window.__ovInstamartReq;
      const imHeaders = Object.assign({
        'Accept': 'application/json, text/plain, */*',
        '__fetch_req__': 'true'
      }, (imReq && imReq.headers) ? imReq.headers : {});
      const origin = location.origin || 'https://instamart.in';
      const nowMs = Date.now();
      const extractImOrders = data => {
        if (!data || typeof data !== 'object') return [];
        const root = (data.data && typeof data.data === 'object') ? data.data : data;
        for (const k of ['orders', 'order_details', 'dash_orders', 'order_list', 'items', 'results']) {
          if (Array.isArray(root[k])) return root[k];
        }
        if (Array.isArray(root)) return root;
        return [];
      };
      const bulkUrl = origin + '/api/instamart/orders?order_type=DASH&count=10000&from_time=' + nowMs;
      let gotBulk = false;
      let lastStatus = '';
      try {
        const resp = await fetch(bulkUrl, { credentials: 'include', headers: imHeaders });
        lastStatus = 'HTTP ' + resp.status;
        if (resp.ok) {
          const txt = await resp.text();
          sendBody(bulkUrl + '&ov=instamart', txt);
          const data = JSON.parse(txt);
          const orders = extractImOrders(data);
          if (orders.length > 0) {
            gotBulk = true;
            apiSucceeded = true;
            report('Instamart: captured ' + orders.length + ' orders');
          } else {
            lastStatus = 'HTTP 200 (0 orders, keys: ' + Object.keys((data && data.data) || data || {}).slice(0, 4).join(',') + ')';
          }
        }
      } catch (e) {
        lastStatus = 'Err: ' + (e && e.message ? e.message : 'fetch failed');
      }

      if (!gotBulk && !window.__ovStop) {
        let fromTime = nowMs;
        let total = 0;
        const seenTimes = new Set();
        for (let page = 1; page <= 100 && !window.__ovStop; page++) {
          const url = origin + '/api/instamart/orders?order_type=DASH&count=10&from_time=' + fromTime;
          let resp = null;
          try {
            resp = await fetch(url, { credentials: 'include', headers: imHeaders });
          } catch (e) {
            lastStatus = 'Err: ' + (e && e.message ? e.message : 'fetch failed');
            break;
          }
          lastStatus = 'HTTP ' + resp.status;
          if (!resp.ok) {
            report('Instamart API failed (' + lastStatus + ') - try opening Orders page first');
            break;
          }
          const txt = await resp.text();
          sendBody(url + '&ov=instamart', txt);
          let data = null;
          try { data = JSON.parse(txt); } catch (e) { break; }
          const orders = extractImOrders(data);
          if (!orders.length) {
            if (page === 1) report('Instamart API: ' + lastStatus + ' (0 orders)');
            break;
          }
          total += orders.length;
          apiSucceeded = true;
          report('Instamart: page ' + page + ' (' + total + ' orders)');
          const last = orders[orders.length - 1] || {};
          const rawTs = last.ordered_time_in_seconds || last.order_time || last.created_at || last.placed_at || last.timestamp;
          let nextTime = 0;
          if (typeof rawTs === 'number') nextTime = rawTs > 1e12 ? rawTs - 1 : rawTs * 1000 - 1;
          else if (typeof rawTs === 'string') {
            const parsed = Date.parse(rawTs);
            if (!isNaN(parsed)) nextTime = parsed - 1;
          }
          if (!nextTime || nextTime >= fromTime || seenTimes.has(nextTime)) break;
          seenTimes.add(nextTime);
          fromTime = nextTime;
          await sleep(450);
        }
      }
      if (!apiSucceeded && lastStatus) {
        report('Instamart API failed (' + lastStatus + ') • scrolling page...');
      }
    } else if (host.includes('swiggy.com')) {
      report('Fetching Swiggy Food orders...');
      const foodRes = await paginateSwiggyEndpoint('https://www.swiggy.com/dapi/order/all', 'Swiggy Food', true);
      if (!foodRes.ok && !window.__ovStop) {
        await paginateSwiggyEndpoint('https://www.swiggy.com/mapi/order/all', 'Swiggy Food', true);
      }
    } else if (host.includes('zomato.com')) {
      report('Fetching Zomato history...');
      const headers = {
        'Accept': 'application/json, text/plain, */*',
        'x-requested-with': 'XMLHttpRequest'
      };
      let page = 1;
      let totalFound = 0;
      while (!window.__ovStop && page <= 120) {
        const url = 'https://www.zomato.com/webroutes/user/orders?page=' + page;
        const resp = await fetch(url, { credentials: 'include', headers });
        if (!resp.ok) {
          report('Zomato API status ' + resp.status + ' (make sure you are logged in)');
          break;
        }
        const txt = await resp.text();
        sendBody(url, txt);
        let data = null;
        try { data = JSON.parse(txt); } catch (e) { break; }
        const orderMap = (data && data.entities && data.entities.ORDER) ? data.entities.ORDER : {};
        const orderKeys = Object.keys(orderMap);
        if (!orderKeys.length) {
          if (page === 1) {
            // Try fallback Zomato user orders endpoint
            const fbUrl = 'https://www.zomato.com/webroutes/getPage?page_url=/users/orders';
            const fbResp = await fetch(fbUrl, { credentials: 'include', headers });
            if (fbResp.ok) {
              const fbTxt = await fbResp.text();
              sendBody(fbUrl, fbTxt);
            }
          }
          break;
        }
        apiSucceeded = true;
        totalFound += orderKeys.length;
        report('Zomato: page ' + page + ' (' + totalFound + ' orders found)');
        const sections = data && data.sections && data.sections.SECTION_USER_ORDER_HISTORY;
        const totalPages = sections && sections.totalPages ? Number(sections.totalPages) : 0;
        if (sections && sections.hasMore === false) break;
        if (totalPages > 0 && page >= totalPages) break;
        page++;
        await sleep(650);
      }
      // If direct API pagination didn't advance past page 1, drive Zomato's on-page ">" pagination button
      if (!apiSucceeded && !window.__ovStop) {
        report('Zomato: auto-clicking Next (>) through all pages...');
        const getShowingText = () => {
          const m = (document.body.innerText || '').match(/Showing\s+\d+\s*-\s*\d+\s+of\s+\d+/i);
          return m ? m[0] : '';
        };
        const findNextBtn = () => {
          // 1. Find the pagination container near "Showing X-Y of Z"
          const allEls = Array.from(document.querySelectorAll('a, button, div, span'));
          for (const el of allEls) {
            const t = (el.innerText || '').trim();
            const aria = (el.getAttribute('aria-label') || '').toLowerCase();
            if (t === '>' || t === '›' || aria.includes('next')) {
              const r = el.getBoundingClientRect();
              if (r.width >= 20 && r.width <= 80 && r.height >= 20 && r.height <= 80) {
                return el;
              }
            }
          }
          // 2. Fallback: find the circular SVG arrow button right after page numbers (1, 2, 3, 4, 5)
          const pageOne = allEls.find(el => (el.innerText || '').trim() === '1' && el.getBoundingClientRect().width >= 24 && el.getBoundingClientRect().width <= 60);
          if (pageOne && pageOne.parentElement) {
            const siblings = Array.from(pageOne.parentElement.children);
            const last = siblings[siblings.length - 1];
            if (last && last !== pageOne) return last;
          }
          return null;
        };

        let lastShowing = getShowingText();
        for (let p = 2; p <= 80 && !window.__ovStop; p++) {
          window.scrollTo(0, document.body.scrollHeight);
          await sleep(300);
          const nextBtn = findNextBtn();
          if (!nextBtn) {
            report('Zomato: reached last page (' + (lastShowing || ('page ' + (p - 1))) + ')');
            break;
          }
          nextBtn.click();
          apiSucceeded = true;
          // Wait up to 4.5s for "Showing X-Y of Z" to update
          let changed = false;
          for (let w = 0; w < 15 && !window.__ovStop; w++) {
            await sleep(300);
            const cur = getShowingText();
            if (cur && cur !== lastShowing) {
              lastShowing = cur;
              changed = true;
              report('Zomato: ' + cur);
              break;
            }
          }
          if (!changed) {
            report('Zomato: finished at ' + (lastShowing || ('page ' + (p - 1))));
            break;
          }
          await sleep(500);
        }
      }
    } else if (host.includes('zeptonow.com') || host.includes('zepto.com') || host.includes('zepto.co.in')) {
      report('Fetching Zepto orders...');
      try {
        const nextData = document.getElementById('__NEXT_DATA__');
        if (nextData && nextData.textContent && nextData.textContent.length > 40) {
          sendBody(location.href, nextData.textContent);
        }
      } catch (e) {}
      const zReq = window.__ovZeptoReq;
      const zBaseUrl = (zReq && zReq.url) ? zReq.url : 'https://bff-gateway.zepto.com/api/v2/order/';
      const zHeaders = Object.assign({
        'accept': 'application/json, text/plain, */*',
        'app_sub_platform': 'WEB',
        'auth_from_cookie': 'true',
        'auth_revamp_flow': 'v2',
        'platform': 'WEB',
        'tenant': 'ZEPTO'
      }, (zReq && zReq.headers) ? zReq.headers : {});
      let zeptoApiGotOrders = false;
      try {
        const resp = await fetch(zBaseUrl, { credentials: 'include', headers: zHeaders });
        if (resp.ok) {
          const txt = await resp.text();
          if (txt && txt.length > 40) {
            sendBody(zBaseUrl, txt);
            zeptoApiGotOrders = true;
            report('Zepto: captured API orders, loading older pages...');
          }
        }
      } catch (e) {}
      window.__ovZeptoApiOk = zeptoApiGotOrders || Boolean(window.__ovZeptoReq);
      // Let auto-scroll & Load More run so Zepto's own JS signs subsequent pages for INTERCEPTOR_JS
    } else if (host.includes('blinkit.com')) {
      report('Fetching Blinkit orders...');
      const bReq = window.__ovBlinkitReq;
      if (bReq && bReq.url) {
        try {
          let nextUrl = bReq.url;
          const seenBlinkit = new Set();
          for (let page = 1; page <= 40 && nextUrl && !seenBlinkit.has(nextUrl) && !window.__ovStop; page++) {
            seenBlinkit.add(nextUrl);
            const resp = await fetch(nextUrl, {
              method: 'POST',
              credentials: 'include',
              headers: bReq.headers || { 'accept': '*/*', 'content-type': 'application/json' }
            });
            if (!resp.ok) break;
            const txt = await resp.text();
            sendBody(nextUrl, txt);
            report('Blinkit: page ' + page);
            let data = null;
            try { data = JSON.parse(txt); } catch (e) { break; }
            const pag = (data && data.response && data.response.pagination) || (data && data.pagination) || null;
            const nUrl = pag && (pag.next_url || pag.nextUrl);
            if (!nUrl) break;
            nextUrl = nUrl.startsWith('http') ? nUrl : (location.origin + (nUrl.startsWith('/') ? '' : '/') + nUrl);
            apiSucceeded = true;
            await sleep(500);
          }
        } catch (e) {}
      }
    }
  } catch (e) {
    report('Switching to auto-scroll...');
  }

  if (!apiSucceeded && !window.__ovStop) {
    report('Loading older ${platform.label} orders...');
    let idleRounds = 0;
    let lastHeight = 0;
    for (let step = 1; step <= 80 && !window.__ovStop; step++) {
      const btns = Array.from(document.querySelectorAll('button, a, div[role="button"]'));
      let clicked = false;
      for (const b of btns) {
        const t = (b.innerText || '').trim().toLowerCase();
        if (/^(load more|show more|show more orders|view more|see more|more orders|older orders|load more orders)$/.test(t)) {
          b.click();
          clicked = true;
          break;
        }
      }
      window.scrollTo(0, document.body.scrollHeight);
      await sleep(1200);
      const newHeight = document.body.scrollHeight;
      if (newHeight === lastHeight && !clicked) {
        idleRounds++;
        if (idleRounds >= 3) break;
      } else {
        idleRounds = 0;
        lastHeight = newHeight;
      }
      report('${platform.label}: loading more (step ' + step + ')');
    }
  }

  // DOM card fallback for Blinkit, Zepto & Instamart (only when API pagination did not succeed)
  const skipZeptoDom = (host.includes('zepto.com') || host.includes('zeptonow.com') || host.includes('zepto.co.in')) && Boolean(window.__ovZeptoApiOk);
  if (!apiSucceeded && !skipZeptoDom && (host.includes('blinkit.com') || host.includes('zeptonow.com') || host.includes('zepto.com') || host.includes('zepto.co.in') || host.includes('instamart.in') || host.includes('instamart.com') || (host.includes('swiggy.com') && ('${platform.name}' === 'INSTAMART' || (location.pathname || '').toLowerCase().includes('instamart')))) && !window.__ovStop) {
    try {
      const rawCards = Array.from(document.querySelectorAll('div, li, article, section, a, button'))
        .filter(el => {
          const t = (el.innerText || '').trim();
          return t.length >= 15 && t.length <= 800 && /(?:₹|Rs\.?)\s*[\d,]+/i.test(t) && /delivered|order|cancelled|canceled|failed|placed|items|arrived|refunded|completed|today|yesterday/i.test(t);
        });
      const cards = rawCards.filter(el => !rawCards.some(other => other !== el && el.contains(other)));
      const seen = new Set();
      const domOrders = [];
      const extractDateStr = s => {
        const m = s.match(/(\d{1,2}(?:st|nd|rd|th)?\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*(?:[,'\s]+(?:20\d{2}|'\d{2})(?!:))?(?:[,\s]+(?:at\s+)?\d{1,2}:\d{2}\s*(?:AM|PM|am|pm)?)?)/i)
          || s.match(/((?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+\d{1,2}(?:st|nd|rd|th)?(?:,\s*\d{4})?(?:[,\s]+(?:at\s+)?\d{1,2}:\d{2}\s*(?:AM|PM|am|pm)?)?)/i)
          || s.match(/((?:today|yesterday)(?:[,\s]+(?:at\s+)?\d{1,2}:\d{2}\s*(?:AM|PM|am|pm)?)?)/i)
          || s.match(/(\d{1,2}[\/\-]\d{1,2}[\/\-]20\d{2}(?:[,\s]+\d{1,2}:\d{2}(?:\s*(?:AM|PM|am|pm))?)?)/i)
          || s.match(/(20\d{2}-\d{2}-\d{2}(?:[T\s]\d{2}:\d{2}(?::\d{2})?)?)/i);
        return m ? m[1] : '';
      };
      for (const c of cards) {
        const txt = (c.innerText || '').replace(/\s+/g, ' ').trim();
        const parentTxt = (c.parentElement && c.parentElement.innerText ? c.parentElement.innerText : '').replace(/\s+/g, ' ').trim();
        const statusTxt = parentTxt.length <= 850 ? parentTxt : txt;
        const isFailed = /(cancel+ed|payment\s*(has\s*)?(failed|unsuccessful|pending|declined|aborted)|order\s*(failed|rejected|cancel+ed)|failed|rejected|refunded|aborted|declined|not\s*delivered|undelivered|unsuccessful)/i.test(statusTxt);
        const amtMatch = txt.match(/(?:₹|Rs\.?)\s*([\d,]+(?:\.\d{1,2})?)/i);
        if (!amtMatch) continue;
        const amt = parseFloat(amtMatch[1].replace(/,/g, ''));
        if (!amt || amt <= 0) continue;
        const dateStr = extractDateStr(txt) || (parentTxt.length <= 850 ? extractDateStr(parentTxt) : '');
        const key = amt + '|' + dateStr + '|' + txt.slice(0, 32);
        if (seen.has(key)) continue;
        seen.add(key);
        const isZeptoHost = host.includes('zeptonow.com') || host.includes('zepto.com') || host.includes('zepto.co.in');
        const cleanedDish = txt
          .replace(/(?:arrived|delivered)\s+in\s+\d+\s+(?:min|mins|minute|minutes|hr|hrs|hour|hours)/gi, '')
          .replace(/(?:₹|Rs\.?)\s*[\d,]+(?:\.\d{1,2})?/gi, '')
          .replace(dateStr || '', '')
          .replace(/[•|]+/g, ' ')
          .replace(/\s+/g, ' ')
          .trim();
        domOrders.push({
          dom_order_id: 'DOM_' + Math.abs(key.split('').reduce((a, b) => ((a << 5) - a + b.charCodeAt(0)) | 0, 0)),
          amount: amt,
          order_date: dateStr,
          restaurant_name: host.includes('blinkit.com') ? 'Blinkit' : (isZeptoHost ? 'Zepto' : 'Swiggy Instamart'),
          dishString: cleanedDish.slice(0, 140),
          order_status: isFailed ? 'Cancelled/Failed' : 'Delivered'
        });
      }
      if (domOrders.length > 0) {
        sendBody(location.href, JSON.stringify({ orders: domOrders }));
        report('${platform.label}: captured ' + domOrders.length + ' orders from page');
      }
    } catch (e) {}
  }

  if (window.OrderVaultBridge) {
    window.OrderVaultBridge.onSyncFinished(window.__ovStop ? 'Stopped' : 'Sync complete');
  }
})();
"""

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderVaultScreen(
    wallets: List<WalletEntity> = emptyList(),
    categories: List<CategoryEntity> = emptyList(),
    existingTransactions: List<TransactionEntity> = emptyList(),
    defaultWalletId: Long? = null,
    onBack: () -> Unit,
    onDownloadCsv: (String) -> Unit,
    onDownloadJson: (String) -> Unit,
    onImportToLedger: (List<VaultOrder>, Long?, Long?, Boolean) -> Unit,
    onRepairSyncedData: () -> Unit = {},
    onRemoveAllSyncedData: () -> Unit = {},
    onMergeOrderIntoTx: (VaultOrder, TransactionEntity, (String) -> Unit) -> Unit = { _, _, _ -> },
    onMergeOrdersIntoTx: (List<VaultOrder>, TransactionEntity, (String) -> Unit) -> Unit = { vos, tx, onDone ->
        vos.firstOrNull()?.let { onMergeOrderIntoTx(it, tx, onDone) }
    },
    onAutoReconcileOldRecords: (List<VaultOrder>, (Int, Int) -> Unit) -> Unit = { _, _ -> },
    onPurgeFailedOrderIds: (Set<String>) -> Unit = {}
) {
    val context = LocalContext.current
    var selectedPlatformName by rememberSaveable { mutableStateOf(VaultPlatform.ZOMATO.name) }
    val selectedPlatform = remember(selectedPlatformName) {
        VaultPlatform.entries.firstOrNull { it.name == selectedPlatformName } ?: VaultPlatform.ZOMATO
    }
    var subTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Capture, 1 = Analyze
    // Orders now come from Room via a cold Flow (P0-3). Replace any direct
    // mutations of `orders` with writes through OrderVaultStore; the Flow
    // emits the new list automatically.
    val orders by OrderVaultStore.observeOrders(context)
        .collectAsState(initial = emptyList())
    var sessionCapturedNew by remember { mutableIntStateOf(0) }
    var isFetchingAll by remember { mutableStateOf(false) }
    var autoSyncEnabled by remember { mutableStateOf(OrderVaultStore.isAutoSyncEnabled(context)) }
    var syncedIds by remember { mutableStateOf(OrderVaultStore.getSyncedOrderIds(context)) }
    val expenseCategories = remember(categories) { categories.filter { !it.isIncome } }
    var syncWalletId by remember(wallets, defaultWalletId) {
        val validIds = wallets.map { it.id }.toSet()
        val stored = OrderVaultStore.getSyncWalletId(context)?.takeIf { it in validIds }
        mutableStateOf(
            stored
                ?: defaultWalletId?.takeIf { it in validIds }
                ?: wallets.firstOrNull()?.id
        )
    }
    var syncCategoryId by remember(expenseCategories) {
        val validCatIds = expenseCategories.map { it.id }.toSet()
        val stored = OrderVaultStore.getSyncCategoryId(context)?.takeIf { it in validCatIds }
        mutableStateOf(
            stored
                ?: expenseCategories.firstOrNull { it.name.equals("Food", ignoreCase = true) }?.id
                ?: expenseCategories.firstOrNull()?.id
        )
    }
    LaunchedEffect(wallets, expenseCategories, existingTransactions) {
        syncedIds = OrderVaultStore.getSyncedOrderIds(context)
        val validWalletIds = wallets.map { it.id }.toSet()
        if (syncWalletId !in validWalletIds) {
            syncWalletId = OrderVaultStore.getSyncWalletId(context)?.takeIf { it in validWalletIds }
                ?: defaultWalletId?.takeIf { it in validWalletIds }
                ?: wallets.firstOrNull()?.id
        }
        val validCatIds = expenseCategories.map { it.id }.toSet()
        if (syncCategoryId !in validCatIds) {
            syncCategoryId = OrderVaultStore.getSyncCategoryId(context)?.takeIf { it in validCatIds }
                ?: expenseCategories.firstOrNull { it.name.equals("Food", ignoreCase = true) }?.id
                ?: expenseCategories.firstOrNull()?.id
        }
    }
    var smartCategoryEnabled by remember { mutableStateOf(OrderVaultStore.isSmartCategoryEnabled(context)) }
    var syncStartDateMillis by remember { mutableLongStateOf(OrderVaultStore.getSyncStartDateMillis(context)) }
    var includeAllOlder by remember { mutableStateOf(OrderVaultStore.isIncludeAllOlder(context)) }
    var showSyncControlsDialog by remember { mutableStateOf(false) }
    var showConfirmRemoveSynced by remember { mutableStateOf(false) }
    var showConfirmClearVault by remember { mutableStateOf(false) }
    var showConfirmRepairSynced by remember { mutableStateOf(false) }
    val vaultScope = rememberCoroutineScope()
    var selectedOrderIds by remember { mutableStateOf(setOf<String>()) }

    val startDateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.US) }
    fun isOrderInSyncRange(o: VaultOrder): Boolean = o.hasValidDate && (includeAllOlder || o.dateMillis >= syncStartDateMillis)
    val ledgerSourceIdSet = remember(existingTransactions) {
        existingTransactions.flatMap { OrderVaultStore.parseSourceOrderIds(it.sourceOrderId) }.toSet()
    }
    val ledgerMatcher = remember(existingTransactions) { OrderVaultStore.LedgerMatcher(existingTransactions) }
    fun isOrderMissingFromLedger(o: VaultOrder): Boolean {
        val canonId = OrderVaultStore.canonicalOrderId(o.id)
        if (canonId.isNotBlank() && canonId in ledgerSourceIdSet) return false
        return !ledgerMatcher.existsInLedger(o)
    }
    var dismissedOrderIds by remember { mutableStateOf(OrderVaultStore.loadDismissedOrderIds(context)) }
    var showActionRequiredSheet by remember { mutableStateOf(false) }
    val actionRequiredOrders = remember(orders, existingTransactions, dismissedOrderIds) {
        orders.filter { o ->
            !OrderVaultStore.isOrderCancelledOrFailed(o) &&
                OrderVaultStore.canonicalOrderId(o.id) !in dismissedOrderIds &&
                isOrderMissingFromLedger(o)
        }
    }
    var pageProgress by remember { mutableIntStateOf(100) }
    var desktopMode by rememberSaveable { mutableStateOf(true) }
    var lastCapturedMsg by remember { mutableStateOf("Ready • Sign in & tap Fetch All") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var showSwiggyAppCaptureDialog by remember { mutableStateOf(false) }
    val swiggyCaptureState by SwiggyCaptureController.state.collectAsState()
    val vaultPrefs = remember(context) { context.getSharedPreferences("order_vault_prefs", Context.MODE_PRIVATE) }
    var showVaultGuideOverlay by remember { mutableStateOf(!vaultPrefs.getBoolean("seen_vault_guide", false)) }
    var showFetchDoneAnalyzeHint by remember { mutableStateOf(false) }
    var wasSwiggyCapturing by remember { mutableStateOf(false) }
    LaunchedEffect(swiggyCaptureState.isCapturing, swiggyCaptureState.capturedThisSession) {
        if (wasSwiggyCapturing && !swiggyCaptureState.isCapturing && swiggyCaptureState.capturedThisSession > 0 && subTab == 0) {
            showFetchDoneAnalyzeHint = true
        }
        wasSwiggyCapturing = swiggyCaptureState.isCapturing
    }
    val highlightAnalyze = showVaultGuideOverlay || (showFetchDoneAnalyzeHint && subTab == 0)
    val guidePulseTransition = rememberInfiniteTransition(label = "analyzeGuidePulse")
    val analyzeGlowAlpha by guidePulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "analyzeGlowAlpha"
    )
    fun dismissVaultGuide() {
        showVaultGuideOverlay = false
        vaultPrefs.edit().putBoolean("seen_vault_guide", true).apply()
    }

    // Analyze tab filters + sort
    var analyzeMode by rememberSaveable { mutableIntStateOf(1) } // 0 = Orders & Sync, 1 = Rich Insights
    var showOrdersSyncWalkthrough by remember { mutableStateOf(false) }
    fun dismissOrdersSyncWalkthrough() {
        showOrdersSyncWalkthrough = false
        vaultPrefs.edit().putBoolean("seen_orders_sync_walkthrough", true).apply()
    }
    LaunchedEffect(subTab, analyzeMode) {
        if (subTab == 1 && analyzeMode == 0 && !vaultPrefs.getBoolean("seen_orders_sync_walkthrough", false)) {
            showOrdersSyncWalkthrough = true
        }
    }
    var filterPlatform by rememberSaveable { mutableStateOf("ALL") }
    var syncStatusFilter by rememberSaveable { mutableStateOf("ALL") } // ALL, UNSYNCED, SYNCED
    var sortModeName by rememberSaveable { mutableStateOf(VaultSortMode.DATE_DESC.name) }
    val sortMode = remember(sortModeName) {
        VaultSortMode.entries.firstOrNull { it.name == sortModeName } ?: VaultSortMode.DATE_DESC
    }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    // Helper: full WebView session wipe (cookies, WebStorage, IndexedDB, cache, history) for clean multi-account login
    fun switchAccountForCurrentPlatform() {
        isFetchingAll = false
        val wv = webViewRef
        wv?.stopLoading()
        wv?.evaluateJavascript(
            "window.__ovStop = true; try { localStorage.clear(); sessionStorage.clear(); if (window.caches) { caches.keys().then(ks => ks.forEach(k => caches.delete(k))); } if (indexedDB && indexedDB.databases) { indexedDB.databases().then(dbs => dbs.forEach(d => d.name && indexedDB.deleteDatabase(d.name))); } } catch(e) {}",
            null
        )
        WebStorage.getInstance().deleteAllData()
        wv?.clearCache(true)
        wv?.clearFormData()
        wv?.clearHistory()
        wv?.tag = 0L

        val cm = CookieManager.getInstance()
        cm.removeSessionCookies(null)
        cm.removeAllCookies {
            cm.flush()
            wv?.postDelayed({
                val useDesktop = shouldUseDesktopUa(selectedPlatform)
                desktopMode = useDesktop
                wv.settings.userAgentString = if (useDesktop) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
                wv.settings.cacheMode = WebSettings.LOAD_NO_CACHE
                wv.loadUrl(selectedPlatform.loginUrl)
                wv.postDelayed({ wv.settings.cacheMode = WebSettings.LOAD_DEFAULT }, 3000L)
            }, 250L)
        }
        lastCapturedMsg = "Cleared session for ${selectedPlatform.label} • Sign in to next account (saved orders kept)"
    }

    // Smart Back button: navigate back inside WebView before exiting OrderVault
    BackHandler {
        if (subTab == 1) {
            subTab = 0
        } else if (webViewRef?.canGoBack() == true) {
            webViewRef?.goBack()
        } else {
            onBack()
        }
    }

    Scaffold(
        containerColor = Color(0xFF0B0D12),
        topBar = {
            Column(modifier = Modifier.background(Color(0xFF141821))) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF141821)),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                    },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "OrderVault",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = if (isFetchingAll) Color(0xFF10B981).copy(alpha = 0.25f) else Color(0xFF6366F1).copy(alpha = 0.22f)
                            ) {
                                Text(
                                    text = if (sessionCapturedNew > 0 && isFetchingAll) "${orders.size} (+$sessionCapturedNew)" else "${orders.size}",
                                    color = if (isFetchingAll) Color(0xFF34D399) else Color(0xFFA5B4FC),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                if (subTab == 1 && analyzeMode == 0) {
                                    showOrdersSyncWalkthrough = !showOrdersSyncWalkthrough
                                } else {
                                    showVaultGuideOverlay = !showVaultGuideOverlay
                                }
                            },
                            modifier = Modifier.size(30.dp)
                        ) {
                            val isGuideActive = if (subTab == 1 && analyzeMode == 0) showOrdersSyncWalkthrough else showVaultGuideOverlay
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = if (subTab == 1 && analyzeMode == 0) "Orders & Sync walkthrough" else "How OrderVault works",
                                tint = if (isGuideActive) Color(0xFF34D399) else Color(0xFF94A3B8),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF0B0D12),
                            border = BorderStroke(
                                width = if (highlightAnalyze) 1.4.dp else 0.8.dp,
                                color = if (highlightAnalyze) Color(0xFF34D399).copy(alpha = analyzeGlowAlpha) else Color(0xFF23293A)
                            ),
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Row(modifier = Modifier.padding(2.dp)) {
                                listOf("Capture" to 0, "Analyze" to 1).forEach { (lbl, idx) ->
                                    val isSel = subTab == idx
                                    val isAnalyzeSpotlight = idx == 1 && highlightAnalyze && !isSel
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = when {
                                            isSel -> Color(0xFF6366F1)
                                            isAnalyzeSpotlight -> Color(0xFF10B981).copy(alpha = 0.25f + 0.35f * analyzeGlowAlpha)
                                            else -> Color.Transparent
                                        },
                                        border = if (isAnalyzeSpotlight) {
                                            BorderStroke(1.2.dp, Color(0xFF34D399).copy(alpha = analyzeGlowAlpha))
                                        } else null,
                                        modifier = Modifier.clickable {
                                            subTab = idx
                                            if (idx == 1) {
                                                showFetchDoneAnalyzeHint = false
                                                dismissVaultGuide()
                                            }
                                        }
                                    ) {
                                        Text(
                                            text = lbl,
                                            color = if (isSel || isAnalyzeSpotlight) Color.White else Color(0xFF94A3B8),
                                            fontSize = 11.sp,
                                            fontWeight = if (isSel || isAnalyzeSpotlight) FontWeight.Bold else FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                )
                if (subTab == 0 && pageProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { pageProgress / 100f },
                        modifier = Modifier.fillMaxWidth().height(2.5.dp),
                        color = Color(selectedPlatform.accentHex),
                        trackColor = Color(0xFF1E2235)
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color(0xFF0B0D12))
        ) {
            // ================= LAYER 1: CAPTURE (WEBVIEW STAYS MOUNTED SO IT NEVER REFRESHES!) =================
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(if (subTab == 0) 1f else 0f)
                    .alpha(if (subTab == 0) 1f else 0f)
            ) {
                // Sleek Platform Selector Row (all 4 platforms visible cleanly without clipping)
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF10131C))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    items(VaultPlatform.entries) { platform ->
                        val isSel = selectedPlatform == platform
                        val brandColor = Color(platform.accentHex)
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = if (isSel) brandColor.copy(alpha = 0.2f) else Color(0xFF181D2B),
                            border = BorderStroke(1.dp, if (isSel) brandColor else Color(0xFF262D40)),
                            modifier = Modifier.clickable {
                                isFetchingAll = false
                                selectedPlatformName = platform.name
                                val useDesktop = shouldUseDesktopUa(platform)
                                desktopMode = useDesktop
                                webViewRef?.let { wv ->
                                    wv.evaluateJavascript("window.__ovStop = true;", null)
                                    wv.settings.userAgentString = if (useDesktop) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
                                    wv.loadUrl(initialVaultUrl(platform))
                                }
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(brandColor))
                                Text(
                                    text = platform.label,
                                    color = if (isSel) Color.White else Color(0xFF94A3B8),
                                    fontSize = 12.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                    item {
                        val active = swiggyCaptureState.isCapturing
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = if (active) Color(0xFF10B981).copy(alpha = 0.22f) else Color(0xFFFC8019).copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, if (active) Color(0xFF10B981) else Color(0xFFFC8019)),
                            modifier = Modifier.clickable { showSwiggyAppCaptureDialog = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    Icons.Default.PhoneAndroid,
                                    contentDescription = "Swiggy App Capture",
                                    tint = if (active) Color(0xFF34D399) else Color(0xFFFC8019),
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (active) "Swiggy App • ${swiggyCaptureState.capturedThisSession}" else "Swiggy App",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                if (swiggyCaptureState.isCapturing) {
                    Surface(
                        color = Color(0xFF0F2922),
                        border = BorderStroke(0.8.dp, Color(0xFF10B981)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = swiggyCaptureState.statusMessage,
                                color = Color(0xFF6EE7B7),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Stop",
                                color = Color(0xFFFCA5A5),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clickable { SwiggyCaptureController.stopCapture("Stopped by user") }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                // Full-height WebView
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    OrderVaultWebView(
                        platform = selectedPlatform,
                        onWebViewCreated = { webViewRef = it },
                        onProgressChanged = { pageProgress = it },
                        onOrdersCaptured = { incoming, mergeRes ->
                            if (mergeRes.newlyAddedCount > 0) sessionCapturedNew += mergeRes.newlyAddedCount
                            val newTotal = mergeRes.allOrders.size
                            val eligibleForLedger = incoming.filter { o ->
                                !OrderVaultStore.isOrderCancelledOrFailed(o) && isOrderInSyncRange(o) && isOrderMissingFromLedger(o)
                            }
                            if (autoSyncEnabled && eligibleForLedger.isNotEmpty()) {
                                onImportToLedger(
                                    eligibleForLedger,
                                    syncWalletId,
                                    if (smartCategoryEnabled) null else syncCategoryId,
                                    true
                                )
                                syncedIds = OrderVaultStore.getSyncedOrderIds(context)
                                lastCapturedMsg = "Captured +${mergeRes.newlyAddedCount} new • Syncing ${eligibleForLedger.size} to ledger • Total: $newTotal"
                            } else {
                                lastCapturedMsg = "Captured ${incoming.size} (+${mergeRes.newlyAddedCount} new, ${mergeRes.updatedCount} updated) • Total: $newTotal"
                            }
                        },
                        onPurgeFailedOrderIds = onPurgeFailedOrderIds,
                        onSyncStatus = { status ->
                            lastCapturedMsg = "$status • Total: ${orders.size}"
                        },
                        onSyncFinished = { msg ->
                            isFetchingAll = false
                            lastCapturedMsg = "$msg • ${orders.size} total"
                            if (subTab == 0 && (orders.isNotEmpty() || sessionCapturedNew > 0)) {
                                showFetchDoneAnalyzeHint = true
                            }
                        }
                    )
                }

                // Compact Bottom Control Dock (Browser nav + Login Page + Auto-Sync + Fetch All)
                Surface(
                    color = Color(0xFF141821),
                    border = BorderStroke(0.6.dp, Color(0xFF23293A)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = lastCapturedMsg,
                                color = Color(0xFFA5B4FC),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = if (autoSyncEnabled) Color(0xFF10B981).copy(alpha = 0.18f) else Color(0xFF1E2235),
                                border = BorderStroke(0.8.dp, if (autoSyncEnabled) Color(0xFF10B981) else Color(0xFF334155)),
                                modifier = Modifier.clickable {
                                    autoSyncEnabled = !autoSyncEnabled
                                    OrderVaultStore.setAutoSyncEnabled(context, autoSyncEnabled)
                                }
                            ) {
                                Text(
                                    text = if (autoSyncEnabled) "Auto-Sync: ON" else "Auto-Sync: OFF",
                                    color = if (autoSyncEnabled) Color(0xFF34D399) else Color(0xFF94A3B8),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { webViewRef?.goBack() }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color(0xFFCBD5E1), modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { webViewRef?.goForward() }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Default.ArrowForward, contentDescription = "Forward", tint = Color(0xFFCBD5E1), modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { webViewRef?.reload() }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Reload", tint = Color(0xFFCBD5E1), modifier = Modifier.size(18.dp))
                                }
                                // Quick Login Page button (opens https://www.zomato.com/login for Zomato)
                                IconButton(
                                    onClick = {
                                        webViewRef?.let { wv ->
                                            val useDesktop = shouldUseDesktopUa(selectedPlatform)
                                            desktopMode = useDesktop
                                            wv.settings.userAgentString = if (useDesktop) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
                                            wv.loadUrl(selectedPlatform.loginUrl)
                                        }
                                        lastCapturedMsg = "Opened ${selectedPlatform.label} sign-in page"
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Default.Login, contentDescription = "Login Page", tint = Color(0xFF818CF8), modifier = Modifier.size(18.dp))
                                }
                                // Switch Account button (clears session cookies & opens login while keeping saved orders)
                                IconButton(
                                    onClick = { switchAccountForCurrentPlatform() },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Default.SwapHoriz, contentDescription = "Switch Account", tint = Color(0xFFA5B4FC), modifier = Modifier.size(18.dp))
                                }
                                // Desktop / Mobile Mode toggle (fixes broken mobile web login modals)
                                IconButton(
                                    onClick = {
                                        desktopMode = !desktopMode
                                        webViewRef?.let { wv ->
                                            wv.settings.userAgentString = if (desktopMode) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
                                            wv.reload()
                                        }
                                        lastCapturedMsg = if (desktopMode) "Desktop site mode ON" else "Mobile site mode ON"
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = if (desktopMode) Icons.Default.DesktopWindows else Icons.Default.PhoneAndroid,
                                        contentDescription = "Toggle Desktop Site",
                                        tint = if (desktopMode) Color(0xFF34D399) else Color(0xFFCBD5E1),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    if (isFetchingAll) {
                                        isFetchingAll = false
                                        webViewRef?.evaluateJavascript("window.__ovStop = true;", null)
                                    } else {
                                        isFetchingAll = true
                                        sessionCapturedNew = 0
                                        lastCapturedMsg = "Syncing ${selectedPlatform.label}... (Total: ${orders.size})"
                                        webViewRef?.evaluateJavascript(buildFetchAllJs(selectedPlatform), null)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isFetchingAll) Color(0xFFEF4444) else Color(0xFF6366F1)
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (isFetchingAll) Icons.Default.Stop else Icons.Default.CloudDownload,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isFetchingAll) "Stop Sync" else "Fetch All Orders",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // ================= GUIDED OVERLAY & ANALYZE POINTER COACHMARK =================
            if (showVaultGuideOverlay) {
                OrderVaultGuideOverlay(
                    orderCount = orders.size,
                    onDismiss = { dismissVaultGuide() },
                    onOpenAnalyze = {
                        dismissVaultGuide()
                        showFetchDoneAnalyzeHint = false
                        subTab = 1
                    }
                )
            } else if (showFetchDoneAnalyzeHint && subTab == 0) {
                AnalyzeReadyCoachmark(
                    orderCount = orders.size,
                    newCount = sessionCapturedNew.coerceAtLeast(swiggyCaptureState.capturedThisSession),
                    onDismiss = { showFetchDoneAnalyzeHint = false },
                    onOpenAnalyze = {
                        showFetchDoneAnalyzeHint = false
                        subTab = 1
                    }
                )
            }
            if (showOrdersSyncWalkthrough && subTab == 1 && analyzeMode == 0) {
                OrdersSyncWalkthroughOverlay(
                    onDismiss = { dismissOrdersSyncWalkthrough() }
                )
            }

            // ================= LAYER 2: ANALYZE & DOWNLOAD =================
            if (subTab == 1) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(2f)
                        .background(Color(0xFF0B0D12))
                ) {
                    // Sub-switcher: Rich Insights vs Orders & Sync
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF10131C))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Rich Insights" to 1, "Orders & Sync (${orders.size})" to 0).forEach { (lbl, idx) ->
                            val isSel = analyzeMode == idx
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSel) Color(0xFF6366F1) else Color(0xFF181D2B),
                                border = BorderStroke(1.dp, if (isSel) Color(0xFF818CF8) else Color(0xFF262D40)),
                                modifier = Modifier.weight(1f).clickable { analyzeMode = idx }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                                    Text(
                                        text = lbl,
                                        color = if (isSel) Color.White else Color(0xFF94A3B8),
                                        fontSize = 12.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }


                    if (actionRequiredOrders.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth().clickable { showActionRequiredSheet = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Action Required: ${actionRequiredOrders.size} unmatched orders",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontSize = 13.sp
                                )
                                Text(
                                    "Review →",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    if (analyzeMode == 1) {
                        OrderVaultInsightsView(
                            orders = orders,
                            modifier = Modifier.weight(1f),
                            onExportCsv = onDownloadCsv,
                            onExportJson = onDownloadJson
                        )
                    } else {
                val filteredOrders = remember(orders, filterPlatform, syncStatusFilter, searchQuery, sortMode, existingTransactions, syncedIds) {
                    val q = searchQuery.trim().lowercase()
                    val filtered = orders.filter { o ->
                        val pOk = when (filterPlatform) {
                            "ALL" -> true
                            "Instamart" -> o.platform.contains("Instamart", ignoreCase = true)
                            "Swiggy" -> o.platform.equals("Swiggy", ignoreCase = true)
                            else -> o.platform.startsWith(filterPlatform, ignoreCase = true)
                        }
                        val sOk = when (syncStatusFilter) {
                            "UNSYNCED" -> isOrderMissingFromLedger(o)
                            "SYNCED" -> !isOrderMissingFromLedger(o)
                            else -> true
                        }
                        val qOk = q.isEmpty() || Money.relaxedSearchMatches(q, o.platform, o.restaurant, o.itemsSummary, o.district)
                        pOk && sOk && qOk
                    }
                    when (sortMode) {
                        VaultSortMode.DATE_DESC -> filtered.sortedByDescending { it.dateMillis }
                        VaultSortMode.DATE_ASC -> filtered.sortedBy { it.dateMillis }
                        VaultSortMode.AMOUNT_DESC -> filtered.sortedByDescending { it.amount }
                        VaultSortMode.AMOUNT_ASC -> filtered.sortedBy { it.amount }
                    }
                }
                val totalSpend = remember(filteredOrders) { filteredOrders.sumOf { it.amount } }
                val avgOrder = if (filteredOrders.isNotEmpty()) totalSpend / filteredOrders.size else 0.0
                val byPlatform = remember(orders) {
                    orders.groupBy { it.platform }
                        .map { (p, list) -> Triple(p, list.size, list.sumOf { it.amount }) }
                        .sortedByDescending { it.third }
                }
                val pendingUnsynced = remember(orders, syncedIds) { orders.filter { it.id !in syncedIds } }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(2f)
                        .background(Color(0xFF0B0D12)),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        val activeWalletLabel = wallets.firstOrNull { it.id == syncWalletId }?.name ?: "Default Wallet"
                        val activeCatLabel = if (smartCategoryEnabled) "Smart Auto-Category" else (expenseCategories.firstOrNull { it.id == syncCategoryId }?.name ?: "Food")
                        val filteredUnsynced = filteredOrders.filter { o ->
                            !OrderVaultStore.isOrderCancelledOrFailed(o) && isOrderInSyncRange(o) && isOrderMissingFromLedger(o)
                        }
                        val chosenOrders = if (selectedOrderIds.isNotEmpty()) {
                            orders.filter { it.id in selectedOrderIds && isOrderMissingFromLedger(it) }
                        } else {
                            filteredUnsynced
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Sync Controls Summary Card
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF151922),
                                border = BorderStroke(0.8.dp, Color(0xFF2B3245)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "Sync Target: $activeWalletLabel • $activeCatLabel",
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = (if (includeAllOlder) "From: All older data" else "From: ${startDateFmt.format(Date(syncStartDateMillis))}") +
                                                if (autoSyncEnabled) " • Auto-Sync ON" else " • Manual",
                                            color = Color(0xFF94A3B8),
                                            fontSize = 11.sp
                                        )
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedButton(
                                            onClick = { showOrdersSyncWalkthrough = true },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            border = BorderStroke(0.9.dp, Color(0xFF34D399).copy(alpha = 0.6f)),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Info,
                                                contentDescription = "Button Guide",
                                                tint = Color(0xFF34D399),
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text("Guide", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6EE7B7))
                                        }
                                        FilledTonalButton(
                                            onClick = { showSyncControlsDialog = true },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Icon(Icons.Default.Tune, contentDescription = "Sync Controls", modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Controls", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            // Primary Sync Button (syncs selected orders, or all unsynced in current filter)
                            val olderExcludedCount = filteredOrders.count { o ->
                                !OrderVaultStore.isOrderCancelledOrFailed(o) && !isOrderInSyncRange(o) && isOrderMissingFromLedger(o)
                            }
                            Button(
                                onClick = {
                                    if (chosenOrders.isNotEmpty()) {
                                        selectedOrderIds = selectedOrderIds - chosenOrders.map { it.id }.toSet()
                                        onImportToLedger(chosenOrders, syncWalletId, if (smartCategoryEnabled) null else syncCategoryId, false)
                                        syncedIds = OrderVaultStore.getSyncedOrderIds(context)
                                    }
                                },
                                enabled = chosenOrders.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(44.dp)
                            ) {
                                Icon(
                                    imageVector = if (chosenOrders.isEmpty()) Icons.Default.CheckCircle else Icons.Default.Sync,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        selectedOrderIds.isNotEmpty() && chosenOrders.isNotEmpty() ->
                                            "Sync Selected (${chosenOrders.size}) to $activeWalletLabel"
                                        chosenOrders.isNotEmpty() ->
                                            "Sync ${chosenOrders.size} New to $activeWalletLabel"
                                        olderExcludedCount > 0 ->
                                            "Synced in Date Range ($olderExcludedCount older in Controls)"
                                        else -> "All Visible Orders Synced"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // One-tap Repair & Clean Re-sync buttons for already synced ledger data
                            val syncedInLedgerCount = remember(existingTransactions) {
                                existingTransactions.count { OrderVaultStore.isOrderVaultSyncedTx(it) }
                            }

                            // One-click insert for all unsynced OrderVault records from the last 2 years
                            val twoYearsCutoffMillis = remember {
                                Calendar.getInstance().apply { add(Calendar.YEAR, -2) }.timeInMillis
                            }
                            val unsyncedLast2Years = remember(filteredOrders, existingTransactions, twoYearsCutoffMillis) {
                                filteredOrders.filter { o ->
                                    !OrderVaultStore.isOrderCancelledOrFailed(o) &&
                                        o.hasValidDate &&
                                        o.dateMillis >= twoYearsCutoffMillis &&
                                        isOrderMissingFromLedger(o)
                                }
                            }
                            FilledTonalButton(
                                onClick = {
                                    if (unsyncedLast2Years.isNotEmpty()) {
                                        selectedOrderIds = selectedOrderIds - unsyncedLast2Years.map { it.id }.toSet()
                                        onImportToLedger(
                                            unsyncedLast2Years,
                                            syncWalletId,
                                            if (smartCategoryEnabled) null else syncCategoryId,
                                            false
                                        )
                                        syncedIds = OrderVaultStore.getSyncedOrderIds(context)
                                    }
                                },
                                enabled = unsyncedLast2Years.isNotEmpty(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(40.dp)
                            ) {
                                Icon(
                                    imageVector = if (unsyncedLast2Years.isEmpty()) Icons.Default.CheckCircle else Icons.Default.CloudDownload,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (unsyncedLast2Years.isNotEmpty()) {
                                        "Insert Last 2 Years (${unsyncedLast2Years.size}) to $activeWalletLabel"
                                    } else {
                                        "Last 2 Years Already Synced"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // One-click Fix & Insert for data OLDER than 2 years (< twoYearsCutoffMillis)
                            val unsyncedOlderThan2Years = remember(filteredOrders, existingTransactions, twoYearsCutoffMillis) {
                                filteredOrders.filter { o ->
                                    !OrderVaultStore.isOrderCancelledOrFailed(o) &&
                                        o.hasValidDate &&
                                        o.dateMillis < twoYearsCutoffMillis &&
                                        isOrderMissingFromLedger(o)
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = {
                                        if (unsyncedOlderThan2Years.isNotEmpty()) {
                                            onAutoReconcileOldRecords(unsyncedOlderThan2Years) { updated, remaining ->
                                                syncedIds = OrderVaultStore.getSyncedOrderIds(context)
                                                onRepairSyncedData()
                                                Toast.makeText(
                                                    context,
                                                    "Fixed & matched $updated records older than 2 years. $remaining still unmatched.",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        }
                                    },
                                    enabled = unsyncedOlderThan2Years.isNotEmpty(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = Color(0xFF1E293B),
                                        contentColor = Color(0xFF38BDF8)
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f).height(40.dp)
                                ) {
                                    Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = if (unsyncedOlderThan2Years.isNotEmpty()) {
                                            "Fix 2+ Yr Old (${unsyncedOlderThan2Years.size})"
                                        } else {
                                            "2+ Yr Old Matched"
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                FilledTonalButton(
                                    onClick = {
                                        if (unsyncedOlderThan2Years.isNotEmpty()) {
                                            selectedOrderIds = selectedOrderIds - unsyncedOlderThan2Years.map { it.id }.toSet()
                                            onImportToLedger(
                                                unsyncedOlderThan2Years,
                                                syncWalletId,
                                                if (smartCategoryEnabled) null else syncCategoryId,
                                                false
                                            )
                                            syncedIds = OrderVaultStore.getSyncedOrderIds(context)
                                        }
                                    },
                                    enabled = unsyncedOlderThan2Years.isNotEmpty(),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f).height(40.dp)
                                ) {
                                    Icon(
                                        imageVector = if (unsyncedOlderThan2Years.isEmpty()) Icons.Default.CheckCircle else Icons.Default.CloudDownload,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = if (unsyncedOlderThan2Years.isNotEmpty()) {
                                            "Insert 2+ Yr Old (${unsyncedOlderThan2Years.size})"
                                        } else {
                                            "2+ Yr Old Synced"
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }


                            if (syncedInLedgerCount > 0) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(
                                        onClick = {
                                            showConfirmRepairSynced = true
                                            syncedIds = emptySet()
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f).height(38.dp)
                                    ) {
                                        Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Fix Synced ($syncedInLedgerCount)", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { showConfirmRemoveSynced = true },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f).height(38.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFFF6B6B), modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Undo Synced", fontSize = 11.sp, color = Color(0xFFFF6B6B), fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                }
                            }

                            // Selection helper row (Select All / Clear) when there are unsynced orders
                            if (filteredUnsynced.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (selectedOrderIds.isEmpty()) "Tap orders below to pick specific ones"
                                        else "${selectedOrderIds.size} selected",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 11.sp
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(
                                            onClick = { selectedOrderIds = filteredUnsynced.map { it.id }.toSet() },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                            modifier = Modifier.height(26.dp)
                                        ) {
                                            Text("Select All (${filteredUnsynced.size})", fontSize = 11.sp)
                                        }
                                        if (selectedOrderIds.isNotEmpty()) {
                                            TextButton(
                                                onClick = { selectedOrderIds = emptySet() },
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                                modifier = Modifier.height(26.dp)
                                            ) {
                                                Text("Clear", fontSize = 11.sp, color = Color(0xFFFF6B6B))
                                            }
                                        }
                                    }
                                }
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = { onDownloadCsv(OrderVaultStore.exportCsv(filteredOrders)) },
                                    enabled = filteredOrders.isNotEmpty(),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("CSV", fontSize = 12.sp)
                                }
                                FilledTonalButton(
                                    onClick = { onDownloadJson(OrderVaultStore.exportJson(filteredOrders)) },
                                    enabled = filteredOrders.isNotEmpty(),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("JSON", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { showConfirmClearVault = true },
                                    enabled = orders.isNotEmpty(),
                                    contentPadding = PaddingValues(horizontal = 12.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Clear", tint = Color(0xFFFF6B6B), modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFF151922),
                                border = BorderStroke(0.8.dp, Color(0xFF23293A)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("Total Spend", color = Color(0xFF94A3B8), fontSize = 11.sp)
                                    Text(formatINR(totalSpend), color = Color(0xFFFF6B6B), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                    Text("${filteredOrders.size} orders", color = Color(0xFF64748B), fontSize = 11.sp)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFF151922),
                                border = BorderStroke(0.8.dp, Color(0xFF23293A)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("Avg Order", color = Color(0xFF94A3B8), fontSize = 11.sp)
                                    Text(formatINR(avgOrder), color = Color(0xFF818CF8), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                    Text("${byPlatform.size} platforms", color = Color(0xFF64748B), fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    if (byPlatform.isNotEmpty()) {
                        item {
                            val grandTot = orders.sumOf { it.amount }.coerceAtLeast(1.0)
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFF151922),
                                border = BorderStroke(0.8.dp, Color(0xFF23293A)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Spend by Platform", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    byPlatform.forEach { (plat, cnt, sum) ->
                                        val frac = (sum / grandTot).toFloat().coerceIn(0.03f, 1f)
                                        val pAccent = Color(
                                            when {
                                                plat.contains("Instamart", ignoreCase = true) -> 0xFFFB923C
                                                else -> VaultPlatform.entries.firstOrNull { plat.startsWith(it.label, ignoreCase = true) }?.accentHex ?: 0xFF6366F1
                                            }
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("$plat ($cnt)", color = Color(0xFFCBD5E1), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                                Text(formatINR(sum), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            }
                                            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)).background(Color(0xFF23293A))) {
                                                Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(pAccent))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Platform Filter Chips + Sort by Ordered Date Chips + Search Bar
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Sync Status Filter Pills: All | Unsynced | Synced
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val unsyncedTotal = orders.count { isOrderMissingFromLedger(it) }
                                val syncedTotal = orders.size - unsyncedTotal
                                val syncOpts = listOf(
                                    Triple("ALL", "All (${orders.size})", Color(0xFF6366F1)),
                                    Triple("UNSYNCED", "Unsynced ($unsyncedTotal)", Color(0xFFF59E0B)),
                                    Triple("SYNCED", "Synced ($syncedTotal)", Color(0xFF10B981))
                                )
                                items(syncOpts) { (key, label, accent) ->
                                    val isSel = syncStatusFilter == key
                                    FilterChip(
                                        selected = isSel,
                                        onClick = { syncStatusFilter = key },
                                        label = {
                                            Text(
                                                label,
                                                fontSize = 11.sp,
                                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = accent.copy(alpha = 0.24f),
                                            selectedLabelColor = Color.White
                                        )
                                    )
                                }
                            }

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val opts = listOf("ALL", "Zomato", "Swiggy", "Instamart", "Zepto", "Blinkit", "Amazon", "Flipkart", "BigBasket")
                                items(opts) { opt ->
                                    FilterChip(
                                        selected = filterPlatform == opt,
                                        onClick = { filterPlatform = opt },
                                        label = { Text(if (opt == "ALL") "All" else opt, fontSize = 12.sp) }
                                    )
                                }
                            }

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(VaultSortMode.entries) { mode ->
                                    FilterChip(
                                        selected = sortMode == mode,
                                        onClick = { sortModeName = mode.name },
                                        label = {
                                            Text(
                                                mode.label,
                                                fontSize = 11.sp,
                                                fontWeight = if (sortMode == mode) FontWeight.Bold else FontWeight.Normal
                                            )
                                        }
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search restaurant or dish...", fontSize = 13.sp) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    if (filteredOrders.isEmpty()) {
                        item {
                            Surface(shape = RoundedCornerShape(16.dp), color = Color(0xFF151922), modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = if (orders.isEmpty()) "No orders captured yet. Switch to 'Capture', sign in once, and tap 'Fetch All Orders'."
                                    else "No orders match your filter.",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(filteredOrders, key = { it.id }) { o ->
                            val isSynced = !isOrderMissingFromLedger(o)
                            val isSelected = o.id in selectedOrderIds
                            val pColor = Color(
                                when {
                                    o.platform.contains("Instamart", ignoreCase = true) -> 0xFFFB923C
                                    else -> VaultPlatform.entries.firstOrNull { o.platform.startsWith(it.label, ignoreCase = true) }?.accentHex ?: 0xFF6366F1
                                }
                            )
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) Color(0xFF1A2236) else Color(0xFF151922),
                                border = BorderStroke(if (isSelected) 1.2.dp else 0.7.dp, if (isSelected) Color(0xFF6366F1) else Color(0xFF23293A)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isSynced) {
                                        selectedOrderIds = if (isSelected) selectedOrderIds - o.id else selectedOrderIds + o.id
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    if (!isSynced) {
                                        Checkbox(
                                            checked = isSelected,
                                            onCheckedChange = { checked ->
                                                selectedOrderIds = if (checked) selectedOrderIds + o.id else selectedOrderIds - o.id
                                            },
                                            modifier = Modifier.size(22.dp).padding(end = 8.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(pColor))
                                            Text(
                                                text = o.restaurant,
                                                color = Color.White,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = "${o.platform} • " + (if (o.hasValidDate) formatDateWithYear(o.dateMillis) else "Date unknown") + if (isSynced) " • Synced" else "",
                                            color = Color(0xFF94A3B8),
                                            fontSize = 11.sp
                                        )
                                        if (o.itemsSummary.isNotBlank()) {
                                            Text(
                                                text = o.itemsSummary,
                                                color = Color(0xFF64748B),
                                                fontSize = 11.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = formatINR(o.amount),
                                        color = Color(0xFFFF6B6B),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                        }
                    }
                }
            }
        }
    }

    if (showSyncControlsDialog) {
        AlertDialog(
            onDismissRequest = { showSyncControlsDialog = false },
            title = { Text("Sync Controls", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Sync New Orders", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("Automatically add newly captured orders to LedgeKit", fontSize = 11.sp, color = Color(0xFF94A3B8))
                        }
                        Switch(
                            checked = autoSyncEnabled,
                            onCheckedChange = { enabled ->
                                autoSyncEnabled = enabled
                                OrderVaultStore.setAutoSyncEnabled(context, enabled)
                            }
                        )
                    }

                    // Sync Start Date + Include All Older Checkbox
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Sync Start Date", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            OutlinedButton(
                                enabled = !includeAllOlder,
                                onClick = {
                                    val cal = Calendar.getInstance().apply { timeInMillis = syncStartDateMillis }
                                    DatePickerDialog(
                                        context,
                                        { _, y, m, d ->
                                            val picked = Calendar.getInstance().apply {
                                                set(y, m, d, 0, 0, 0)
                                                set(Calendar.MILLISECOND, 0)
                                            }.timeInMillis
                                            syncStartDateMillis = picked
                                            OrderVaultStore.setSyncStartDateMillis(context, picked)
                                        },
                                        cal.get(Calendar.YEAR),
                                        cal.get(Calendar.MONTH),
                                        cal.get(Calendar.DAY_OF_MONTH)
                                    ).show()
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text(startDateFmt.format(Date(syncStartDateMillis)), fontSize = 11.sp)
                            }
                        }

                        if (!includeAllOlder) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val presets = listOf("Today" to 0, "7D" to 7, "30D" to 30, "90D" to 90)
                                items(presets) { (lbl, daysBack) ->
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            val c = Calendar.getInstance().apply {
                                                add(Calendar.DAY_OF_YEAR, -daysBack)
                                                set(Calendar.HOUR_OF_DAY, 0)
                                                set(Calendar.MINUTE, 0)
                                                set(Calendar.SECOND, 0)
                                                set(Calendar.MILLISECOND, 0)
                                            }.timeInMillis
                                            syncStartDateMillis = c
                                            OrderVaultStore.setSyncStartDateMillis(context, c)
                                        },
                                        label = { Text(lbl, fontSize = 11.sp) }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    includeAllOlder = !includeAllOlder
                                    OrderVaultStore.setIncludeAllOlder(context, includeAllOlder)
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = includeAllOlder,
                                onCheckedChange = { checked ->
                                    includeAllOlder = checked
                                    OrderVaultStore.setIncludeAllOlder(context, checked)
                                }
                            )
                            Text("Include all older orders (ignore start date)", fontSize = 12.sp)
                        }
                    }

                    if (wallets.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Target Wallet", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(wallets) { w ->
                                    FilterChip(
                                        selected = syncWalletId == w.id,
                                        onClick = {
                                            syncWalletId = w.id
                                            OrderVaultStore.setSyncWalletId(context, w.id)
                                        },
                                        label = { Text(w.name, fontSize = 12.sp) }
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Smart Auto-Category", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Maps Dinner/Lunch/Breakfast, Snacks, Tea & Groceries automatically", fontSize = 11.sp, color = Color(0xFF94A3B8))
                        }
                        Switch(
                            checked = smartCategoryEnabled,
                            onCheckedChange = { enabled ->
                                smartCategoryEnabled = enabled
                                OrderVaultStore.setSmartCategoryEnabled(context, enabled)
                            }
                        )
                    }

                    if (!smartCategoryEnabled && expenseCategories.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Fixed Override Category", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(expenseCategories) { c ->
                                    FilterChip(
                                        selected = syncCategoryId == c.id,
                                        onClick = {
                                            syncCategoryId = c.id
                                            OrderVaultStore.setSyncCategoryId(context, c.id)
                                        },
                                        label = { Text(c.name, fontSize = 12.sp) }
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            OrderVaultStore.clearSyncedIds(context)
                            syncedIds = emptySet()
                            selectedOrderIds = emptySet()
                            lastCapturedMsg = "Sync status reset • You can now re-sync orders"
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Reset Sync Status (Allow Re-Sync)", fontSize = 12.sp, color = Color(0xFFFF6B6B))
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showSyncControlsDialog = false }) { Text("Done") }
            }
        )
    }

    if (showConfirmRemoveSynced) {
        AlertDialog(
            onDismissRequest = { showConfirmRemoveSynced = false },
            title = { Text("Remove Synced OrderVault Entries?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "This removes transactions created by OrderVault sync and unlinks manual entries merged in v3.5.15+. Note: manual entries merged in versions prior to v3.5.15 cannot be distinguished from app-created synced rows and will also be removed — back up first if you merged older manual transactions.",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                    onClick = {
                        showConfirmRemoveSynced = false
                        onRemoveAllSyncedData()
                        syncedIds = emptySet()
                        selectedOrderIds = emptySet()
                    }
                ) { Text("Remove & Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmRemoveSynced = false }) { Text("Cancel") }
            }
        )
    }

    if (showConfirmClearVault) {
        AlertDialog(
            onDismissRequest = { showConfirmClearVault = false },
            title = { Text("Clear Captured Orders?") },
            text = { Text("This clears all captured orders stored in OrderVault on this device. Already-synced transactions in your ledger will not be affected.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmClearVault = false
                        vaultScope.launch(Dispatchers.IO) {
                            OrderVaultStore.clearOrdersSuspend(context)
                        }
                    }
                ) { Text("Clear All", color = Color(0xFFFF6B6B)) }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClearVault = false }) { Text("Cancel") }
            }
        )
    }

    if (showConfirmRepairSynced) {
        val syncedCount = existingTransactions.count { !it.sourceOrderId.isNullOrBlank() }
        AlertDialog(
            onDismissRequest = { showConfirmRepairSynced = false },
            title = { Text("Repair Synced Orders?") },
            text = {
                Text("This will check $syncedCount OrderVault-synced transactions to fix categories/dates and remove failed or duplicate synced entries. Manual entries are not affected.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmRepairSynced = false
                        onRepairSyncedData()
                    }
                ) { Text("Run Repair") }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmRepairSynced = false }) { Text("Cancel") }
            }
        )
    }

    if (showActionRequiredSheet) {
        ModalBottomSheet(onDismissRequest = { showActionRequiredSheet = false }) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Action Required (${actionRequiredOrders.size})", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            "Match old ledger expenses to update notes, add as new, or dismiss.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(onClick = {
                        onAutoReconcileOldRecords(actionRequiredOrders) { updated, remaining ->
                            Toast.makeText(
                                context,
                                "Auto-updated $updated old records. $remaining still need review.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }) {
                        Text("Auto-Match", fontSize = 12.sp)
                    }
                }

                var showAllSameDayOrderIds by remember { mutableStateOf(setOf<String>()) }
                val txDateTimeFmt = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US) }
                val shortDayFmt = remember { SimpleDateFormat("dd MMM", Locale.US) }

                if (actionRequiredOrders.isEmpty()) {
                    Text(
                        "All orders are matched or resolved!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 460.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(actionRequiredOrders, key = { "ar_${it.id}" }) { o ->
                            val consolidatedMatches = remember(o.id, actionRequiredOrders, orders, existingTransactions) {
                                OrderVaultStore.findConsolidatedMatchesForOrder(
                                    order = o,
                                    peerUnmatchedOrders = actionRequiredOrders,
                                    allVaultOrders = orders,
                                    existingTransactions = existingTransactions,
                                    windowDays = 1
                                ).take(2)
                            }
                            val consolidatedTxIds = remember(consolidatedMatches) {
                                consolidatedMatches.map { it.transaction.id }.toSet()
                            }
                            val similarCandidates = remember(o.id, existingTransactions, consolidatedTxIds) {
                                OrderVaultStore.findSameDayExpenseCandidates(o, existingTransactions, windowDays = 1)
                                    .filter { it.id !in consolidatedTxIds }
                                    .take(4)
                            }
                            val sameDayAllCandidates = remember(o.id, existingTransactions) {
                                OrderVaultStore.findSameDayExpenseCandidates(o, existingTransactions, windowDays = 0)
                                    .sortedByDescending { it.dateMillis }
                            }
                            val showAllForDay = o.id in showAllSameDayOrderIds
                            val displayedCandidates = if (showAllForDay) sameDayAllCandidates else similarCandidates
                            val targetCatId = OrderVaultStore.resolveSmartCategoryId(o, categories, syncCategoryId)
                            val targetCatName = categories.firstOrNull { it.id == targetCatId }?.name
                            val previewTitle = OrderVaultStore.buildCleanLedgerTitle(o, targetCatName)
                            val previewNote = OrderVaultStore.buildCleanLedgerNote(o)

                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${o.platform} • ${o.restaurant}", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                (if (o.hasValidDate) SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date(o.dateMillis)) else "Date unknown") + " • $previewTitle",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            "₹${String.format(Locale.US, "%.2f", o.amount)}",
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        previewNote,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    if (consolidatedMatches.isNotEmpty()) {
                                        Text(
                                            "Consolidated match (2+ orders in 1 expense):",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.tertiary
                                        )
                                        consolidatedMatches.forEach { cm ->
                                            val tx = cm.transaction
                                            val peerSummary = if (cm.alreadyLinkedCount > 0) {
                                                "Matches remaining ₹${String.format(Locale.US, "%.2f", cm.remainingAmount)} (${cm.alreadyLinkedCount} already linked)"
                                            } else {
                                                val peers = cm.orders.drop(1).joinToString(" + ") { p ->
                                                    "₹${String.format(Locale.US, "%.2f", p.amount)} (${p.platform})"
                                                }
                                                "Combines with $peers = ₹${String.format(Locale.US, "%.2f", tx.amount)}"
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(tx.title.ifBlank { "Untitled Expense" }, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        Text(
                                                            "${txDateTimeFmt.format(Date(tx.dateMillis))} • ₹${String.format(Locale.US, "%.2f", tx.amount)}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            peerSummary,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.tertiary,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    TextButton(onClick = {
                                                        onMergeOrdersIntoTx(cm.orders, tx) { msg ->
                                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                        }
                                                    }) {
                                                        Text(
                                                            if (cm.orders.size > 1) "Merge ${cm.orders.size}" else "Merge Note",
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (displayedCandidates.isNotEmpty() || sameDayAllCandidates.isNotEmpty()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                if (showAllForDay) {
                                                    "All expenses on ${shortDayFmt.format(Date(o.dateMillis))} (${sameDayAllCandidates.size}):"
                                                } else {
                                                    "Existing expenses on same/adjacent day:"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (sameDayAllCandidates.isNotEmpty()) {
                                                TextButton(
                                                    onClick = {
                                                        showAllSameDayOrderIds = if (showAllForDay) {
                                                            showAllSameDayOrderIds - o.id
                                                        } else {
                                                            showAllSameDayOrderIds + o.id
                                                        }
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                                    modifier = Modifier.height(26.dp)
                                                ) {
                                                    Text(
                                                        if (showAllForDay) {
                                                            "Show similar"
                                                        } else {
                                                            "Show all on ${shortDayFmt.format(Date(o.dateMillis))} (${sameDayAllCandidates.size})"
                                                        },
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }
                                        displayedCandidates.forEach { tx ->
                                            val linkedCount = OrderVaultStore.parseSourceOrderIds(tx.sourceOrderId).size
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surface,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(tx.title.ifBlank { "Untitled Expense" }, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        Text(
                                                            "${txDateTimeFmt.format(Date(tx.dateMillis))} • ₹${String.format(Locale.US, "%.2f", tx.amount)}" +
                                                                (if (linkedCount > 0) " • $linkedCount linked" else ""),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        if (tx.note.isNotBlank()) {
                                                            Text(
                                                                tx.note,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    }
                                                    TextButton(onClick = {
                                                        onMergeOrderIntoTx(o, tx) { msg ->
                                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                        }
                                                    }) {
                                                        Text(if (linkedCount > 0) "Append" else "Merge Note", fontSize = 11.sp)
                                                    }
                                                }
                                            }
                                        }
                                    } else if (consolidatedMatches.isEmpty()) {
                                        Text(
                                            "No existing expense found within ±1 day.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                onImportToLedger(listOf(o), syncWalletId, if (smartCategoryEnabled) null else syncCategoryId, false)
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Add New", fontSize = 12.sp)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                OrderVaultStore.dismissOrder(context, o.id)
                                                dismissedOrderIds = OrderVaultStore.loadDismissedOrderIds(context)
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Dismiss", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }


    if (showSwiggyAppCaptureDialog) {
        SwiggyAppCaptureDialog(
            onDismiss = { showSwiggyAppCaptureDialog = false }
        )
    }
}


@Composable
private fun SwiggyAppCaptureDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val captureState by SwiggyCaptureController.state.collectAsState()
    var isServiceEnabled by remember { mutableStateOf(SwiggyCaptureController.isAccessibilityServiceEnabled(context)) }
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }
    val swiggyInstalled = remember { SwiggyCaptureController.isSwiggyInstalled(context) }

    DisposableEffect(lifecycleOwner, captureState.serviceConnected) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isServiceEnabled = SwiggyCaptureController.isAccessibilityServiceEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(captureState.serviceConnected) {
        isServiceEnabled = SwiggyCaptureController.isAccessibilityServiceEnabled(context)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141821),
        titleContentColor = Color.White,
        textContentColor = Color(0xFFCBD5E1),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = Color(0xFFFC8019))
                Text("Swiggy App Capture", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Optional alternative to web capture: reads all Swiggy & Instamart orders directly from the native Swiggy app's Past Orders screen.",
                    fontSize = 12.sp,
                    color = Color(0xFFCBD5E1)
                )

                // Service Status Pill
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isServiceEnabled) Color(0xFF10B981).copy(alpha = 0.16f) else Color(0xFFF59E0B).copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, if (isServiceEnabled) Color(0xFF10B981) else Color(0xFFF59E0B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isServiceEnabled) "Accessibility Service: Enabled" else "Accessibility Service: Not Enabled",
                            color = if (isServiceEnabled) Color(0xFF34D399) else Color(0xFFFBBF24),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (captureState.isCapturing) {
                            Text("LIVE", color = Color(0xFF34D399), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }

                if (!isServiceEnabled) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF0B0D12),
                        border = BorderStroke(0.8.dp, Color(0xFF23293A)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("One-time setup:", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "1. Android 13+ (APK install): tap Open App Info → ⋮ (top-right) → Allow restricted settings.",
                                fontSize = 11.sp,
                                color = Color(0xFF94A3B8)
                            )
                            Text(
                                "2. Tap Accessibility Settings → Downloaded apps → LedgeKit Swiggy Order Capture → ON.",
                                fontSize = 11.sp,
                                color = Color(0xFF94A3B8)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { SwiggyCaptureController.openAppInfoSettings(context) },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text("Open App Info", fontSize = 11.sp, maxLines = 1)
                                }
                                Button(
                                    onClick = { showAccessibilityDisclosure = true },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text("Accessibility", fontSize = 11.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                if (showAccessibilityDisclosure) {
                    AlertDialog(
                        onDismissRequest = { showAccessibilityDisclosure = false },
                        containerColor = Color(0xFF151922),
                        titleContentColor = Color.White,
                        textContentColor = Color(0xFFE2E8F0),
                        title = { Text("Accessibility Service Disclosure", fontWeight = FontWeight.Bold) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "LedgeKit uses Android's AccessibilityService API solely when you explicitly start a Swiggy Order Capture session.",
                                    fontSize = 13.sp
                                )
                                Text(
                                    "• Data read: Only visible Swiggy Past Orders cards (restaurant/store name, order total, date, and item titles) while you are inside the Swiggy app.",
                                    fontSize = 12.sp,
                                    color = Color(0xFFCBD5E1)
                                )
                                Text(
                                    "• Purpose: Automatically import your food & grocery order history into your local OrderVault ledger.",
                                    fontSize = 12.sp,
                                    color = Color(0xFFCBD5E1)
                                )
                                Text(
                                    "• Privacy & Sharing: All captured data stays 100% on your device (and your own optional Google Drive backup). Nothing is ever sent to third-party servers.",
                                    fontSize = 12.sp,
                                    color = Color(0xFF34D399)
                                )
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showAccessibilityDisclosure = false
                                    SwiggyCaptureController.openAccessibilitySettings(context)
                                }
                            ) {
                                Text("I Understand & Agree")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showAccessibilityDisclosure = false }) {
                                Text("Decline")
                            }
                        }
                    )
                }

                // Auto-scroll toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-scroll & tap 'View More'", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text("Turn off to scroll Swiggy manually while LedgeKit captures.", color = Color(0xFF94A3B8), fontSize = 11.sp)
                    }
                    Switch(
                        checked = captureState.autoScrollEnabled,
                        onCheckedChange = { SwiggyCaptureController.setAutoScrollEnabled(it) }
                    )
                }

                // Live status box
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF0B0D12),
                    border = BorderStroke(0.8.dp, Color(0xFF23293A)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(captureState.statusMessage, color = Color(0xFFA5B4FC), fontSize = 11.sp)
                        Text(
                            "Session: ${captureState.capturedThisSession} seen • +${captureState.newlyAddedThisSession} new • ${captureState.scrollSteps} scrolls",
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp
                        )
                    }
                }

                Text(
                    "Privacy: Strictly scoped to Swiggy only while capture is active. Ignores OTP/payment screens and all other apps. Data stays 100% on-device.",
                    fontSize = 10.sp,
                    color = Color(0xFF64748B)
                )
            }
        },
        confirmButton = {
            if (captureState.isCapturing) {
                Button(
                    onClick = { SwiggyCaptureController.stopCapture("Stopped by user") },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text("Stop Capture", fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    enabled = isServiceEnabled,
                    onClick = {
                        SwiggyCaptureController.startCapture()
                        val launched = SwiggyCaptureController.launchSwiggyApp(context)
                        if (launched) {
                            Toast.makeText(
                                context,
                                "Swiggy opened — go to Account → Past Orders to capture all orders.",
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            Toast.makeText(
                                context,
                                if (swiggyInstalled) "Capture started — open Swiggy → Account → Past Orders."
                                else "Capture started — Swiggy app not detected; open it manually if installed.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFC8019))
                ) {
                    Text("Start & Open Swiggy", fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = Color(0xFF94A3B8))
            }
        }
    )
}

private val OrderVaultPersistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun OrderVaultWebView(
    platform: VaultPlatform,
    onWebViewCreated: (WebView) -> Unit,
    onProgressChanged: (Int) -> Unit,
    onOrdersCaptured: (List<VaultOrder>, VaultMergeResult) -> Unit,
    onPurgeFailedOrderIds: (Set<String>) -> Unit = {},
    onSyncStatus: (String) -> Unit,
    onSyncFinished: (String) -> Unit
) {
    val currentPlatform by rememberUpdatedState(platform)
    val currentCallback by rememberUpdatedState(onOrdersCaptured)
    val currentPurgeFailed by rememberUpdatedState(onPurgeFailedOrderIds)
    val currentStatus by rememberUpdatedState(onSyncStatus)
    val currentFinished by rememberUpdatedState(onSyncFinished)
    val currentProgress by rememberUpdatedState(onProgressChanged)

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                cm.setAcceptThirdPartyCookies(this, true)
                settings.javaScriptEnabled = true
                settings.javaScriptCanOpenWindowsAutomatically = true
                settings.setSupportMultipleWindows(true)
                settings.domStorageEnabled = true
                settings.databaseEnabled = true
                // Hardened: no geolocation, no file/content access, no mixed content.
                settings.setGeolocationEnabled(false)
                settings.allowContentAccess = false
                settings.allowFileAccess = false
                settings.allowFileAccessFromFileURLs = false
                settings.allowUniversalAccessFromFileURLs = false
                settings.safeBrowsingEnabled = true
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.textZoom = 100
                settings.setSupportZoom(true)
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.userAgentString = if (shouldUseDesktopUa(platform)) DESKTOP_CHROME_UA else MOBILE_CHROME_UA

                val activeMainFrameUrl = java.util.concurrent.atomic.AtomicReference(platform.ordersUrl)
                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onApiResponse(url: String, body: String) {
                            val mainUrl = activeMainFrameUrl.get().orEmpty()
                            if (!isTrustedVaultOrigin(mainUrl)) {
                                AppLogger.vault("DROP untrusted mainFrame=$mainUrl for api=$url")
                                return
                            }
                            if (!isTrustedVaultOrigin(url)) {
                                AppLogger.vault("DROP untrusted apiUrl=$url")
                                return
                            }
                            if (body.length > 20_000_000) {
                                AppLogger.vault("DROP oversized (${body.length}B) api=$url")
                                return
                            }
                            val failedIds = mutableSetOf<String>()
                            val parsed = OrderVaultStore.extractOrdersFromJson(currentPlatform, body, url, failedIds)
                            if (failedIds.isNotEmpty()) {
                                val failedSnapshot = failedIds.toSet()
                                OrderVaultPersistScope.launch {
                                    OrderVaultStore.purgeOrdersSuspend(ctx.applicationContext, failedSnapshot)
                                }
                                post { currentPurgeFailed(failedSnapshot) }
                            }
                            if (parsed.isNotEmpty()) {
                                val platformLabel = currentPlatform.label
                                val bodyLen = body.length
                                val rejCount = failedIds.size
                                OrderVaultPersistScope.launch {
                                    val mergeRes = OrderVaultStore.mergeOrdersDetailedSuspend(ctx.applicationContext, parsed)
                                    AppLogger.vault("[$platformLabel] OK ${bodyLen}B -> parsed=${parsed.size}, new=${mergeRes.newlyAddedCount}, upd=${mergeRes.updatedCount}, rej=$rejCount | $url")
                                    post { currentCallback(parsed, mergeRes) }
                                }
                            } else {
                                val isOrderEndpoint = url.contains("/order", ignoreCase = true) ||
                                    url.contains("order_history", ignoreCase = true) ||
                                    url.contains("instamart", ignoreCase = true)
                                if (isOrderEndpoint) {
                                    val diag = runCatching {
                                        val trimmed = body.trim()
                                        if (trimmed.startsWith("{")) {
                                            val root = org.json.JSONObject(trimmed)
                                            val d = root.optJSONObject("data") ?: root.optJSONObject("response") ?: root
                                            val arr = d.optJSONArray("orders")
                                                ?: d.optJSONArray("order_details")
                                                ?: d.optJSONArray("dash_orders")
                                                ?: d.optJSONArray("items")
                                                ?: d.optJSONArray("snippets")
                                            val first = arr?.optJSONObject(0) ?: d
                                            val ks = mutableListOf<String>()
                                            val it = first.keys()
                                            while (it.hasNext() && ks.size < 12) ks.add(it.next())
                                            val snippet = first.toString().take(320)
                                            "keys=${ks.joinToString(",")} sample=$snippet"
                                        } else {
                                            "non-json=${trimmed.take(160)}"
                                        }
                                    }.getOrDefault("parse-err")
                                    AppLogger.vault("[${currentPlatform.label}] 0 PARSED (${body.length}B, rej=${failedIds.size}) | $url | $diag")
                                    if (url.contains("instamart", ignoreCase = true) && url.contains("/orders", ignoreCase = true)) {
                                        post { currentStatus("Instamart 0 parsed (rej=${failedIds.size}) - check Terminal in Settings") }
                                    }
                                }
                            }
                        }

                        @JavascriptInterface
                        fun onSyncStatus(msg: String) {
                            AppLogger.vault("STATUS [${currentPlatform.label}]: $msg")
                            post { currentStatus(msg) }
                        }

                        @JavascriptInterface
                        fun onSyncFinished(msg: String) {
                            AppLogger.vault("FINISHED [${currentPlatform.label}]: $msg")
                            post { currentFinished(msg) }
                        }
                    },
                    "OrderVaultBridge"
                )

                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        super.onProgressChanged(view, newProgress)
                        currentProgress(newProgress)
                    }

                    override fun onGeolocationPermissionsShowPrompt(
                        origin: String?,
                        callback: GeolocationPermissions.Callback?
                    ) {
                        // Never auto-grant location to web content.
                        callback?.invoke(origin, false, false)
                    }

                    override fun onCreateWindow(
                        view: WebView?,
                        isDialog: Boolean,
                        isUserGesture: Boolean,
                        resultMsg: Message?
                    ): Boolean {
                        val parentCtx = view?.context ?: return false
                        val dialog = Dialog(parentCtx, android.R.style.Theme_DeviceDefault_Light_NoActionBar)
                        val popupWebView = WebView(parentCtx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            val pcm = CookieManager.getInstance()
                            pcm.setAcceptCookie(true)
                            pcm.setAcceptThirdPartyCookies(this, true)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.setGeolocationEnabled(false)
                            settings.javaScriptCanOpenWindowsAutomatically = false
                            settings.setSupportMultipleWindows(false)
                            settings.allowContentAccess = false
                            settings.allowFileAccess = false
                            settings.safeBrowsingEnabled = true
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.textZoom = 100
                            settings.userAgentString = view.settings.userAgentString

                            webChromeClient = object : WebChromeClient() {
                                override fun onCloseWindow(window: WebView?) {
                                    CookieManager.getInstance().flush()
                                    if (dialog.isShowing) dialog.dismiss()
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    v: WebView?,
                                    req: WebResourceRequest?
                                ): Boolean {
                                    val u = req?.url?.toString() ?: return false
                                    // HTTPS only; block intent://, tel:, file:, etc.
                                    if (!u.startsWith("https://")) {
                                        return true
                                    }
                                    return false
                                }

                                override fun onPageFinished(v: WebView?, url: String?) {
                                    super.onPageFinished(v, url)
                                    CookieManager.getInstance().flush()
                                }
                            }
                        }
                        dialog.setContentView(popupWebView)
                        dialog.setOnDismissListener {
                            CookieManager.getInstance().flush()
                            popupWebView.destroy()
                        }
                        dialog.show()
                        val transport = resultMsg?.obj as? WebView.WebViewTransport
                        transport?.webView = popupWebView
                        resultMsg?.sendToTarget()
                        return true
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val url = request?.url?.toString() ?: return false
                        // HTTPS only; block intent://, tel:, file: and http downgrades.
                        if (!url.startsWith("https://")) {
                            return true
                        }
                        return false
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        super.onPageStarted(view, url, favicon)
                        if (!url.isNullOrBlank()) activeMainFrameUrl.set(url)
                        if (url != null && isTrustedVaultOrigin(url)) {
                            view?.evaluateJavascript(INTERCEPTOR_JS, null)
                        }
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        if (!url.isNullOrBlank()) {
                            activeMainFrameUrl.set(url)
                            AppLogger.vault("PAGE [${currentPlatform.label}]: $url")
                        }
                        CookieManager.getInstance().flush()
                        if (url != null && isTrustedVaultOrigin(url)) {
                            view?.evaluateJavascript(INTERCEPTOR_JS, null)
                        }
                        if (url != null && url.contains("swiggy.com/my-account", ignoreCase = true) &&
                            currentPlatform == VaultPlatform.INSTAMART
                        ) {
                            view?.postDelayed({
                                view.evaluateJavascript(
                                    "(function(){ const els=Array.from(document.querySelectorAll('div,button,span,a')); for(const el of els){ const t=(el.innerText||'').trim().toLowerCase(); if(t==='instamart & more'||t.startsWith('instamart &')){ el.click(); break; } } })();",
                                    null
                                )
                            }, 900L)
                        }
                        // Zomato: avoid dead /users/orders & /login 404s and auto-open Sign-In modal when logged out
                        if (url != null && url.contains("zomato.com", ignoreCase = true)) {
                            val cookies = CookieManager.getInstance().getCookie(url).orEmpty()
                            val isZomatoLoggedIn = cookies.contains("zat=") || cookies.contains("zhli=")
                            if (url.contains("/users/orders", ignoreCase = true) || url.contains("/login", ignoreCase = true)) {
                                val lastRedirect = (view?.tag as? Long) ?: 0L
                                val now = System.currentTimeMillis()
                                if (now - lastRedirect > 6000L) {
                                    view?.tag = now
                                    view?.post { view.loadUrl("https://www.zomato.com/") }
                                }
                            } else if (isZomatoLoggedIn) {
                                post { currentStatus("Zomato signed in! Tap 'Fetch All Orders' below.") }
                            } else {
                                post { currentStatus("Opening Zomato Sign-In…") }
                                view?.postDelayed({
                                    view.evaluateJavascript(
                                        """(function(){ try { const body = (document.body && document.body.innerText || '').toLowerCase(); if (body.includes('this is a 404 page')) { location.href = 'https://www.zomato.com/'; return; } if (document.querySelector('input[type="tel"], input[placeholder*="Phone" i], input[placeholder*="Email" i]')) return; const els = Array.from(document.querySelectorAll('a,button,span,li')); for (const el of els) { const t = (el.innerText || '').trim().toLowerCase(); if (t === 'log in' || t === 'login' || t === 'sign in') { el.click(); break; } } } catch(e) {} })();""",
                                        null
                                    )
                                }, 950L)
                            }
                        }

                        // Swiggy: recover automatically from mobile-web "We'll be back shortly / temporary glitch" screen
                        if (url != null && url.contains("swiggy.com", ignoreCase = true)) {
                            val cookies = CookieManager.getInstance().getCookie(url).orEmpty()
                            val isSwiggyLoggedIn = cookies.contains("_is_logged_in=1") || cookies.contains("user_id=")
                            view?.postDelayed({
                                view.evaluateJavascript(
                                    "(function(){ try { const t = (document.body && document.body.innerText || '').toLowerCase(); if (t.includes('temporary glitch') || t.includes('be back shortly')) return 'GLITCH'; return 'OK'; } catch(e) { return 'OK'; } })();"
                                ) { res ->
                                    val clean = res?.trim('"') ?: "OK"
                                    if (clean == "GLITCH") {
                                        val lastRetry = (view.tag as? Long) ?: 0L
                                        val now = System.currentTimeMillis()
                                        if (now - lastRetry > 8000L) {
                                            view.tag = now
                                            view.settings.userAgentString = DESKTOP_CHROME_UA
                                            post { currentStatus("Bypassing Swiggy web glitch… (or tap Swiggy App above)") }
                                            view.loadUrl("https://www.swiggy.com/")
                                        } else {
                                            post { currentStatus("Swiggy web glitched • Tap 'Swiggy App' above for reliable capture") }
                                        }
                                    } else if (!isSwiggyLoggedIn && (url.equals("https://www.swiggy.com/", ignoreCase = true) || url.equals("https://www.swiggy.com", ignoreCase = true))) {
                                        view.evaluateJavascript(
                                            "(function(){ try { const els = Array.from(document.querySelectorAll('a,button,span,div')); for (const el of els) { const t = (el.innerText || '').trim().toLowerCase(); if (t === 'sign in' || t === 'login') { el.click(); break; } } } catch(e) {} })();",
                                            null
                                        )
                                    }
                                }
                            }, 1000L)
                        }
                    }
                }

                loadUrl(initialVaultUrl(platform))
                onWebViewCreated(this)
            }
        },
        onRelease = { webView ->
            runCatching {
                webView.removeJavascriptInterface("OrderVaultBridge")
                webView.stopLoading()
                webView.destroy()
            }
        }
    )
}

@Composable
private fun UpwardPointerTriangle(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(width = 22.dp, height = 11.dp)) {
        val path = Path().apply {
            moveTo(size.width / 2f, 0f)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(path = path, color = color)
    }
}

@Composable
private fun OrderVaultGuideOverlay(
    orderCount: Int,
    onDismiss: () -> Unit,
    onOpenAnalyze: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "guideArrowBounce")
    val arrowOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "guideArrowOffset"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(10f)
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable { onDismiss() }
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .fillMaxWidth()
                .clickable(enabled = false) {},
            horizontalAlignment = Alignment.End
        ) {
            // Animated pointer aimed directly at the "Analyze" button in the TopAppBar
            Row(
                modifier = Modifier
                    .padding(end = 18.dp, top = arrowOffset.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = Color(0xFF10B981)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowUpward,
                            contentDescription = null,
                            tint = Color(0xFF052E16),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Analyze button is right here",
                            color = Color(0xFF052E16),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            UpwardPointerTriangle(
                color = Color(0xFF34D399),
                modifier = Modifier.padding(end = 26.dp, top = 2.dp)
            )

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF151925),
                border = BorderStroke(1.3.dp, Color(0xFF34D399)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "How OrderVault Works",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        IconButton(onClick = onDismiss, modifier = Modifier.size(26.dp)) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }

                    VaultGuideStepRow(
                        step = "1",
                        title = "Sign in to a delivery app",
                        body = "Pick Zomato, Swiggy, Zepto, or Blinkit below — or use Swiggy App for full native history."
                    )
                    VaultGuideStepRow(
                        step = "2",
                        title = "Tap 'Fetch All Orders'",
                        body = "LedgeKit automatically scrolls and saves your orders privately on your device (no cloud upload)."
                    )
                    VaultGuideStepRow(
                        step = "3",
                        title = "Tap 'Analyze' at top-right ↑",
                        body = "Once fetching finishes, switch to Analyze for Yearly Spend, Top Shops, Districts, Dish Tree, and Ledger Sync."
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, Color(0xFF334155))
                        ) {
                            Text("Got it", color = Color(0xFFE2E8F0), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (orderCount > 0) {
                            Button(
                                onClick = onOpenAnalyze,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                            ) {
                                Text("Open Analyze →", color = Color(0xFF052E16), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultGuideStepRow(step: String, title: String, body: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = CircleShape,
            color = Color(0xFF6366F1).copy(alpha = 0.25f),
            border = BorderStroke(1.dp, Color(0xFF818CF8)),
            modifier = Modifier.size(24.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(step, color = Color(0xFFA5B4FC), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(body, color = Color(0xFF94A3B8), fontSize = 11.sp, lineHeight = 15.sp)
        }
    }
}

@Composable
private fun AnalyzeReadyCoachmark(
    orderCount: Int,
    newCount: Int,
    onDismiss: () -> Unit,
    onOpenAnalyze: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "fetchDoneBounce")
    val bounceDp by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 600),
            repeatMode = RepeatMode.Reverse
        ),
        label = "fetchDoneBounceDp"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(10f)
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .widthIn(max = 310.dp)
                .padding(top = bounceDp.dp),
            horizontalAlignment = Alignment.End
        ) {
            UpwardPointerTriangle(
                color = Color(0xFF34D399),
                modifier = Modifier.padding(end = 26.dp)
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF13221F),
                border = BorderStroke(1.3.dp, Color(0xFF34D399)),
                shadowElevation = 10.dp
            ) {
                Column(
                    modifier = Modifier.padding(13.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF34D399),
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = if (newCount > 0) "Fetch Complete! (+$newCount new)" else "Fetch Complete!",
                                color = Color(0xFF6EE7B7),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(22.dp)) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss",
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    Text(
                        text = "$orderCount orders are ready. Tap Analyze right above ↑ to explore Yearly Spend, Top Shops, Districts & Dish Tree.",
                        color = Color(0xFFE2E8F0),
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Later", color = Color(0xFF94A3B8), fontSize = 12.sp)
                        }
                        Button(
                            onClick = onOpenAnalyze,
                            modifier = Modifier.weight(1.3f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text("Open Analyze →", color = Color(0xFF052E16), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
    }
}


private data class SyncWalkthroughStep(
    val title: String,
    val badgeLabel: String,
    val accent: Color,
    val icon: ImageVector,
    val whatItDoes: String,
    val tip: String
)

@Composable
private fun OrdersSyncWalkthroughOverlay(
    onDismiss: () -> Unit
) {
    val steps = remember {
        listOf(
            SyncWalkthroughStep(
                title = "Action Required Banner",
                badgeLabel = "Action Required • Review →",
                accent = Color(0xFFEF4444),
                icon = Icons.Default.Info,
                whatItDoes = "Appears when OrderVault finds orders that aren't linked to your ledger yet. Tap Review to Auto-Match them against existing expenses, Add New, or Dismiss.",
                tip = "Use Auto-Match first so old bank/UPI entries get rich item notes without creating duplicates."
            ),
            SyncWalkthroughStep(
                title = "Sync Controls",
                badgeLabel = "Controls",
                accent = Color(0xFF818CF8),
                icon = Icons.Default.Tune,
                whatItDoes = "Configure where and how orders sync: pick your target Wallet, choose Smart Auto-Category or a fixed category, set a Sync Start Date (or include all older orders), and toggle Auto-Sync.",
                tip = "Smart Auto-Category automatically routes food to Food & Dining and Instamart/Zepto/Blinkit to Home & Groceries."
            ),
            SyncWalkthroughStep(
                title = "Primary Sync Button",
                badgeLabel = "Sync New / Sync Selected",
                accent = Color(0xFF10B981),
                icon = Icons.Default.Sync,
                whatItDoes = "The main green button pushes orders into your ledger. If you ticked specific checkboxes below, it syncs only those (Sync Selected); otherwise it syncs all unsynced orders in your current filter and date range.",
                tip = "Already-synced or cancelled orders are skipped automatically."
            ),
            SyncWalkthroughStep(
                title = "Insert Last 2 Years",
                badgeLabel = "Insert Last 2 Years",
                accent = Color(0xFF38BDF8),
                icon = Icons.Default.CloudDownload,
                whatItDoes = "One-tap shortcut to add every unsynced order from the past 2 years straight into your chosen wallet, even if your Sync Start Date in Controls is newer.",
                tip = "Great right after your first big Swiggy or Zomato history fetch."
            ),
            SyncWalkthroughStep(
                title = "2+ Yr Old Buttons",
                badgeLabel = "Fix 2+ Yr Old  •  Insert 2+ Yr Old",
                accent = Color(0xFF38BDF8),
                icon = Icons.Default.Build,
                whatItDoes = "Handles historical orders older than 2 years. 'Fix 2+ Yr Old' matches them to existing old ledger transactions and updates their notes; 'Insert 2+ Yr Old' adds remaining unmatched old orders as new transactions.",
                tip = "Run 'Fix 2+ Yr Old' before 'Insert 2+ Yr Old' if you already imported old Cashew history."
            ),
            SyncWalkthroughStep(
                title = "Fix Synced & Undo Synced",
                badgeLabel = "Fix Synced  •  Undo Synced",
                accent = Color(0xFFF59E0B),
                icon = Icons.Default.Build,
                whatItDoes = "Shown once you have synced orders in your ledger. 'Fix Synced' repairs titles, notes, and smart categories on existing OrderVault transactions. 'Undo Synced' removes OrderVault-synced transactions from your ledger so you can re-sync cleanly.",
                tip = "Undo Synced only removes OrderVault-created ledger entries—your captured vault orders stay safe."
            ),
            SyncWalkthroughStep(
                title = "Checkboxes, Select All & Clear",
                badgeLabel = "☐ Unsynced  vs  • Synced",
                accent = Color(0xFFA78BFA),
                icon = Icons.Default.CheckCircle,
                whatItDoes = "Checkboxes appear ONLY on unsynced orders. Rows marked '• Synced' have no checkbox because they're already in your ledger (locked to prevent duplicates). Tap any unsynced row or 'Select All' to pick orders, or 'Clear' to deselect.",
                tip = "Filter by a single platform first, then tap Select All to bulk-sync just that app."
            ),
            SyncWalkthroughStep(
                title = "CSV, JSON & Clear Vault",
                badgeLabel = "CSV  •  JSON  •  Trash",
                accent = Color(0xFF60A5FA),
                icon = Icons.Default.Download,
                whatItDoes = "Export the currently filtered orders to a CSV spreadsheet or JSON backup file. The red Trash icon clears saved OrderVault cache only (it does not delete transactions already in your ledger).",
                tip = "Exports respect your active platform filter and search query."
            ),
            SyncWalkthroughStep(
                title = "Platform Filters, Sort & Search",
                badgeLabel = "Filter  •  Sort  •  Search",
                accent = Color(0xFF34D399),
                icon = Icons.Default.Search,
                whatItDoes = "Filter orders by All, Zomato, Swiggy, Instamart, Zepto, or Blinkit; sort by Date (Newest/Oldest) or Amount (High/Low); and search by restaurant, dish name, or city.",
                tip = "The Total Spend, Avg Order, and primary Sync button all adapt to your active filter."
            )
        )
    }
    var stepIndex by remember { mutableIntStateOf(0) }
    var showAllMode by remember { mutableStateOf(false) }
    val current = steps[stepIndex]

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(12f)
            .background(Color.Black.copy(alpha = 0.78f))
            .clickable { onDismiss() }
            .padding(horizontal = 14.dp, vertical = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF141824),
            border = BorderStroke(1.2.dp, Color(0xFF34D399).copy(alpha = 0.75f)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Orders & Sync Walkthrough",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = if (showAllMode) "All ${steps.size} buttons & controls" else "Step ${stepIndex + 1} of ${steps.size}",
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = Color(0xFF1E2436),
                            border = BorderStroke(0.8.dp, Color(0xFF334155)),
                            modifier = Modifier.clickable { showAllMode = !showAllMode }
                        ) {
                            Text(
                                text = if (showAllMode) "Tour View" else "View All",
                                color = Color(0xFF6EE7B7),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(26.dp)) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }

                if (!showAllMode) {
                    // Progress bar segments
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        steps.indices.forEach { idx ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(
                                        when {
                                            idx == stepIndex -> Color(0xFF34D399)
                                            idx < stepIndex -> Color(0xFF34D399).copy(alpha = 0.45f)
                                            else -> Color(0xFF262D40)
                                        }
                                    )
                                    .clickable { stepIndex = idx }
                            )
                        }
                    }

                    // Active Step Card
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF1B2132),
                        border = BorderStroke(1.dp, current.accent.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Visual button badge preview
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = current.accent.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, current.accent.copy(alpha = 0.65f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = current.icon,
                                        contentDescription = null,
                                        tint = current.accent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = current.badgeLabel,
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Text(
                                text = current.title,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = current.whatItDoes,
                                color = Color(0xFFCBD5E1),
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp
                            )

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF111827),
                                border = BorderStroke(0.7.dp, Color(0xFF263044)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Tip: ${current.tip}",
                                    color = Color(0xFF93C5FD),
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    // Footer navigation
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (stepIndex > 0) stepIndex-- else onDismiss()
                            },
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, Color(0xFF334155))
                        ) {
                            Text(
                                text = if (stepIndex > 0) "← Back" else "Skip",
                                color = Color(0xFFE2E8F0),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Button(
                            onClick = {
                                if (stepIndex < steps.lastIndex) stepIndex++ else onDismiss()
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                        ) {
                            Text(
                                text = if (stepIndex < steps.lastIndex) "Next →" else "Got it ✓",
                                color = Color(0xFF052E16),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                } else {
                    // Scrollable cheat-sheet of all 9 buttons
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        steps.forEachIndexed { idx, step ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF1B2132),
                                border = BorderStroke(0.8.dp, step.accent.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        stepIndex = idx
                                        showAllMode = false
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.padding(11.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = step.icon,
                                            contentDescription = null,
                                            tint = step.accent,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "${idx + 1}. ${step.badgeLabel}",
                                            color = Color.White,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = step.whatItDoes,
                                        color = Color(0xFF94A3B8),
                                        fontSize = 11.5.sp,
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                    ) {
                        Text("Got it ✓", color = Color(0xFF052E16), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}
