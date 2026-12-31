/* Demu 数据后台 · 多产品统一入口
 * 路由：
 *   POST /api/collect              各产品上报（product 字段区分）
 *   GET  /api/verify               粉丝校验（自实现，读本库 fans 表）
 *   POST /api/auth/login|logout    账号登录
 *   GET  /api/auth/me              当前登录账号
 *   POST /api/auth/password        改密码
 *   GET  /admin                    后台页面
 *   GET  /api/admin/*              数据接口（登录态鉴权）
 *
 * 权限：super 可看全部产品 + 管账号 + 刷新名单；admin 只看被授权产品的数据。
 */

const PRODUCT_NAME = {
  hyperflow: 'HyperFlow',
  hyperisland: '录屏项目',
  demusteps: 'DemuSteps',
  demuconnect: 'DemuConnect',
};

const SESSION_DAYS = 7;
const PBKDF2_ITERS = 100000;

export default {
  async scheduled(event, env) {
    try { await refreshFansInternal(env); } catch (e) {}
  },

  async fetch(req, env) {
    const url = new URL(req.url);
    const path = url.pathname;
    if (req.method === 'OPTIONS') return new Response(null, { headers: cors() });

    // ---- 公开接口
    if (path === '/api/collect') {
      if (req.method !== 'POST') return json({ ok: false, error: 'POST only' }, 405);
      return collect(req, env);
    }
    if (path === '/api/verify') return verify(req, env);

    // ---- 登录
    if (path === '/api/auth/login' && req.method === 'POST') return login(req, env);
    if (path === '/api/auth/logout' && req.method === 'POST') return logout(req, env);
    if (path === '/api/auth/me') return withUser(req, env, (u) => json({ ok: true, user: pubUser(u) }));
    if (path === '/api/auth/password' && req.method === 'POST') return withUser(req, env, (u) => changePassword(req, env, u));

    // ---- 后台数据（需登录）
    if (path === '/api/admin/overview') return withUser(req, env, (u) => overview(env, url, u));
    if (path === '/api/admin/devices') return withUser(req, env, (u) => devices(env, url, u));
    if (path === '/api/admin/events') return withUser(req, env, (u) => events(env, url, u));
    if (path === '/api/admin/products') return withUser(req, env, (u) => products(env, u));
    if (path === '/api/admin/users') return withUser(req, env, (u) => endUsers(env, url, u));
    if (path === '/api/admin/fans') return withUser(req, env, (u) => fansList(env, url, u));
    if (path === '/api/admin/fans/refresh' && req.method === 'POST')
      return withUser(req, env, (u) => refreshFans(env, u));
    if (path === '/api/admin/accounts') {
      return withUser(req, env, (u) => accounts(req, env, url, u));
    }

    if (path === '/admin' || path === '/') return html();
    return json({ ok: false, error: 'not found' }, 404);
  },
};

function cors() {
  return {
    'access-control-allow-origin': '*',
    'access-control-allow-headers': 'content-type',
    'access-control-allow-methods': 'GET,POST,OPTIONS',
  };
}
function json(obj, status = 200, extra = {}) {
  return new Response(JSON.stringify(obj), {
    status,
    headers: { 'content-type': 'application/json; charset=utf-8', ...cors(), ...extra },
  });
}

/* ---------------- 上报 ---------------- */
async function collect(req, env) {
  let body;
  try {
    body = await req.json();
  } catch {
    return json({ ok: false, error: 'invalid json' }, 400);
  }
  if (!body || typeof body !== 'object') return json({ ok: false, error: 'invalid body' }, 400);

  const product = String(body.product || body.app || '').trim().toLowerCase();
  const deviceId = String(body.androidId || body.deviceId || body.device || body.fingerprint || '').trim();
  if (!product || product === 'unknown') return json({ ok: false, error: 'missing product' }, 400);
  if (!deviceId) return json({ ok: false, error: 'missing device id' }, 400);

  const event = String(body.event || 'ping').slice(0, 40);
  const ts = Number(body.ts) > 0 ? Number(body.ts) : Date.now();
  const id = `${ts}-${Math.random().toString(16).slice(2, 10)}`;
  const ip = req.headers.get('cf-connecting-ip') || '';
  const ua = (req.headers.get('user-agent') || '').slice(0, 300);

  const g = (k) => (body[k] == null ? null : String(body[k]).slice(0, 200));
  const n = (k) => (Number.isFinite(Number(body[k])) ? Number(body[k]) : null);

  await env.DB.prepare(
    `INSERT INTO events (id,product,event,ts,device_id,brand,model,manufacturer,android,sdk,os_version,kernel,
      version_name,version_code,fingerprint,abi,locale,uid,name,ip,ua,raw)
     VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)`
  )
    .bind(
      id, product, event, ts, deviceId,
      g('brand'), g('model'), g('manufacturer'), g('android'), n('sdk'), g('osVersion'), g('kernel'),
      g('versionName'), n('versionCode'), g('fingerprint'), g('abi'), g('locale'),
      g('coolapkUid') || g('uid'), g('coolapkName') || g('name'),
      ip, ua, JSON.stringify(body).slice(0, 4000)
    )
    .run();

  await env.DB.prepare(
    `INSERT INTO devices (product,device_id,first_seen,last_seen,brand,model,android,sdk,os_version,kernel,
      version_name,version_code,uid,name,events_count)
     VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,1)
     ON CONFLICT(product,device_id) DO UPDATE SET
       last_seen=excluded.last_seen,
       brand=COALESCE(excluded.brand, devices.brand),
       model=COALESCE(excluded.model, devices.model),
       android=COALESCE(excluded.android, devices.android),
       sdk=COALESCE(excluded.sdk, devices.sdk),
       os_version=COALESCE(excluded.os_version, devices.os_version),
       kernel=COALESCE(excluded.kernel, devices.kernel),
       version_name=COALESCE(excluded.version_name, devices.version_name),
       version_code=COALESCE(excluded.version_code, devices.version_code),
       uid=COALESCE(excluded.uid, devices.uid),
       name=COALESCE(excluded.name, devices.name),
       events_count=devices.events_count+1`
  )
    .bind(
      product, deviceId, ts, ts,
      g('brand'), g('model'), g('android'), n('sdk'), g('osVersion'), g('kernel'),
      g('versionName'), n('versionCode'), g('coolapkUid') || g('uid'), g('coolapkName') || g('name')
    )
    .run();

  return json({ ok: true, id });
}

/* ---------------- 粉丝校验（自实现，不依赖提权后端） ---------------- */
async function verify(req, env) {
  const u = new URL(req.url);
  const uid = (u.searchParams.get('uid') || '').trim();
  const name = (u.searchParams.get('name') || '').trim();
  if (!uid && !name) return json({ known: false, found: false, message: '缺少 uid 或 name' }, 400);

  const totalRow = await env.DB.prepare('SELECT COUNT(*) AS c FROM fans').first();
  const count = totalRow?.c || 0;
  const metaRow = await env.DB.prepare("SELECT v FROM meta WHERE k='fans:updated_at'").first();
  const updatedAt = metaRow ? new Date(Number(metaRow.v)).toISOString() : '';

  let match = null;
  if (uid) {
    match = await env.DB.prepare('SELECT uid,name FROM fans WHERE uid = ?').bind(uid).first();
  } else {
    match = await env.DB.prepare('SELECT uid,name FROM fans WHERE name = ? LIMIT 1').bind(name).first();
    if (!match) {
      match = await env.DB.prepare('SELECT uid,name FROM fans WHERE name LIKE ? LIMIT 1').bind(name + '%').first();
    }
  }

  return json({
    known: count > 0,
    found: !!match,
    count,
    updatedAt,
    match: match || null,
    key: uid ? 'uid' : 'name',
    account: {
      uid: match?.uid || uid,
      name: match?.name || name,
      source: match ? 'fans' : 'input',
    },
  });
}

/* ---------------- 账号体系 ---------------- */
function hex(buf) {
  return [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, '0')).join('');
}
function randHex(n = 16) {
  const a = new Uint8Array(n);
  crypto.getRandomValues(a);
  return hex(a);
}
async function hashPass(pass, salt) {
  const enc = new TextEncoder();
  const key = await crypto.subtle.importKey('raw', enc.encode(pass), 'PBKDF2', false, ['deriveBits']);
  const bits = await crypto.subtle.deriveBits(
    { name: 'PBKDF2', salt: enc.encode(salt), iterations: PBKDF2_ITERS, hash: 'SHA-256' },
    key, 256
  );
  return hex(bits);
}
function cookieOf(req, name) {
  const c = req.headers.get('cookie') || '';
  for (const part of c.split(';')) {
    const i = part.indexOf('=');
    if (i > 0 && part.slice(0, i).trim() === name) return decodeURIComponent(part.slice(i + 1).trim());
  }
  return '';
}
function pubUser(u) {
  return {
    username: u.username,
    display: u.display_name || u.username,
    role: u.role,
    products: u.products || 'all',
    must_change: !!u.must_change,
  };
}

async function currentUser(req, env) {
  const token = cookieOf(req, 'hub_session');
  if (!token) return null;
  const s = await env.DB.prepare('SELECT * FROM sessions WHERE token = ?').bind(token).first();
  if (!s) return null;
  if (Number(s.expires_at) < Date.now()) {
    await env.DB.prepare('DELETE FROM sessions WHERE token = ?').bind(token).run().catch(() => {});
    return null;
  }
  const a = await env.DB.prepare('SELECT * FROM accounts WHERE username = ?').bind(s.username).first();
  if (!a || a.disabled) return null;
  return a;
}

async function withUser(req, env, fn) {
  const u = await currentUser(req, env);
  if (!u) return json({ ok: false, error: '需要登录' }, 401);
  return fn(u);
}

function isSuper(u) {
  return u && u.role === 'super';
}

async function login(req, env) {
  let b;
  try { b = await req.json(); } catch { return json({ ok: false, error: '参数错误' }, 400); }
  const username = String(b.username || '').trim();
  const password = String(b.password || '');
  if (!username || !password) return json({ ok: false, error: '请输入账号和密码' }, 400);

  const ip = req.headers.get('cf-connecting-ip') || '';
  const since = Date.now() - 10 * 60000;
  const fails = await env.DB.prepare('SELECT COUNT(*) AS c FROM login_fails WHERE ts >= ? AND ip = ?')
    .bind(since, ip).first();
  if ((fails?.c || 0) >= 8) return json({ ok: false, error: '失败次数过多，请 10 分钟后再试' }, 429);

  const a = await env.DB.prepare('SELECT * FROM accounts WHERE username = ?').bind(username).first();
  const good = a && !a.disabled && (await hashPass(password, a.salt)) === a.pass_hash;
  if (!good) {
    await env.DB.prepare('INSERT INTO login_fails(ip,ts,username) VALUES (?,?,?)').bind(ip, Date.now(), username).run()
      .catch(() => {});
    return json({ ok: false, error: '账号或密码不对' }, 401);
  }

  const token = randHex(32);
  const exp = Date.now() + SESSION_DAYS * 86400000;
  await env.DB.prepare(
    'INSERT INTO sessions(token,username,created_at,expires_at,ip,ua) VALUES (?,?,?,?,?,?)'
  ).bind(token, username, Date.now(), exp, ip, (req.headers.get('user-agent') || '').slice(0, 200)).run();
  await env.DB.prepare('UPDATE accounts SET last_login = ? WHERE username = ?').bind(Date.now(), username).run();
  await env.DB.prepare('DELETE FROM login_fails WHERE ip = ?').bind(ip).run().catch(() => {});

  const cookie = `hub_session=${token}; Path=/; HttpOnly; Secure; SameSite=Lax; Max-Age=${SESSION_DAYS * 86400}`;
  return json({ ok: true, user: pubUser(a) }, 200, { 'set-cookie': cookie });
}

async function logout(req, env) {
  const token = cookieOf(req, 'hub_session');
  if (token) await env.DB.prepare('DELETE FROM sessions WHERE token = ?').bind(token).run().catch(() => {});
  return json({ ok: true }, 200, {
    'set-cookie': 'hub_session=; Path=/; HttpOnly; Secure; SameSite=Lax; Max-Age=0',
  });
}

async function changePassword(req, env, u) {
  let b;
  try { b = await req.json(); } catch { return json({ ok: false, error: '参数错误' }, 400); }
  const oldPass = String(b.old || '');
  const next = String(b.next || '');
  if (next.length < 6) return json({ ok: false, error: '新密码至少 6 位' }, 400);
  if ((await hashPass(oldPass, u.salt)) !== u.pass_hash) return json({ ok: false, error: '当前密码不对' }, 400);
  const salt = randHex(16);
  const ph = await hashPass(next, salt);
  await env.DB.prepare('UPDATE accounts SET pass_hash = ?, salt = ?, must_change = 0 WHERE username = ?')
    .bind(ph, salt, u.username).run();
  // 改密后踢掉其它会话
  const token = cookieOf(req, 'hub_session');
  await env.DB.prepare('DELETE FROM sessions WHERE username = ? AND token != ?').bind(u.username, token).run()
    .catch(() => {});
  return json({ ok: true });
}

/* 账号管理（仅 super） */
async function accounts(req, env, url, u) {
  if (!isSuper(u)) return json({ ok: false, error: '只有超级管理员可以管理账号' }, 403);

  if (req.method === 'GET') {
    const r = await env.DB.prepare(
      'SELECT username,display_name,role,products,created_at,last_login,must_change,disabled FROM accounts ORDER BY role, username'
    ).all();
    return json({ ok: true, accounts: r.results || [] });
  }

  let b;
  try { b = await req.json(); } catch { return json({ ok: false, error: '参数错误' }, 400); }
  const action = String(b.action || '');

  if (action === 'create') {
    const username = String(b.username || '').trim();
    const password = String(b.password || '');
    if (!username) return json({ ok: false, error: '请填写账号' }, 400);
    if (password.length < 6) return json({ ok: false, error: '密码至少 6 位' }, 400);
    const exists = await env.DB.prepare('SELECT 1 FROM accounts WHERE username = ?').bind(username).first();
    if (exists) return json({ ok: false, error: '账号已存在' }, 400);
    const salt = randHex(16);
    const ph = await hashPass(password, salt);
    await env.DB.prepare(
      'INSERT INTO accounts(username,pass_hash,salt,role,display_name,products,created_at,must_change,disabled) VALUES (?,?,?,?,?,?,?,1,0)'
    ).bind(username, ph, salt, b.role === 'super' ? 'super' : 'admin',
      String(b.display || username), String(b.products || 'all'), Date.now()).run();
    return json({ ok: true });
  }

  if (action === 'reset') {
    const username = String(b.username || '');
    const password = String(b.password || '');
    if (password.length < 6) return json({ ok: false, error: '密码至少 6 位' }, 400);
    const salt = randHex(16);
    const ph = await hashPass(password, salt);
    await env.DB.prepare('UPDATE accounts SET pass_hash = ?, salt = ?, must_change = 1 WHERE username = ?')
      .bind(ph, salt, username).run();
    await env.DB.prepare('DELETE FROM sessions WHERE username = ?').bind(username).run().catch(() => {});
    return json({ ok: true });
  }

  if (action === 'update') {
    const username = String(b.username || '');
    if (username === u.username && b.role && b.role !== 'super') {
      return json({ ok: false, error: '不能把自己降级' }, 400);
    }
    await env.DB.prepare(
      'UPDATE accounts SET role = ?, display_name = ?, products = ?, disabled = ? WHERE username = ?'
    ).bind(
      b.role === 'super' ? 'super' : 'admin',
      String(b.display || username),
      String(b.products || 'all'),
      b.disabled ? 1 : 0,
      username
    ).run();
    if (b.disabled) await env.DB.prepare('DELETE FROM sessions WHERE username = ?').bind(username).run().catch(() => {});
    return json({ ok: true });
  }

  if (action === 'delete') {
    const username = String(b.username || '');
    if (username === u.username) return json({ ok: false, error: '不能删自己' }, 400);
    await env.DB.prepare('DELETE FROM accounts WHERE username = ?').bind(username).run();
    await env.DB.prepare('DELETE FROM sessions WHERE username = ?').bind(username).run().catch(() => {});
    return json({ ok: true });
  }

  return json({ ok: false, error: '未知操作' }, 400);
}

/* ---------------- 粉丝名单 ---------------- */
function productScope(u) {
  if (!u || isSuper(u)) return '';
  const p = String(u.products || 'all');
  return p === 'all' ? '' : p;
}

async function fansList(env, url, u) {
  if (!isSuper(u)) return json({ ok: false, error: '仅超级管理员可查看名单' }, 403);
  const q = (url.searchParams.get('q') || '').trim();
  let sql = 'SELECT uid,name,updated_at FROM fans';
  const args = [];
  if (q) { sql += ' WHERE uid LIKE ? OR name LIKE ?'; args.push(`%${q}%`, `%${q}%`); }
  sql += ' ORDER BY uid LIMIT 300';
  const r = await env.DB.prepare(sql).bind(...args).all();
  const total = await env.DB.prepare('SELECT COUNT(*) AS c FROM fans').first();
  const meta = await env.DB.prepare("SELECT v FROM meta WHERE k='fans:updated_at'").first();
  return json({
    ok: true,
    count: total?.c || 0,
    updatedAt: meta ? new Date(Number(meta.v)).toISOString() : '',
    fans: r.results || [],
  });
}

const UA_BASE = 'Dalvik/2.1.0 (Linux; U; Android 17; 23049RAD8C Build/CP2A.260605.016) (#Build; Redmi; 23049RAD8C; CP2A.260605.016; 17)';
const APP_VER = '16.7.5';

function dateCodes() {
  const out = [];
  const now = new Date(Date.now() + 8 * 3600000);
  for (let d = 0; d <= 12; d++) {
    const t = new Date(now.getTime() - d * 86400000);
    const yy = String(t.getUTCFullYear()).slice(-2);
    const mm = String(t.getUTCMonth() + 1).padStart(2, '0');
    const dd = String(t.getUTCDate()).padStart(2, '0');
    out.push(yy + mm + dd + '1');
    if (d === 0) out.push(yy + mm + dd + '2');
  }
  return out;
}

async function cpPage(env, uid, page, code) {
  const ua = UA_BASE + ` +CoolMarket/${APP_VER}-${code}-community`;
  const r = await fetch(`https://api.coolapk.com/v6/user/fansList?uid=${uid}&page=${page}`, {
    headers: {
      Cookie: env.FANS_COOKIE,
      'X-App-Token': env.FANS_TOKEN,
      'X-App-Device': env.FANS_DEVICE || '',
      'X-App-Id': 'com.coolapk.market',
      'X-App-Version': APP_VER,
      'X-App-Code': String(code),
      'X-Api-Version': '16',
      'X-Sdk-Int': '37',
      'X-Sdk-Locale': 'zh-CN',
      'X-Requested-With': 'XMLHttpRequest',
      'X-App-Mode': 'community',
      'X-App-Supported': String(code),
      'User-Agent': ua,
    },
  });
  if (!r.ok) return null;
  return r.json().catch(() => null);
}

async function refreshFans(env, u) {
  if (!isSuper(u)) return json({ ok: false, error: '仅超级管理员可刷新名单' }, 403);
  const out = await refreshFansInternal(env);
  return json(out, out.ok ? 200 : 502);
}

async function refreshFansInternal(env) {
  if (!env.FANS_COOKIE || !env.FANS_TOKEN) return { ok: false, error: '未配置酷安凭证' };
  const uid = env.FANS_UID || '4112338';

  let code = null;
  let first = null;
  for (const c of dateCodes()) {
    const j = await cpPage(env, uid, 1, c);
    if (j && Array.isArray(j.data) && j.data.length) { code = c; first = j; break; }
  }
  if (!code) return { ok: false, error: '酷安接口没返回数据，凭证可能已失效' };

  const all = [];
  const push = (arr) => {
    for (const x of arr) {
      const id = String(x.uid || x.id || '').trim();
      if (id) all.push({ uid: id, name: String(x.username || x.name || '').trim() });
    }
  };
  push(first.data);

  let page = 2;
  for (; page <= 40; page++) {
    const j = await cpPage(env, uid, page, code);
    if (!j || !Array.isArray(j.data) || !j.data.length) break;
    push(j.data);
  }

  const ts = Date.now();
  for (let i = 0; i < all.length; i += 50) {
    const chunk = all.slice(i, i + 50);
    const values = chunk.map((x) => `(${sqlStr(x.uid)},${sqlStr(x.name)},${ts})`).join(',');
    await env.DB.prepare(
      `INSERT INTO fans(uid,name,updated_at) VALUES ${values}
       ON CONFLICT(uid) DO UPDATE SET name=excluded.name, updated_at=excluded.updated_at`
    ).run();
  }
  await env.DB.prepare('DELETE FROM fans WHERE updated_at != ?').bind(ts).run();
  await env.DB.prepare(
    "INSERT INTO meta(k,v) VALUES ('fans:updated_at',?),('fans:count',?) ON CONFLICT(k) DO UPDATE SET v=excluded.v"
  ).bind(String(ts), String(all.length)).run();

  return { ok: true, total: all.length, pages: page - 1 };
}

function sqlStr(s) {
  return "'" + String(s == null ? '' : s).replace(/'/g, "''") + "'";
}

/* ---------------- 数据接口 ---------------- */
const DAY = 86400000;

function scopeProducts(u) {
  const p = String((u && u.products) || 'all');
  if (isSuper(u) || p === 'all') return null;
  return p.split(',').map((x) => x.trim()).filter(Boolean);
}

async function products(env, u) {
  const r = await env.DB.prepare(
    `SELECT product, COUNT(*) AS devices, MAX(last_seen) AS last_seen FROM devices GROUP BY product ORDER BY devices DESC`
  ).all();
  const allow = scopeProducts(u);
  const rows = (r.results || [])
    .filter((x) => !allow || allow.includes(x.product))
    .map((x) => ({ ...x, label: PRODUCT_NAME[x.product] || x.product }));
  return json({ ok: true, products: rows });
}

async function overview(env, url, u) {
  let p = url.searchParams.get('product') || '';
  const allow = scopeProducts(u);
  if (allow && !allow.includes(p)) p = allow[0] || '';
  const now = Date.now();
  const where = p ? 'WHERE product = ?' : '';
  const args = p ? [p] : [];

  const totals = await env.DB.prepare(
    `SELECT COUNT(*) AS devices,
            SUM(CASE WHEN last_seen >= ? THEN 1 ELSE 0 END) AS active_today,
            SUM(CASE WHEN last_seen >= ? THEN 1 ELSE 0 END) AS active_7d,
            SUM(CASE WHEN last_seen >= ? THEN 1 ELSE 0 END) AS active_30d,
            SUM(CASE WHEN first_seen >= ? THEN 1 ELSE 0 END) AS new_7d
     FROM devices ${where}`
  ).bind(now - DAY, now - 7 * DAY, now - 30 * DAY, now - 7 * DAY, ...args).first();

  const models = await env.DB.prepare(
    `SELECT COALESCE(NULLIF(model,''),'未知机型') AS k, COUNT(*) AS c FROM devices ${where}
     GROUP BY k ORDER BY c DESC LIMIT 12`
  ).bind(...args).all();

  const versions = await env.DB.prepare(
    `SELECT COALESCE(NULLIF(version_name,''),'未知版本') AS k, COUNT(*) AS c FROM devices ${where}
     GROUP BY k ORDER BY c DESC LIMIT 12`
  ).bind(...args).all();

  const systems = await env.DB.prepare(
    `SELECT COALESCE(NULLIF(os_version,''), NULLIF(android,''), '未知系统') AS k, COUNT(*) AS c
     FROM devices ${where} GROUP BY k ORDER BY c DESC LIMIT 10`
  ).bind(...args).all();

  const daily = await env.DB.prepare(
    `SELECT strftime('%Y-%m-%d', ts/1000, 'unixepoch', '+8 hours') AS d, COUNT(DISTINCT device_id) AS c
     FROM events WHERE ts >= ? ${p ? 'AND product = ?' : ''}
     GROUP BY d ORDER BY d DESC LIMIT 14`
  ).bind(now - 14 * DAY, ...args).all();

  const evtypes = await env.DB.prepare(
    `SELECT event AS k, COUNT(*) AS c FROM events WHERE ts >= ? ${p ? 'AND product = ?' : ''}
     GROUP BY k ORDER BY c DESC LIMIT 8`
  ).bind(now - 7 * DAY, ...args).all();

  // 产品横向对比（总览用）
  const byProduct = await env.DB.prepare(
    `SELECT product,
            COUNT(*) AS devices,
            SUM(CASE WHEN last_seen >= ? THEN 1 ELSE 0 END) AS active_today
     FROM devices GROUP BY product ORDER BY devices DESC`
  ).bind(now - DAY).all();
  const allowAll = scopeProducts(u);
  const compare = (byProduct.results || [])
    .filter((x) => !allowAll || allowAll.includes(x.product))
    .map((x) => ({ ...x, label: PRODUCT_NAME[x.product] || x.product }));

  return json({
    ok: true,
    product: p || 'all',
    totals: totals || {},
    models: models.results || [],
    versions: versions.results || [],
    systems: systems.results || [],
    daily: (daily.results || []).reverse(),
    events: evtypes.results || [],
    compare,
  });
}

async function devices(env, url, u) {
  let p = url.searchParams.get('product') || '';
  const q = (url.searchParams.get('q') || '').trim();
  const allow = scopeProducts(u);
  if (allow && !allow.includes(p)) p = '';
  let sql = `SELECT product,device_id,first_seen,last_seen,brand,model,android,os_version,kernel,
             version_name,version_code,uid,name,events_count FROM devices`;
  const args = [];
  const cond = [];
  if (p) { cond.push('product = ?'); args.push(p); }
  else if (allow && allow.length) {
    cond.push(`product IN (${allow.map(() => '?').join(',')})`);
    args.push(...allow);
  }
  if (q) {
    cond.push('(model LIKE ? OR name LIKE ? OR uid LIKE ? OR device_id LIKE ?)');
    args.push(`%${q}%`, `%${q}%`, `%${q}%`, `%${q}%`);
  }
  if (cond.length) sql += ' WHERE ' + cond.join(' AND ');
  sql += ' ORDER BY last_seen DESC LIMIT 100';
  const r = await env.DB.prepare(sql).bind(...args).all();
  return json({ ok: true, devices: r.results || [] });
}

async function events(env, url, u) {
  let p = url.searchParams.get('product') || '';
  const allow = scopeProducts(u);
  if (allow && !allow.includes(p)) p = '';
  const args = [];
  const cond = [];
  if (p) { cond.push('product = ?'); args.push(p); }
  else if (allow && allow.length) {
    cond.push(`product IN (${allow.map(() => '?').join(',')})`);
    args.push(...allow);
  }
  const sql = `SELECT product,event,ts,device_id,model,os_version,version_name,uid,name,ip FROM events
               ${cond.length ? 'WHERE ' + cond.join(' AND ') : ''} ORDER BY ts DESC LIMIT 80`;
  const r = await env.DB.prepare(sql).bind(...args).all();
  return json({ ok: true, events: r.results || [] });
}

/* 终端用户：按 uid/name 聚合（跨产品） */
async function endUsers(env, url, u) {
  const q = (url.searchParams.get('q') || '').trim();
  const allow = scopeProducts(u);
  const cond = ["COALESCE(uid,name) IS NOT NULL", "COALESCE(uid,name) != ''"];
  const args = [];
  if (allow && allow.length) {
    cond.push(`product IN (${allow.map(() => '?').join(',')})`);
    args.push(...allow);
  }
  if (q) {
    cond.push('(uid LIKE ? OR name LIKE ?)');
    args.push(`%${q}%`, `%${q}%`);
  }
  const r = await env.DB.prepare(
    `SELECT COALESCE(NULLIF(uid,''),name) AS key, MAX(uid) AS uid, MAX(name) AS name,
            GROUP_CONCAT(DISTINCT product) AS products,
            COUNT(DISTINCT device_id) AS devices,
            MAX(last_seen) AS last_seen,
            SUM(events_count) AS events
     FROM devices WHERE ${cond.join(' AND ')}
     GROUP BY key ORDER BY last_seen DESC LIMIT 200`
  ).bind(...args).all();
  return json({ ok: true, users: r.results || [] });
}

/* ---------------- 页面 ---------------- */
function html() {
  return new Response(PAGE, {
    headers: { 'content-type': 'text/html; charset=utf-8', 'cache-control': 'no-store' },
  });
}

const PAGE = `<!doctype html>
<html lang="zh-CN"><head>
<meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<title>Demu 控制台</title>
<style>
:root{--bg:#f6f7f9;--card:#fff;--text:#12121a;--sub:#6b6b78;--line:#e9e9f0;--blue:#3b7dfd;--green:#17a35b;--red:#e5484d;--radius:16px}
@media (prefers-color-scheme:dark){:root{--bg:#0e0e12;--card:#17171c;--text:#f1f1f5;--sub:#9595a3;--line:#26262f;--blue:#4b8bff;--green:#3ecf8e;--red:#ff6369}}
*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
body{margin:0;background:var(--bg);color:var(--text);font-family:-apple-system,"MiSans","PingFang SC",system-ui,sans-serif;padding:16px 14px 60px;line-height:1.5}
.wrap{max-width:920px;margin:0 auto}
h1{font-size:20px;margin:0 0 4px}
.sub{color:var(--sub);font-size:13px}
.card{background:var(--card);border:1px solid var(--line);border-radius:var(--radius);padding:14px;margin-bottom:12px}
.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(110px,1fr));gap:10px}
.kpi .n{font-size:24px;font-weight:600;letter-spacing:-.5px}
.kpi .l{font-size:12px;color:var(--sub);margin-top:2px}
.tabs{display:flex;gap:8px;overflow-x:auto;padding-bottom:4px;margin:14px 0 12px}
.tab{flex:0 0 auto;padding:7px 14px;border-radius:999px;border:1px solid var(--line);background:var(--card);font-size:13px;color:var(--sub);cursor:pointer}
.tab.on{background:var(--blue);border-color:var(--blue);color:#fff}
h2{font-size:14px;margin:0 0 10px;color:var(--sub);font-weight:600}
.bar{display:flex;align-items:center;gap:8px;font-size:13px;margin:6px 0}
.bar .name{flex:1;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.bar .track{width:110px;height:6px;background:var(--line);border-radius:99px;overflow:hidden}
.bar .fill{height:100%;background:var(--blue);border-radius:99px}
.bar .c{width:38px;text-align:right;color:var(--sub);font-variant-numeric:tabular-nums}
table{width:100%;border-collapse:collapse;font-size:12.5px}
th,td{text-align:left;padding:8px 6px;border-bottom:1px solid var(--line);white-space:nowrap}
th{color:var(--sub);font-weight:500}
.scroll{overflow-x:auto;margin:0 -6px}
.login{max-width:340px;margin:14vh auto 0}
input{width:100%;padding:12px 14px;border-radius:12px;border:1px solid var(--line);background:var(--card);color:var(--text);font-size:15px;margin:10px 0}
button{width:100%;padding:12px;border:0;border-radius:12px;background:var(--blue);color:#fff;font-size:15px;font-weight:600;cursor:pointer}
button.ghost{background:transparent;color:var(--sub);border:1px solid var(--line);font-weight:500}
button.mini{width:auto;padding:6px 10px;font-size:12px;border-radius:9px;margin-right:6px}
.hint{color:var(--sub);font-size:12px;margin-top:10px;min-height:16px}
.hint.err{color:var(--red)}
.top{display:flex;align-items:center;justify-content:space-between;gap:10px;margin-bottom:6px}
.who{font-size:12px;color:var(--sub);text-align:right;line-height:1.35}
.daily{display:flex;align-items:flex-end;gap:4px;height:90px}
.daily div{flex:1;background:var(--blue);border-radius:4px 4px 0 0;min-height:2px;opacity:.85}
.dl{display:flex;justify-content:space-between;font-size:11px;color:var(--sub);margin-top:6px}
.row{display:flex;gap:8px;align-items:center}
.row input{margin:0}
.mask{position:fixed;inset:0;background:rgba(0,0,0,.45);display:flex;align-items:center;justify-content:center;padding:20px;z-index:9}
.mask .card{margin:0;width:100%;max-width:340px}
.tag{font-size:11px;padding:2px 7px;border-radius:99px;background:var(--line);color:var(--sub)}
.tag.super{background:rgba(59,125,253,.15);color:var(--blue)}
</style></head><body>
<div class="wrap" id="app"><div class="sub" style="margin-top:40vh;text-align:center">加载中…</div></div>
<script>
const $=s=>document.querySelector(s);
let ME=null, PRODUCT='', VIEW='overview';

function esc(s){return String(s==null?'':s).replace(/[&<>"]/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]))}
function fmt(ts){if(!ts)return '-';const d=new Date(ts);const p=n=>String(n).padStart(2,'0');return p(d.getMonth()+1)+'-'+p(d.getDate())+' '+p(d.getHours())+':'+p(d.getMinutes())}
async function api(path,opt){const r=await fetch(path,opt||{});if(r.status===401){renderLogin();throw new Error('auth')}return r.json()}

function renderLogin(msg){
  ME=null;
  $('#app').innerHTML=\`
  <div class="login">
    <h1>Demu 控制台</h1>
    <div class="sub">用账号登录，不再需要访问密钥</div>
    <input id="u" placeholder="账号" autocomplete="username">
    <input id="p" type="password" placeholder="密码" autocomplete="current-password">
    <button onclick="doLogin()">登录</button>
    <div class="hint \${msg?'err':''}" id="hint">\${esc(msg||'')}</div>
  </div>\`;
}
async function doLogin(){
  const username=$('#u').value.trim(), password=$('#p').value;
  if(!username||!password){$('#hint').textContent='请填账号和密码';return}
  const r=await fetch('/api/auth/login',{method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify({username,password})});
  const d=await r.json();
  if(!d.ok){renderLogin(d.error||'登录失败');return}
  ME=d.user; boot();
}

function shell(){
  const tabs=[['overview','总览'],['devices','设备'],['events','事件'],['users','用户']];
  if(ME.role==='super'){tabs.push(['fans','粉丝']);tabs.push(['accounts','账号'])}
  return \`
  <div class="top">
    <div><h1>Demu 控制台</h1><div class="sub">多产品统一数据后台</div></div>
    <div class="who">\${esc(ME.display)} <span class="tag \${ME.role==='super'?'super':''}">\${ME.role==='super'?'超级管理员':'管理员'}</span><br>
      <a href="#" onclick="openPwd();return false" style="color:var(--blue);text-decoration:none">改密码</a>
      · <a href="#" onclick="doLogout();return false" style="color:var(--sub);text-decoration:none">退出</a></div>
  </div>
  \${ME.must_change?'<div class="card" style="border-color:var(--red)"><span class="sub" style="color:var(--red)">当前是初始密码，请先改密码</span></div>':''}
  <div class="tabs">\${tabs.map(([k,l])=>\`<div class="tab \${VIEW===k?'on':''}" onclick="go('\${k}')">\${l}</div>\`).join('')}</div>
  <div id="body"><div class="card sub">加载中…</div></div>\`;
}
function go(v){VIEW=v;PRODUCT='';render()}
function doLogout(){fetch('/api/auth/logout',{method:'POST'}).then(()=>location.reload())}
function openPwd(){
  const m=document.createElement('div');m.className='mask';
  m.innerHTML=\`<div class="card"><h2>改密码</h2>
    <input id="po" type="password" placeholder="当前密码">
    <input id="pn" type="password" placeholder="新密码（至少 6 位）">
    <button onclick="savePwd()">保存</button>
    <button class="ghost" style="margin-top:8px" onclick="this.closest('.mask').remove()">取消</button>
    <div class="hint" id="ph"></div></div>\`;
  document.body.appendChild(m);
}
async function savePwd(){
  const old=$('#po').value, next=$('#pn').value;
  const r=await fetch('/api/auth/password',{method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify({old,next})});
  const d=await r.json();
  if(!d.ok){$('#ph').textContent=d.error||'失败';$('#ph').className='hint err';return}
  document.querySelector('.mask').remove(); ME.must_change=false; boot();
}

async function boot(){
  if(!ME){try{const d=await api('/api/auth/me');ME=d.user}catch(e){return}}
  await render();
}
async function render(){
  $('#app').innerHTML=shell();
  if(VIEW==='overview')return renderOverview();
  if(VIEW==='devices')return renderDevices();
  if(VIEW==='events')return renderEvents();
  if(VIEW==='users')return renderUsers();
  if(VIEW==='fans')return renderFans();
  if(VIEW==='accounts')return renderAccounts();
}

async function renderOverview(){
  const ps=await api('/api/admin/products');
  const bar=\`<div class="tabs" style="margin-top:0">
    <div class="tab \${PRODUCT?'':'on'}" onclick="PRODUCT='';renderOverview()">总平台</div>
    \${(ps.products||[]).map(p=>\`<div class="tab \${PRODUCT===p.product?'on':''}" onclick="PRODUCT='\${p.product}';renderOverview()">\${esc(p.label)} · \${p.devices}</div>\`).join('')}
  </div>\`;
  const q=PRODUCT?('?product='+encodeURIComponent(PRODUCT)):'';
  const d=await api('/api/admin/overview'+q);
  const t=d.totals||{};
  const maxD=Math.max(1,...(d.daily||[]).map(x=>x.c));
  const cmp=\`<div class="card"><h2>各产品对比</h2>\${
    (d.compare||[]).length
    ? d.compare.map(x=>\`<div class="bar"><div class="name">\${esc(x.label)}</div><div class="track"><div class="fill" style="width:\${Math.round((x.devices||0)/Math.max(1,...d.compare.map(y=>y.devices))*100)}%"></div></div><div class="c">\${x.devices}</div></div>\`).join('')
    : '<div class="sub">还没有任何产品上报</div>'
  }</div>\`;
  $('#body').innerHTML=bar+\`
  <div class="card"><div class="grid">
    <div class="kpi"><div class="n">\${t.devices||0}</div><div class="l">设备总数</div></div>
    <div class="kpi"><div class="n">\${t.active_today||0}</div><div class="l">今日活跃</div></div>
    <div class="kpi"><div class="n">\${t.active_7d||0}</div><div class="l">7 日活跃</div></div>
    <div class="kpi"><div class="n">\${t.new_7d||0}</div><div class="l">7 日新增</div></div>
  </div></div>
  \${PRODUCT?'':cmp}
  <div class="card"><h2>近 14 天活跃设备</h2>
    <div class="daily">\${(d.daily||[]).map(x=>\`<div style="height:\${Math.max(3,x.c/maxD*90)}%" title="\${x.d} · \${x.c}"></div>\`).join('')}</div>
    <div class="dl">\${(d.daily||[]).length?\`<span>\${d.daily[0].d}</span><span>\${d.daily[d.daily.length-1].d}</span>\`:''}</div>
  </div>
  <div class="card"><h2>机型分布</h2>\${bars(d.models,Math.max(1,...(d.models||[]).map(x=>x.c)))}</div>
  <div class="card"><h2>系统版本</h2>\${bars(d.systems,Math.max(1,...(d.systems||[]).map(x=>x.c)))}</div>
  <div class="card"><h2>应用/模块版本</h2>\${bars(d.versions,Math.max(1,...(d.versions||[]).map(x=>x.c)))}</div>
  <div class="card"><h2>近 7 天事件类型</h2>\${bars(d.events,Math.max(1,...(d.events||[]).map(x=>x.c)))}</div>\`;
}

async function renderDevices(){
  $('#body').innerHTML=\`<div class="card"><h2>最近设备</h2><div class="scroll" id="t">加载中…</div></div>\`;
  const q=PRODUCT?('?product='+encodeURIComponent(PRODUCT)):'';
  const d=await api('/api/admin/devices'+q);
  $('#t').innerHTML=\`<table><tr><th>最后活跃</th><th>产品</th><th>机型</th><th>系统</th><th>版本</th><th>UID/昵称</th><th>事件</th></tr>\`
    + (d.devices||[]).map(x=>\`<tr><td>\${fmt(x.last_seen)}</td><td>\${esc(x.product)}</td><td>\${esc(x.model||'-')}</td><td>\${esc(x.os_version||x.android||'-')}</td><td>\${esc(x.version_name||'-')}</td><td>\${esc(x.name||x.uid||'-')}</td><td>\${x.events_count}</td></tr>\`).join('')
    + '</table>';
}
async function renderEvents(){
  $('#body').innerHTML=\`<div class="card"><h2>最近事件</h2><div class="scroll" id="t">加载中…</div></div>\`;
  const q=PRODUCT?('?product='+encodeURIComponent(PRODUCT)):'';
  const d=await api('/api/admin/events'+q);
  $('#t').innerHTML=\`<table><tr><th>时间</th><th>产品</th><th>事件</th><th>机型</th><th>版本</th><th>IP</th></tr>\`
    + (d.events||[]).map(x=>\`<tr><td>\${fmt(x.ts)}</td><td>\${esc(x.product)}</td><td>\${esc(x.event)}</td><td>\${esc(x.model||'-')}</td><td>\${esc(x.version_name||'-')}</td><td>\${esc(x.ip||'-')}</td></tr>\`).join('')
    + '</table>';
}
async function renderUsers(){
  $('#body').innerHTML=\`<div class="card"><h2>终端用户</h2>
    <div class="row"><input id="q" placeholder="搜 UID 或昵称"><button class="mini" onclick="renderUsersWith()">搜索</button></div>
    <div class="scroll" id="t" style="margin-top:10px">加载中…</div></div>\`;
  renderUsersWith();
}
async function renderUsersWith(){
  const q=$('#q')?$('#q').value.trim():'';
  const d=await api('/api/admin/users'+(q?('?q='+encodeURIComponent(q)):''));
  $('#t').innerHTML=\`<table><tr><th>UID/昵称</th><th>产品</th><th>设备</th><th>事件</th><th>最后活跃</th></tr>\`
    + (d.users||[]).map(x=>\`<tr><td>\${esc(x.name||x.uid||'-')}</td><td>\${esc(x.products||'-')}</td><td>\${x.devices}</td><td>\${x.events}</td><td>\${fmt(x.last_seen)}</td></tr>\`).join('')
    + '</table>';
}
async function renderFans(){
  $('#body').innerHTML=\`<div class="card"><h2>粉丝名单</h2>
    <div class="sub" id="meta">加载中…</div>
    <div class="row" style="margin-top:10px"><input id="q" placeholder="搜 UID 或昵称"><button class="mini" onclick="renderFansWith()">搜索</button>
    <button class="mini" onclick="refreshFans()">立即刷新</button></div>
    <div class="scroll" id="t" style="margin-top:10px"></div></div>\`;
  renderFansWith();
}
async function renderFansWith(){
  const q=$('#q')?$('#q').value.trim():'';
  const d=await api('/api/admin/fans'+(q?('?q='+encodeURIComponent(q)):''));
  $('#meta').textContent='共 '+d.count+' 人 · 名单更新 '+fmt(Date.parse(d.updatedAt));
  $('#t').innerHTML=\`<table><tr><th>UID</th><th>昵称</th></tr>\`
    + (d.fans||[]).map(x=>\`<tr><td>\${esc(x.uid)}</td><td>\${esc(x.name)}</td></tr>\`).join('')
    + '</table>';
}
async function refreshFans(){
  const b=$('#meta'); b.textContent='正在抓取…';
  const r=await fetch('/api/admin/fans/refresh',{method:'POST'});
  const d=await r.json();
  b.textContent = d.ok ? ('刷新完成，共 '+d.total+' 人') : ('失败：'+(d.error||''));
  renderFansWith();
}
async function renderAccounts(){
  $('#body').innerHTML=\`<div class="card"><h2>后台账号</h2><div class="scroll" id="t">加载中…</div>
    <div style="margin-top:12px"><button class="mini" onclick="newAccount()">新建账号</button></div></div>\`;
  const d=await api('/api/admin/accounts');
  $('#t').innerHTML=\`<table><tr><th>账号</th><th>显示名</th><th>角色</th><th>产品范围</th><th>最近登录</th><th>状态</th><th></th></tr>\`
    + (d.accounts||[]).map(a=>\`<tr><td>\${esc(a.username)}</td><td>\${esc(a.display_name||'')}</td>
      <td><span class="tag \${a.role==='super'?'super':''}">\${a.role==='super'?'超级管理员':'管理员'}</span></td>
      <td>\${esc(a.products||'all')}</td><td>\${fmt(a.last_login)}</td>
      <td>\${a.disabled?'停用':(a.must_change?'待改密':'正常')}</td>
      <td><button class="mini" onclick="resetAcc('\${esc(a.username)}')">重置密码</button>
      <button class="mini" onclick="toggleAcc('\${esc(a.username)}',\${a.disabled?0:1})">\${a.disabled?'启用':'停用'}</button></td></tr>\`).join('')
    + '</table>';
}
function newAccount(){
  const m=document.createElement('div');m.className='mask';
  m.innerHTML=\`<div class="card"><h2>新建账号</h2>
    <input id="nu" placeholder="账号">
    <input id="nd" placeholder="显示名（可空）">
    <input id="np" placeholder="初始密码（至少 6 位）">
    <select id="nr" style="width:100%;padding:12px;border-radius:12px;border:1px solid var(--line);background:var(--card);color:var(--text);font-size:15px;margin:10px 0">
      <option value="admin">管理员（只看数据）</option><option value="super">超级管理员</option></select>
    <input id="ng" placeholder="可见产品，如 all 或 hyperflow,hyperisland">
    <button onclick="createAccount()">创建</button>
    <button class="ghost" style="margin-top:8px" onclick="this.closest('.mask').remove()">取消</button>
    <div class="hint" id="nh"></div></div>\`;
  document.body.appendChild(m);
}
async function createAccount(){
  const body={action:'create',username:$('#nu').value.trim(),display:$('#nd').value.trim(),password:$('#np').value,role:$('#nr').value,products:$('#ng').value.trim()||'all'};
  const r=await fetch('/api/admin/accounts',{method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify(body)});
  const d=await r.json();
  if(!d.ok){$('#nh').textContent=d.error||'失败';return}
  document.querySelector('.mask').remove();renderAccounts();
}
async function resetAcc(u){
  const p=prompt('给 '+u+' 设置新密码（至少 6 位）');
  if(!p)return;
  const r=await fetch('/api/admin/accounts',{method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify({action:'reset',username:u,password:p})});
  const d=await r.json(); if(!d.ok)alert(d.error||'失败'); renderAccounts();
}
async function toggleAcc(u,dis){
  const r=await fetch('/api/admin/accounts',{method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify({action:'update',username:u,disabled:!!dis,role:'admin',products:'all'})});
  const d=await r.json(); if(!d.ok)alert(d.error||'失败'); renderAccounts();
}
function bars(arr,max){
  if(!arr||!arr.length)return '<div class="sub">暂无数据</div>';
  return arr.map(x=>\`<div class="bar"><div class="name">\${esc(x.k)}</div><div class="track"><div class="fill" style="width:\${Math.round(x.c/max*100)}%"></div></div><div class="c">\${x.c}</div></div>\`).join('');
}
boot();
</script></body></html>`;
