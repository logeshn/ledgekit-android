package com.ledgekit.app.ui.screens

import android.webkit.CookieManager
import android.webkit.WebStorage
import com.ledgekit.app.data.VaultOrder
import com.ledgekit.app.data.VaultPlatform
import java.net.URI

internal enum class VaultSortMode(val label: String) {
    DATE_DESC("Date: Newest"),
    DATE_ASC("Date: Oldest"),
    AMOUNT_DESC("Amount: High"),
    AMOUNT_ASC("Amount: Low")
}

internal const val MOBILE_CHROME_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
internal const val DESKTOP_CHROME_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

/** Hosts allowed to feed the OrderVault JS bridge. Everything else is dropped. */
internal val TRUSTED_VAULT_HOSTS = listOf(
    "swiggy.com", "zomato.com", "zeptonow.com", "zepto.com", "zepto.co.in", "blinkit.com",
    "instamart.in", "instamart.com", "flipkart.com", "amazon.in", "amazon.com", "bigbasket.com", "zetaapps.in", "pluxee.in", "zeta.in", "sodexobrs.com"
)

internal fun extractUrlScheme(url: String): String? =
    runCatching { URI(url).scheme?.lowercase() }.getOrNull()
        ?: runCatching { android.net.Uri.parse(url).scheme?.lowercase() }.getOrNull()

internal fun extractUrlHost(url: String): String? =
    runCatching { URI(url).host?.lowercase() }.getOrNull()
        ?: runCatching { android.net.Uri.parse(url).host?.lowercase() }.getOrNull()

internal fun hostMatchesDomain(host: String, domain: String): Boolean {
    val normalizedHost = host.trim().lowercase()
    val normalizedDomain = domain.trim().lowercase().removePrefix(".")
    if (normalizedHost.isEmpty() || normalizedDomain.isEmpty()) return false
    return normalizedHost == normalizedDomain || normalizedHost.endsWith(".$normalizedDomain")
}

internal fun platformDomains(platform: VaultPlatform): List<String> = when (platform) {
    VaultPlatform.ZOMATO -> listOf("zomato.com")
    VaultPlatform.SWIGGY -> listOf("swiggy.com")
    VaultPlatform.INSTAMART -> listOf("instamart.in", "instamart.com", "swiggy.com")
    VaultPlatform.ZEPTO -> listOf("zeptonow.com", "zepto.com", "zepto.co.in")
    VaultPlatform.BLINKIT -> listOf("blinkit.com")
    VaultPlatform.AMAZON -> listOf("amazon.in", "amazon.com")
    VaultPlatform.FLIPKART -> listOf("flipkart.com")
    VaultPlatform.BIGBASKET -> listOf("bigbasket.com")
    VaultPlatform.PLUXEE -> listOf("zetaapps.in", "pluxee.in", "zeta.in", "sodexobrs.com")
}

internal fun isTrustedVaultOrigin(url: String): Boolean {
    if (!"https".equals(extractUrlScheme(url), ignoreCase = true)) return false
    val host = extractUrlHost(url) ?: return false
    return TRUSTED_VAULT_HOSTS.any { trusted -> hostMatchesDomain(host, trusted) }
}

internal fun swiggyAccountStatementUrl(platform: VaultPlatform): String? = when (platform) {
    VaultPlatform.SWIGGY -> "https://webviews.swiggy.com/my-account/account-statement/"
    VaultPlatform.INSTAMART -> "https://webviews.swiggy.com/my-account/account-statement/?business_line=dash"
    else -> null
}

internal fun shouldUseDesktopUa(platform: VaultPlatform): Boolean =
    platform == VaultPlatform.ZOMATO || platform == VaultPlatform.SWIGGY

internal fun initialVaultUrl(platform: VaultPlatform): String {
    return when (platform) {
        VaultPlatform.ZOMATO -> "https://www.zomato.com/restaurants"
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
        VaultPlatform.INSTAMART -> {
            val imCookies = runCatching {
                CookieManager.getInstance().getCookie("https://instamart.in").orEmpty()
            }.getOrDefault("")
            val swiggyCookies = runCatching {
                CookieManager.getInstance().getCookie("https://www.swiggy.com").orEmpty()
            }.getOrDefault("")
            when {
                imCookies.contains("_is_logged_in=1") ||
                    imCookies.contains("user_id=") ||
                    imCookies.contains("sid=") ||
                    imCookies.contains("_session_tid=") -> "https://instamart.in/orders"
                swiggyCookies.contains("_is_logged_in=1") ||
                    swiggyCookies.contains("user_id=") -> "https://www.swiggy.com/my-account"
                else -> "https://instamart.in/"
            }
        }
        else -> platform.ordersUrl
    }
}

internal fun isPlatformUrlMatch(platform: VaultPlatform, url: String): Boolean {
    val scheme = extractUrlScheme(url) ?: return false
    if (scheme != "https" && scheme != "http") return false
    val host = extractUrlHost(url) ?: return false
    return platformDomains(platform).any { domain -> hostMatchesDomain(host, domain) }
}

internal fun buildCookieExpirySetHeaders(cookieHeader: String, domain: String): List<String> {
    val normalizedDomain = domain.trim().lowercase().removePrefix(".")
    if (cookieHeader.isBlank() || normalizedDomain.isEmpty()) return emptyList()
    val names = cookieHeader.split(";")
        .mapNotNull { part ->
            val eqIdx = part.indexOf('=')
            val rawName = if (eqIdx > 0) part.substring(0, eqIdx) else part
            rawName.trim().takeIf { it.isNotEmpty() }
        }
        .distinct()
    val headers = mutableListOf<String>()
    for (name in names) {
        headers.add("$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/")
        headers.add("$name=; Domain=.$normalizedDomain; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/")
    }
    return headers
}

/**
 * Clears cookies and WebStorage origins ONLY for [platform]'s domains so switching
 * accounts on one app does not sign out the user's other OrderVault platforms.
 */
internal fun clearPlatformWebSession(platform: VaultPlatform, onDone: () -> Unit = {}) {
    val cm = CookieManager.getInstance()
    for (domain in platformDomains(platform)) {
        val origins = listOf("https://$domain", "https://www.$domain")
        for (origin in origins) {
            runCatching { WebStorage.getInstance().deleteOrigin(origin) }
            val existing = runCatching { cm.getCookie(origin).orEmpty() }.getOrDefault("")
            for (expiryHeader in buildCookieExpirySetHeaders(existing, domain)) {
                runCatching { cm.setCookie(origin, expiryHeader) }
            }
        }
    }
    runCatching { cm.flush() }
    onDone()
}

internal const val INTERCEPTOR_JS = """
(function() {
  if (window.__orderVaultHooked) return;
  window.__orderVaultHooked = true;
  const urlRe = /order|history|statement|dapi|mapi|instamart|dash|webroutes|checkout|layout|consumer|account|graphql|bff|transaction|txn|passbook|ledger|payment|activity|spend|wallet|card|zeta|pluxee|sodexo|benefit|feed/i;
  const resolveUrl = raw => {
    try { return new URL(raw, location.href).href; } catch (e) { return String(raw || ''); }
  };
  const recordOrderUrl = absUrl => {
    if (/(\/order\/all|\/dash\/|\/instamart\/|order_type=|\/orders?(?:\?|$|\/)|order\/history|account\/orders|account-statement)/i.test(absUrl)) {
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

internal fun extractKnownPlatformOrderIds(
    platform: VaultPlatform,
    orders: List<VaultOrder>,
    limit: Int = 2500
): Set<String> {
    if (orders.isEmpty()) return emptySet()
    val prefix = "${platform.name}_"
    val out = LinkedHashSet<String>()
    orders
        .asSequence()
        .filter { o ->
            o.platform.equals(platform.label, ignoreCase = true) ||
                o.platform.equals(platform.name, ignoreCase = true) ||
                o.id.startsWith(prefix, ignoreCase = true)
        }
        .sortedByDescending { it.dateMillis }
        .take(limit)
        .forEach { o ->
            val rawId = o.id.trim()
            if (rawId.isNotEmpty()) {
                out.add(rawId)
                if (rawId.startsWith(prefix, ignoreCase = true)) {
                    val stripped = rawId.substring(prefix.length).trim()
                    if (stripped.isNotEmpty()) out.add(stripped)
                }
                if (platform == VaultPlatform.INSTAMART && rawId.startsWith("SWIGGY_", ignoreCase = true)) {
                    val stripped = rawId.substring("SWIGGY_".length).trim()
                    if (stripped.isNotEmpty()) out.add(stripped)
                }
            }
        }
    return out
}

private fun encodeJsStringArray(values: Collection<String>): String {
    if (values.isEmpty()) return "[]"
    return values.joinToString(prefix = "[", postfix = "]") { v ->
        val escaped = v
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "")
            .replace("\r", "")
        "\"$escaped\""
    }
}

internal fun buildFetchAllJs(
    platform: VaultPlatform,
    knownOrderIds: Set<String> = emptySet(),
    fullSync: Boolean = false
): String {
    val incremental = !fullSync && knownOrderIds.isNotEmpty()
    val knownIdsLiteral = if (incremental) encodeJsStringArray(knownOrderIds) else "[]"
    val instamartFirstCount = if (incremental) 25 else 10000
    return """
(async function() {
  window.__ovStop = false;
  window.__ovCaughtUp = false;
  const incremental = $incremental;
  const knownIds = new Set($knownIdsLiteral);
  const extractObjOrderId = o => {
    if (!o || typeof o !== 'object') return '';
    const raw = o.order_id || o.orderId || o.order_job_id || o.job_id || o.dash_order_id ||
      (o.order_details && (o.order_details.order_id || o.order_details.orderId)) || o.id || '';
    return String(raw || '').trim();
  };
  const isKnownOrderId = rawId => {
    if (!rawId) return false;
    const s = String(rawId).trim();
    return knownIds.has(s) || knownIds.has('${platform.name}_' + s);
  };
  const checkPageCaughtUp = ids => {
    if (!incremental || !ids || !ids.length) return false;
    let knownHits = 0;
    for (const id of ids) {
      if (isKnownOrderId(id)) knownHits++;
    }
    if (knownHits >= 2 || (ids.length === 1 && knownHits === 1) || (knownHits > 0 && knownHits === ids.length)) {
      window.__ovCaughtUp = true;
      return true;
    }
    return false;
  };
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
      if (checkPageCaughtUp(orders.map(extractObjOrderId))) {
        report(label + ': caught up at page ' + page + ' (' + totalOrders + ' checked)');
        break;
      }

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
      const bulkUrl = origin + '/api/instamart/orders?order_type=DASH&count=$instamartFirstCount&from_time=' + nowMs;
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
            apiSucceeded = true;
            const caughtUpBulk = checkPageCaughtUp(orders.map(extractObjOrderId));
            if (!incremental || caughtUpBulk || orders.length < $instamartFirstCount) {
              gotBulk = true;
              report(caughtUpBulk
                ? ('Instamart: caught up (' + orders.length + ' recent checked)')
                : ('Instamart: captured ' + orders.length + ' orders'));
            }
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
          if (checkPageCaughtUp(orders.map(extractObjOrderId))) {
            report('Instamart: caught up at page ' + page + ' (' + total + ' checked)');
            break;
          }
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
      if ('${platform.name}' === 'INSTAMART') {
        report('Fetching Instamart orders via Swiggy...');
        const dashRes = await paginateSwiggyEndpoint('https://www.swiggy.com/dapi/order/all?order_type=DASH', 'Instamart', true);
        if (!dashRes.ok && !window.__ovStop) {
          const mRes = await paginateSwiggyEndpoint('https://www.swiggy.com/mapi/order/all?order_type=DASH', 'Instamart', true);
          if (!mRes.ok && !window.__ovStop) {
            await paginateSwiggyEndpoint('https://www.swiggy.com/dapi/order/all', 'Instamart', false);
          }
        }
      } else {
        report('Fetching Swiggy Food orders...');
        const foodRes = await paginateSwiggyEndpoint('https://www.swiggy.com/dapi/order/all', 'Swiggy Food', true);
        if (!foodRes.ok && !window.__ovStop) {
          await paginateSwiggyEndpoint('https://www.swiggy.com/mapi/order/all', 'Swiggy Food', true);
        }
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
            // Resolve logged-in Zomato /users/<slug>/ordering path dynamically
            let orderingPath = '/users/orders';
            try {
              const pathMatch = (location.pathname || '').match(/^(\/users\/[^\/]+)/i);
              if (pathMatch && pathMatch[1]) {
                orderingPath = pathMatch[1] + '/ordering';
              } else {
                const userLink = Array.from(document.querySelectorAll('a[href*="/users/"]'))
                  .map(a => a.getAttribute('href') || '')
                  .find(h => /\/users\/[a-z0-9_-]+-\d+/i.test(h));
                if (userLink) {
                  const lm = userLink.match(/(\/users\/[^\/?#]+)/i);
                  if (lm && lm[1]) orderingPath = lm[1] + '/ordering';
                }
              }
            } catch (e) {}
            const fbUrl = 'https://www.zomato.com/webroutes/getPage?page_url=' + encodeURIComponent(orderingPath);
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
        if (checkPageCaughtUp(orderKeys)) {
          report('Zomato: caught up at page ' + page + ' (' + totalFound + ' checked)');
          break;
        }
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
        for (let p = 2; p <= 80 && !window.__ovStop && !window.__ovCaughtUp; p++) {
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
          for (let page = 1; page <= 40 && nextUrl && !seenBlinkit.has(nextUrl) && !window.__ovStop && !window.__ovCaughtUp; page++) {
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
    } else if (host.includes('zetaapps.in') || host.includes('pluxee.in') || host.includes('zeta.in') || host.includes('sodexobrs.com')) {
      report('Scanning Pluxee Passbook...');
      const curYear = new Date().getFullYear();
      const monthHeaderRe = /\b(January|February|March|April|May|June|July|August|September|October|November|December)\s+(20\d{2})\b/i;
      const dateRe = /\b(\d{1,2}[-/\s](?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*,?(?:[-/\s]20\d{2})?|(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+\d{1,2}(?:,?\s+20\d{2})?|\d{1,2}[-/]\d{1,2}[-/]20\d{2}|\d{4}-\d{2}-\d{2}|Today|Yesterday)\b/i;
      const timeRe = /\b(\d{1,2}:\d{2}\s*(?:am|pm)?)\b/i;
      const amtRe = /(?:[-−–+]\s*)?(?:₹|Rs\.?|INR)\s*([0-9,]+(?:\.[0-9]{1,2})?)/i;

      const collectDocs = () => {
        const docs = [document];
        try {
          for (const fr of Array.from(document.querySelectorAll('iframe'))) {
            try {
              if (fr.contentDocument && fr.contentDocument.body) docs.push(fr.contentDocument);
            } catch (e) {}
          }
        } catch (e) {}
        return docs;
      };

      const queryAllDeep = (root, selector) => {
        const out = [];
        const walk = (node) => {
          if (!node || !node.querySelectorAll) return;
          for (const el of Array.from(node.querySelectorAll(selector))) out.push(el);
          for (const el of Array.from(node.querySelectorAll('*'))) {
            if (el.shadowRoot) walk(el.shadowRoot);
          }
        };
        walk(root);
        return out;
      };

      const isPassbookOpen = () => {
        for (const d of collectDocs()) {
          const bodyTxt = (d.body && d.body.innerText) || '';
          if (/\bPassbook\b/i.test(bodyTxt) || (/\bSpends\b/i.test(bodyTxt) && /\bReceived\b/i.test(bodyTxt))) {
            return true;
          }
        }
        return false;
      };

      if (!isPassbookOpen()) {
        for (const d of collectDocs()) {
          const btns = queryAllDeep(d, 'button, a, [role="button"], div');
          const txnBtn = btns.find(b => {
            const t = (b.innerText || '').replace(/\s+/g, ' ').trim();
            return /^Transactions$/i.test(t) && b.children.length <= 4;
          });
          if (txnBtn) {
            report('Opening Pluxee Passbook...');
            try { txnBtn.click(); } catch (e) {}
            await sleep(1800);
            break;
          }
        }
      }

      const normalizePlxDate = (rawDate, rawTime, sectionYear) => {
        if (!rawDate) return '';
        let t = rawDate.trim().replace(/,\s*$/, '');
        if (/^today$/i.test(t)) {
          t = new Date().toISOString().slice(0, 10);
        } else if (/^yesterday$/i.test(t)) {
          t = new Date(Date.now() - 86400000).toISOString().slice(0, 10);
        } else if (!/\b20\d{2}\b/.test(t) && /(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)/i.test(t)) {
          t = t + ', ' + (sectionYear || curYear);
        }
        return rawTime ? (t + ' ' + rawTime.trim()) : t;
      };

      const scrapePluxeeDom = () => {
        const rows = [];
        const seenIds = new Set();
        for (const d of collectDocs()) {
          const allNodes = queryAllDeep(d, 'tr, li, article, [role="row"], [role="listitem"], div, section, h1, h2, h3, h4, p');
          let activeYear = curYear;
          const matched = [];
          for (const el of allNodes) {
            if (el.children.length > 14) continue;
            const txt = (el.innerText || '').replace(/\s+/g, ' ').trim();
            if (txt.length < 6 || txt.length > 340) continue;
            if (txt.length < 32 && monthHeaderRe.test(txt) && !amtRe.test(txt)) {
              const mh = txt.match(monthHeaderRe);
              if (mh) activeYear = parseInt(mh[2], 10) || curYear;
              continue;
            }
            const amtM = txt.match(amtRe);
            if (!amtM) continue;
            const txtNoAmt = txt.replace(amtRe, ' ');
            const dateM = txtNoAmt.match(dateRe);
            // Always require a transaction date so Meal Card balance widgets are never scraped
            if (!dateM) continue;
            matched.push({ el, txt, amtM, dateM, year: activeYear });
          }
          const leafMatches = matched.filter(m => !matched.some(o => o.el !== m.el && m.el.contains(o.el)));
          for (const { txt, amtM, dateM, year } of leafMatches) {
            if (/\b(?:available\s+balance|card\s+details|total\s+balance)\b/i.test(txt)) continue;
            const hasPlus = /\+\s*(?:₹|Rs\.?|INR)/i.test(txt);
            const isCredit = hasPlus || (/\b(?:credited|received|reload|top[\s-]?up|refund|cashback|cr)\b/i.test(txt) && !/\b(?:debited|spent|paid|dr)\b/i.test(txt) && !/[-−–]\s*(?:₹|Rs\.?|INR)/i.test(txt));
            const isFailed = /\b(?:failed|declined|cancelled|rejected|reversed)\b/i.test(txt);
            if (isCredit || isFailed) continue;
            const amtNum = parseFloat(amtM[1].replace(/,/g, ''));
            if (!amtNum || amtNum <= 0 || amtNum > 500000) continue;
            const rawDate = dateM[1];
            const timeM = txt.match(timeRe);
            const normDate = normalizePlxDate(rawDate, timeM ? timeM[1] : '', year);
            if (!normDate) continue;
            const beforeAmt = (txt.split(amtRe)[0] || txt)
              .replace(/[-−–+]\s*$/, '');
            const merchant = beforeAmt
              .replace(dateRe, '')
              .replace(timeRe, '')
              .replace(/\b(?:report\s+fraud|debit|debited|spend|spent|paid\s+to|paid|success|completed|meal\s*card|fuel\s*card|gift\s*card|food\s*wallet|pluxee)\b/gi, '')
              .replace(/^[\s|•:,–−-]+|[\s|•:,–−-]+$/g, '')
              .replace(/[\s|•:-]{2,}/g, ' ')
              .trim() || 'Pluxee Spend';
            const id = 'PLX_DOM_' + normDate.replace(/[^a-z0-9]/gi, '') + '_' + Math.round(amtNum * 100) + '_' + merchant.slice(0, 18).replace(/[^a-z0-9]/gi, '');
            if (seenIds.has(id)) continue;
            seenIds.add(id);
            rows.push({
              transactionId: id,
              merchantName: merchant.slice(0, 64),
              amount: amtNum,
              transactionType: 'DEBIT',
              benefitName: /fuel/i.test(txt) ? 'Fuel Card' : (/gift/i.test(txt) ? 'Gift Card' : 'Meal Card'),
              status: 'SUCCESS',
              transactionDate: normDate
            });
          }
        }
        return rows;
      };
      const scrollContainers = () => {
        for (const d of collectDocs()) {
          try {
            const win = d.defaultView;
            if (win) win.scrollTo(0, d.body ? d.body.scrollHeight : 0);
          } catch (e) {}
          const els = queryAllDeep(d, 'main, section, div, ul');
          for (const el of els) {
            if (el.scrollHeight > el.clientHeight + 40 && el.clientHeight > 160) {
              const st = (d.defaultView || window).getComputedStyle(el);
              if (st.overflowY === 'auto' || st.overflowY === 'scroll') {
                el.scrollTop = el.scrollHeight;
              }
            }
          }
        }
      };
      let totalFound = 0;
      let idleRounds = 0;
      for (let i = 0; i < 18 && !window.__ovStop && !window.__ovCaughtUp; i++) {
        const found = scrapePluxeeDom();
        if (found.length > 0) {
          apiSucceeded = true;
          sendBody(location.href, JSON.stringify({ transactions: found }));
          if (found.length > totalFound) {
            totalFound = found.length;
            idleRounds = 0;
            report('Pluxee: captured ' + totalFound + ' transactions...');
          } else {
            idleRounds++;
          }
          if (checkPageCaughtUp(found.map(x => x.transactionId))) {
            report('Pluxee: caught up with saved transactions');
            break;
          }
        } else {
          idleRounds++;
        }
        scrollContainers();
        await sleep(900);
        if (idleRounds >= 3 && i >= 2) break;
      }
      report(totalFound > 0 ? ('Pluxee scan complete (' + totalFound + ' found)') : 'Pluxee: open Passbook / Transactions and tap Fetch Pluxee');
    }
  } catch (e) {
    report('Switching to auto-scroll...');
  }

  if (!apiSucceeded && !window.__ovStop) {
    report('Loading older ${platform.label} orders...');
    let idleRounds = 0;
    let lastHeight = 0;
    for (let step = 1; step <= 80 && !window.__ovStop && !window.__ovCaughtUp; step++) {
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
        if (idleRounds >= 2) break;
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
    const doneMsg = window.__ovCaughtUp
      ? 'Caught up (new orders synced)'
      : (window.__ovStop ? 'Stopped' : 'Sync complete');
    window.OrderVaultBridge.onSyncFinished(doneMsg);
  }
})();
"""
}

