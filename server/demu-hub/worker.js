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
  slim: 'Demu轻册',
  elevate: 'Demu提权',
  hookmod: '历史酷安模块',
};

const SESSION_DAYS = 7;

// 产品标签：内置名为兜底，D1 里 products 表为准（新产品第一次上报会自动登记）
async function prodLabels(env) {
  const m = { ...PRODUCT_NAME };
  try {
    const r = await env.DB.prepare('SELECT key, label FROM products').all();
    for (const x of r.results || []) if (x.key && x.label) m[x.key] = x.label;
  } catch {}
  return m;
}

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

    // ---- 贡献名单（App 致谢页远程配置；发文/改版本/换头像都不必重新出包）
    if (path === '/api/contributors') return contributorsPublic(env);
    if (path === '/api/contributors/submit' && req.method === 'POST')
      return contributorsSubmit(req, env);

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
    if (path === '/api/admin/dashboard') return withUser(req, env, (u) => dashboard(env, url, u));
    if (path === '/api/admin/users') return withUser(req, env, (u) => endUsers(env, url, u));
    if (path === '/api/admin/user') return withUser(req, env, (u) => userDetail(env, url, u));
    if (path === '/api/admin/fans') return withUser(req, env, (u) => fansList(env, url, u));
    if (path === '/api/admin/fans/refresh' && req.method === 'POST')
      return withUser(req, env, (u) => refreshFans(env, u));
    if (path === '/api/admin/portal') return withUser(req, env, (u) => portal(req, env, url, u));
    if (path === '/api/admin/product/save' && req.method === 'POST')
      return withUser(req, env, (u) => productSave(req, env, u));

    if (path === '/admin' || path === '/') return html(req, env);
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

/* ---------------- 贡献名单 ---------------- */

// 名单存库里，App 装在手机上的旧版本也能看到最新名单：加人、补条目、换头像、
// 调顺序都只改这张表。首次访问自动建表并按下面的种子铺一遍，之后以库为准。
const CONTRIB_SEED = [
  {
    name: 'Lxithral', handle: '酷安 UID 29830069', coolapk: '29830069', avatar: '', sort: 0,
    items: [
      { version: 'v1.1.0', text: '提议并协助重做了主题设置与整体界面', fixedVersion: 'v1.1.0', state: 'done' },
    ],
  },
  {
    name: '巛秀儿', handle: '酷安 UID 1307807', coolapk: '1307807', avatar: '', sort: 1,
    items: [
      { version: 'v1.0.1', text: '其「互联不互通」模块在正式版阶段作为项目参考（v1.0.1 酷安发布动态已点名致谢）', fixedVersion: '', state: 'done' },
      { version: 'v1.1.0', text: '提议并协助做了解锁时的来电流转：支持 VoIP 的设备可直接接听，不支持的自动降级成卡片通知', fixedVersion: 'v1.1.0', state: 'done' },
    ],
  },
  {
    name: '柴宝柴宝', handle: '酷安 UID 2829150', coolapk: '2829150', avatar: '', sort: 2,
    items: [
      { version: 'v1.0.1', text: '其「双开通知桥」模块在正式版阶段作为项目参考（v1.0.1 酷安发布动态已点名致谢）', fixedVersion: '', state: 'done' },
      { version: 'v1.1.0', text: '反馈双开通知流转会连带拉起主应用：用其他设备拉分身通知时会同时拉起两个微信、主微信压在上层', fixedVersion: 'v1.1.0', state: 'partial' },
    ],
  },
  {
    name: '鱼浴于雨', handle: '酷安 UID 669124', coolapk: '669124', avatar: '', sort: 3,
    items: [
      { version: 'v1.1.0', text: '提议支持识别更多 Root 管理器的授权状态（KernelSU / Magisk / APatch）', fixedVersion: 'v1.1.0', state: 'done' },
    ],
  },
];

async function ensureContribSchema(env) {
  await env.DB.prepare(`CREATE TABLE IF NOT EXISTS contributors (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT NOT NULL,
    handle TEXT, avatar TEXT, url TEXT,
    coolapk TEXT, bilibili TEXT, github TEXT,
    sort INTEGER DEFAULT 0,
    items TEXT NOT NULL DEFAULT '[]',
    updated_at INTEGER
  )`).run();
  // 反馈渠道：加平台只改这张表，App 不用重新发版
  await env.DB.prepare(`CREATE TABLE IF NOT EXISTS contributor_channels (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    label TEXT NOT NULL,
    pkg TEXT,
    url TEXT,
    hint TEXT,
    sort INTEGER DEFAULT 0,
    enabled INTEGER DEFAULT 1
  )`).run();
  await env.DB.prepare(`CREATE TABLE IF NOT EXISTS contributor_submissions (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT, platform TEXT, uid TEXT, text TEXT,
    app_version TEXT, device TEXT,
    created_at INTEGER, state TEXT DEFAULT 'new'
  )`).run();
  // 后加的列：老库上执行会报"已存在"，吞掉即可
  for (const sql of [
    'ALTER TABLE contributor_submissions ADD COLUMN kind TEXT',
    'ALTER TABLE contributor_submissions ADD COLUMN coolapk_name TEXT',
    'ALTER TABLE contributor_submissions ADD COLUMN device_id TEXT',
    'ALTER TABLE contributor_submissions ADD COLUMN log TEXT',
  ]) {
    try { await env.DB.prepare(sql).run(); } catch {}
  }
  const cn = await env.DB.prepare('SELECT COUNT(*) AS n FROM contributor_channels').first();
  if (!cn || !Number(cn.n)) {
    await env.DB.prepare(
      `INSERT INTO contributor_channels (label,pkg,url,hint,sort,enabled) VALUES (?,?,?,?,?,1)`
    ).bind(
      '酷安', 'com.coolapk.market', 'https://www.coolapk.com/u/4112338',
      '私信，或在我动态下评论', 0
    ).run();
  }
  const c = await env.DB.prepare('SELECT COUNT(*) AS n FROM contributors').first();
  if (!c || !Number(c.n)) {
    const now = Math.floor(Date.now() / 1000);
    for (const p of CONTRIB_SEED) {
      await env.DB.prepare(
        `INSERT INTO contributors (name,handle,avatar,url,coolapk,bilibili,github,sort,items,updated_at)
         VALUES (?,?,?,?,?,?,?,?,?,?)`
      ).bind(
        p.name, p.handle || '', p.avatar || '',
        p.coolapk ? `https://www.coolapk.com/u/${p.coolapk}` : '',
        p.coolapk || '', '', '', p.sort || 0,
        JSON.stringify(p.items || []), now
      ).run();
    }
  }
}

async function contributorsPublic(env) {
  try {
    await ensureContribSchema(env);
    const r = await env.DB.prepare(
      'SELECT name,handle,avatar,url,coolapk,bilibili,github,sort,items FROM contributors ORDER BY sort ASC, id ASC'
    ).all();
    const people = (r.results || []).map((x) => ({
      name: x.name,
      handle: x.handle || '',
      avatar: x.avatar || '',
      url: x.url || '',
      coolapk: x.coolapk || '',
      bilibili: x.bilibili || '',
      github: x.github || '',
      contributions: (() => { try { return JSON.parse(x.items || '[]'); } catch { return []; } })(),
    }));
    const ch = await env.DB.prepare(
      'SELECT label,pkg,url,hint FROM contributor_channels WHERE enabled=1 ORDER BY sort ASC, id ASC'
    ).all();
    const channels = (ch.results || []).map((x) => ({
      label: x.label || '',
      pkg: x.pkg || '',
      url: x.url || '',
      hint: x.hint || '',
    }));
    return json({ ok: true, people, channels }, 200, { 'cache-control': 'no-store' });
  } catch (e) {
    return json({ ok: false, error: String(e && e.message ? e.message : e) }, 500);
  }
}

// App 里「我也想提个建议」提交上来 → 待审表；采纳并上线后人工并进 contributors。
// 身份不用用户填：激活制下这台设备对应哪个酷安账号，服务端本来就记着。
async function contributorsSubmit(req, env) {
  let b = {};
  try { b = await req.json(); } catch {}
  const text = String((b && b.text) || '').trim().slice(0, 2000);
  if (!text) return json({ ok: false, error: '写点具体内容吧' }, 400);
  try {
    await ensureContribSchema(env);
    await env.DB.prepare(
      `INSERT INTO contributor_submissions
       (name, platform, uid, coolapk_name, device_id, kind, text, app_version, device, log, created_at, state)
       VALUES (?,?,?,?,?,?,?,?,?,?,?,'new')`
    ).bind(
      String((b && b.coolapkName) || '').slice(0, 60),
      '酷安',
      String((b && b.uid) || '').slice(0, 40),
      String((b && b.coolapkName) || '').slice(0, 60),
      String((b && b.deviceId) || '').slice(0, 60),
      String((b && b.kind) || '新功能').slice(0, 20),
      text,
      String((b && b.version) || '').slice(0, 30),
      String((b && b.device) || '').slice(0, 120),
      (() => { try { return JSON.stringify((b && b.log) || {}).slice(0, 2000); } catch { return '{}'; } })(),
      Math.floor(Date.now() / 1000)
    ).run();
    return json({ ok: true });
  } catch (e) {
    return json({ ok: false, error: String(e && e.message ? e.message : e) }, 500);
  }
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

  // 新产品第一次上报就自动登记，后台不再需要改代码才能显示
  await env.DB.prepare('INSERT OR IGNORE INTO products(key, label, created_at) VALUES(?,?,?)')
    .bind(product, product, Date.now())
    .run()
    .catch(() => {});

  const event = String(body.event || 'ping').slice(0, 40);
  const ts = Number(body.ts) > 0 ? Number(body.ts) : Date.now();
  const id = `${ts}-${Math.random().toString(16).slice(2, 10)}`;
  const ip = req.headers.get('cf-connecting-ip') || '';
  const ua = (req.headers.get('user-agent') || '').slice(0, 300);

  const g = (k) => (body[k] == null ? null : String(body[k]).slice(0, 200));
  const n = (k) => (Number.isFinite(Number(body[k])) ? Number(body[k]) : null);

  await env.DB.prepare(
    `INSERT INTO events (id,product,event,ts,device_id,brand,model,manufacturer,android,sdk,os_version,kernel,
      version_name,version_code,fingerprint,abi,locale,demu_id,uid,name,ip,ua,raw)
     VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)`
  )
    .bind(
      id, product, event, ts, deviceId,
      g('brand'), g('model'), g('manufacturer'), g('android'), n('sdk'), g('osVersion'), g('kernel'),
      g('versionName'), n('versionCode'), g('fingerprint'), g('abi'), g('locale'),
      g('demuId') || g('demu_id') || g('accountId') || g('account_id'),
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

/* ---------------- 账号体系：直接接 Demu 账户（account.handemu.com） ----------------
 * 密码由 Demu 账户中心校验，本后台不存任何密码。
 * 权限：Demu 账户的 is_admin=1 → 超级管理员；其余账户需在 portal_users 里被授权才能进。
 */
function pubUser(u) {
  return {
    username: u.username,
    display: u.nickname || u.username,
    role: u.role,
    products: u.products || 'all',
    demu_id: u.demu_id,
    is_admin: !!u.is_admin,
  };
}
function cookieOf(req, name) {
  const c = req.headers.get('cookie') || '';
  for (const part of c.split(';')) {
    const i = part.indexOf('=');
    if (i > 0 && part.slice(0, i).trim() === name) return decodeURIComponent(part.slice(i + 1).trim());
  }
  return '';
}
function randHex(n = 16) {
  const a = new Uint8Array(n);
  crypto.getRandomValues(a);
  return [...a].map((b) => b.toString(16).padStart(2, '0')).join('');
}

/* 调 Demu 账户中心：登录取 token，再用 token 取账户资料（含 is_admin） */
async function demuAuth(env, identifier, password) {
  if (!env.AUTH) return { error: '后台没绑定账户服务' };
  let r;
  try {
    r = await env.AUTH.fetch('https://auth.internal/api/auth/login', {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ identifier, password }),
    });
  } catch (e) {
    return { error: '账户服务连接失败' };
  }
  const d = await r.json().catch(() => null);
  if (!d || !d.token) return { error: (d && (d.detail || d.message)) || '账号或密码错误' };

  const me = await env.AUTH.fetch('https://auth.internal/api/auth/me', {
    headers: { Authorization: 'Bearer ' + d.token },
  });
  const u = await me.json().catch(() => null);
  if (!u || !u.id) return { error: '读取账户资料失败' };
  return { user: u, token: d.token };
}

async function resolveRole(env, u) {
  if (u.is_admin) return { role: 'super', products: 'all' };
  const p = await env.DB.prepare('SELECT role,products FROM portal_users WHERE demu_id = ?').bind(u.id).first();
  if (!p) return null;
  return { role: p.role === 'super' ? 'super' : 'viewer', products: p.products || 'all' };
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
  return {
    username: s.username,
    nickname: s.nickname || s.username,
    role: s.role || 'viewer',
    products: s.products || 'all',
    demu_id: s.demu_id,
    is_admin: s.role === 'super',
  };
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
  const identifier = String(b.identifier || b.username || '').trim();
  const password = String(b.password || '');
  if (!identifier || !password) return json({ ok: false, error: '请输入账户和密码' }, 400);

  const ip = req.headers.get('cf-connecting-ip') || '';
  const since = Date.now() - 10 * 60000;
  const fails = await env.DB.prepare('SELECT COUNT(*) AS c FROM login_fails WHERE ts >= ? AND ip = ?')
    .bind(since, ip).first();
  if ((fails?.c || 0) >= 8) return json({ ok: false, error: '失败次数过多，请 10 分钟后再试' }, 429);

  const r = await demuAuth(env, identifier, password);
  if (r.error) {
    await env.DB.prepare('INSERT INTO login_fails(ip,ts,username) VALUES (?,?,?)').bind(ip, Date.now(), identifier).run()
      .catch(() => {});
    return json({ ok: false, error: r.error }, 401);
  }

  const perm = await resolveRole(env, r.user);
  if (!perm) return json({ ok: false, error: '这个账户没有后台权限，请让超级管理员开通' }, 403);

  const token = randHex(32);
  const exp = Date.now() + SESSION_DAYS * 86400000;
  await env.DB.prepare(
    'INSERT INTO sessions(token,username,demu_id,nickname,role,products,created_at,expires_at,ip,ua) VALUES (?,?,?,?,?,?,?,?,?,?)'
  ).bind(token, r.user.username, r.user.id, r.user.nickname || r.user.username, perm.role, perm.products,
    Date.now(), exp, ip, (req.headers.get('user-agent') || '').slice(0, 200)).run();
  await env.DB.prepare('DELETE FROM login_fails WHERE ip = ?').bind(ip).run().catch(() => {});

  const cookie = `hub_session=${token}; Path=/; HttpOnly; Secure; SameSite=Lax; Max-Age=${SESSION_DAYS * 86400}`;
  return json({
    ok: true,
    user: pubUser({ ...r.user, role: perm.role, products: perm.products, demu_id: r.user.id }),
  }, 200, { 'set-cookie': cookie });
}

/* 改密码：先拿旧密码去账户中心验一次拿 token，再用它调 change-password */
async function changePassword(req, env, u) {
  let b;
  try { b = await req.json(); } catch { return json({ ok: false, error: '参数错误' }, 400); }
  const oldPass = String(b.old || '');
  const next = String(b.next || '');
  if (!oldPass) return json({ ok: false, error: '请填当前密码' }, 400);
  if (next.length < 6) return json({ ok: false, error: '新密码至少 6 位' }, 400);

  const r = await demuAuth(env, u.username, oldPass);
  if (r.error) return json({ ok: false, error: r.error }, 401);

  const res = await env.AUTH.fetch('https://auth.internal/api/auth/change-password', {
    method: 'POST',
    headers: { 'content-type': 'application/json', Authorization: 'Bearer ' + r.token },
    body: JSON.stringify({ oldPassword: oldPass, newPassword: next }),
  });
  const d = await res.json().catch(() => null);
  if (!res.ok) return json({ ok: false, error: (d && d.detail) || '改密码失败' }, 400);
  // 账户改密会让旧 token 失效，这里直接结束所有会话
  await env.DB.prepare('DELETE FROM sessions WHERE demu_id = ?').bind(u.demu_id).run().catch(() => {});
  return json({ ok: true }, 200, {
    'set-cookie': 'hub_session=; Path=/; HttpOnly; Secure; SameSite=Lax; Max-Age=0',
  });
}

async function logout(req, env) {
  const token = cookieOf(req, 'hub_session');
  if (token) await env.DB.prepare('DELETE FROM sessions WHERE token = ?').bind(token).run().catch(() => {});
  return json({ ok: true }, 200, {
    'set-cookie': 'hub_session=; Path=/; HttpOnly; Secure; SameSite=Lax; Max-Age=0',
  });
}

/* 后台访问授权（仅 super）：谁能进后台，以及角色 */
async function portal(req, env, url, u) {
  if (!isSuper(u)) return json({ ok: false, error: '只有超级管理员可以管理权限' }, 403);

  if (req.method === 'GET') {
    // Demu 账户总览（直读账户库，只读）
    let accounts = [];
    if (env.AUTHDB) {
      const r = await env.AUTHDB.prepare(
        'SELECT id,username,nickname,is_admin,status FROM users ORDER BY is_admin DESC, id ASC LIMIT 200'
      ).all();
      accounts = r.results || [];
    }
    const g = await env.DB.prepare('SELECT demu_id,username,nickname,role,products,added_at FROM portal_users').all();
    const granted = {};
    for (const x of g.results || []) granted[x.demu_id] = x;
    return json({ ok: true, accounts, granted });
  }

  let b;
  try { b = await req.json(); } catch { return json({ ok: false, error: '参数错误' }, 400); }
  const action = String(b.action || '');
  const id = Number(b.demu_id);

  if (action === 'grant') {
    if (!env.AUTHDB || !id) return json({ ok: false, error: '缺少账户' }, 400);
    const acc = await env.AUTHDB.prepare('SELECT id,username,nickname FROM users WHERE id = ?').bind(id).first();
    if (!acc) return json({ ok: false, error: '账户不存在' }, 400);
    await env.DB.prepare(
      `INSERT INTO portal_users(demu_id,username,nickname,role,products,added_at,added_by) VALUES (?,?,?,?,?,?,?)
       ON CONFLICT(demu_id) DO UPDATE SET role=excluded.role, products=excluded.products`
    ).bind(id, acc.username, acc.nickname || acc.username, b.role === 'super' ? 'super' : 'viewer',
      String(b.products || 'all'), Date.now(), u.username).run();
    return json({ ok: true });
  }

  if (action === 'revoke') {
    await env.DB.prepare('DELETE FROM portal_users WHERE demu_id = ?').bind(id).run();
    await env.DB.prepare('DELETE FROM sessions WHERE demu_id = ?').bind(id).run().catch(() => {});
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

async function productsData(env, u) {
  const [r, d] = await Promise.all([
    env.DB.prepare(
      `SELECT p.product AS product,
              (SELECT COUNT(*) FROM events e WHERE e.product = p.product) AS events,
              (SELECT COUNT(DISTINCT NULLIF(e.uid,'')) FROM events e WHERE e.product = p.product) AS users,
              (SELECT COUNT(DISTINCT NULLIF(e.demu_id,'')) FROM events e WHERE e.product = p.product) AS demu_users,
              (SELECT COUNT(DISTINCT NULLIF(e.device_id,'')) FROM events e WHERE e.product = p.product) AS evdev,
              (SELECT MAX(e.ts) FROM events e WHERE e.product = p.product) AS last_seen
       FROM (SELECT product FROM events UNION SELECT product FROM devices) p
       ORDER BY events DESC`
    ).all(),
    env.DB.prepare(`SELECT product, COUNT(*) AS devices FROM devices GROUP BY product`).all(),
  ]);
  const dm = {};
  for (const x of d.results || []) dm[x.product] = x.devices;
  const allow = scopeProducts(u);
  const labels = await prodLabels(env);
  return (r.results || [])
    .filter((x) => !allow || allow.includes(x.product))
    .map((x) => ({
      ...x,
      devices: Math.max(Number(x.evdev) || 0, dm[x.product] || 0),
      label: labels[x.product] || x.product,
    }));
}

async function products(env, u) {
  return json({ ok: true, products: await productsData(env, u) });
}

// 首屏一次性返回：登录态 + 产品列表 + 总平台概览，省掉串行往返
async function dashboard(env, url, u) {
  const [ps, ov] = await Promise.all([productsData(env, u), overviewData(env, url, u)]);
  return json({
    ok: true,
    user: { username: u.username, display: u.display || u.username, role: u.role, is_admin: u.role === 'super' },
    products: ps,
    overview: ov,
  });
}

async function productSave(req, env, u) {
  if (!isSuper(u)) return json({ ok: false, error: '只有超级管理员可以管理产品' }, 403);
  let b;
  try {
    b = await req.json();
  } catch {
    return json({ ok: false, error: 'invalid json' }, 400);
  }
  const key = String((b && b.key) || '').trim().toLowerCase();
  const label = String((b && b.label) || '').trim();
  if (!key || !label) return json({ ok: false, error: '缺少产品标识或显示名称' }, 400);
  if (key.length > 40 || label.length > 40) return json({ ok: false, error: '标识或名称过长' }, 400);
  await env.DB.prepare(
    `INSERT INTO products(key, label, note, created_at) VALUES(?,?,?,?)
     ON CONFLICT(key) DO UPDATE SET label = excluded.label, note = COALESCE(NULLIF(excluded.note,''), products.note)`
  )
    .bind(key, label, String((b && b.note) || ''), Date.now())
    .run();
  return json({ ok: true });
}

async function overviewData(env, url, u) {
  let p = url.searchParams.get('product') || '';
  const range = url.searchParams.get('range') || 'all';
  const allow = scopeProducts(u);
  if (allow && !allow.includes(p)) p = allow[0] || '';
  const now = Date.now();
  const from = range === 'today' ? now - DAY : range === '7d' ? now - 7 * DAY : range === '30d' ? now - 30 * DAY : 0;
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

  // 事件口径：总量 / 覆盖设备 / 覆盖用户 / 今日事件 / 首末时间
  const et = await env.DB.prepare(
    `SELECT COUNT(*) AS events,
            COUNT(DISTINCT NULLIF(device_id,'')) AS ev_devices,
            COUNT(DISTINCT NULLIF(uid,'')) AS ev_users,
            COUNT(DISTINCT NULLIF(demu_id,'')) AS ev_accounts,
            SUM(CASE WHEN ts >= ? THEN 1 ELSE 0 END) AS events_today,
            MIN(NULLIF(ts,0)) AS first_ts,
            MAX(NULLIF(ts,0)) AS last_ts
     FROM events ${p ? 'WHERE product = ?' : ''}`
  ).bind(now - DAY, ...args).first();

  const merged = {
    ...(totals || {}),
    events: (et || {}).events || 0,
    ev_devices: (et || {}).ev_devices || 0,
    ev_users: (et || {}).ev_users || 0,
    ev_accounts: (et || {}).ev_accounts || 0,
    events_today: (et || {}).events_today || 0,
    first_ts: (et || {}).first_ts || 0,
    last_ts: (et || {}).last_ts || 0,
    devices: Math.max(Number((totals || {}).devices) || 0, Number((et || {}).ev_devices) || 0),
  };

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
     GROUP BY d ORDER BY d DESC LIMIT 30`
  ).bind(from, ...args).all();

  const evtypes = await env.DB.prepare(
    `SELECT event AS k, COUNT(*) AS c FROM events WHERE ts >= ? ${p ? 'AND product = ?' : ''}
     GROUP BY k ORDER BY c DESC LIMIT 12`
  ).bind(from, ...args).all();

  // 产品横向对比（总览用，按事件数）
  const byProduct = await env.DB.prepare(
    `SELECT product,
            COUNT(*) AS events,
            COUNT(DISTINCT NULLIF(device_id,'')) AS devices,
            COUNT(DISTINCT NULLIF(uid,'')) AS users,
            COUNT(DISTINCT NULLIF(demu_id,'')) AS demu_users,
            COUNT(*) AS total
     FROM events GROUP BY product ORDER BY events DESC`
  ).all();
  const allowAll = scopeProducts(u);
  const lb2 = await prodLabels(env);
  const compare = (byProduct.results || [])
    .filter((x) => !allowAll || allowAll.includes(x.product))
    .map((x) => ({ ...x, label: lb2[x.product] || x.product }));

  return {
    product: p || 'all',
    range,
    totals: merged,
    models: models.results || [],
    versions: versions.results || [],
    systems: systems.results || [],
    daily: (daily.results || []).reverse(),
    events: evtypes.results || [],
    compare,
  };
}

async function overview(env, url, u) {
  return json({ ok: true, ...(await overviewData(env, url, u)) });
}

async function devices(env, url, u) {
  const allow = scopeProducts(u);
  const cond = [];
  const args = [];
  if (allow && allow.length) { cond.push(`product IN (${allow.map(() => '?').join(',')})`); args.push(...allow); }
  const p = url.searchParams.get('product'); if (p) { cond.push('product = ?'); args.push(p); }
  const model = url.searchParams.get('model'); if (model) { cond.push('model = ?'); args.push(model); }
  const osv = url.searchParams.get('os'); if (osv) { cond.push('(os_version = ? OR android = ?)'); args.push(osv, osv); }
  const vn = url.searchParams.get('version'); if (vn) { cond.push('version_name = ?'); args.push(vn); }
  const from = Number(url.searchParams.get('from')); if (from > 0) { cond.push('last_seen >= ?'); args.push(from); }
  const q = (url.searchParams.get('q') || '').trim();
  if (q) {
    cond.push('(model LIKE ? OR name LIKE ? OR uid LIKE ? OR device_id LIKE ?)');
    args.push(`%${q}%`, `%${q}%`, `%${q}%`, `%${q}%`);
  }
  const where = cond.length ? 'WHERE ' + cond.join(' AND ') : '';
  const limit = Math.min(300, Number(url.searchParams.get('limit')) || 100);
  const [r, c, f] = await Promise.all([
    env.DB.prepare(`SELECT product,device_id,first_seen,last_seen,brand,model,android,os_version,kernel,
                    version_name,version_code,uid,name,events_count FROM devices ${where}
                    ORDER BY last_seen DESC LIMIT ?`).bind(...args, limit).all(),
    env.DB.prepare(`SELECT COUNT(*) AS c FROM devices ${where}`).bind(...args).first(),
    facets(env, url, u, allow, 'devices'),
  ]);
  return json({ ok: true, devices: r.results || [], total: (c || {}).c || 0, options: f });
}

/* 筛选候选值：只按产品与时间收窄，不按自身维度收窄，避免选完就锁死自己 */
async function facets(env, url, u, allow, src) {
  const tbl = src === 'devices' ? 'devices' : 'events';
  const timeCol = src === 'devices' ? 'last_seen' : 'ts';
  const base = [];
  const bargs = [];
  const p = url.searchParams.get('product');
  if (p) { base.push('product = ?'); bargs.push(p); }
  else if (allow && allow.length) { base.push(`product IN (${allow.map(() => '?').join(',')})`); bargs.push(...allow); }
  const from = Number(url.searchParams.get('from'));
  if (from > 0) { base.push(timeCol + ' >= ?'); bargs.push(from); }
  const w = base.length ? 'WHERE ' + base.join(' AND ') : '';
  const q = (col) => env.DB.prepare(
    `SELECT COALESCE(NULLIF(${col},''),'(未知)') AS v, COUNT(*) AS c FROM ${tbl} ${w} GROUP BY v ORDER BY c DESC LIMIT 30`
  ).bind(...bargs).all();
  // events 表的 model 列历史上报未写入，机型候选值一律取设备表
  const dw = [], dargs = [];
  if (allow && allow.length) { dw.push(`product IN (${allow.map(() => '?').join(',')})`); dargs.push(...allow); }
  const dp = url.searchParams.get('product'); if (dp) { dw.push('product = ?'); dargs.push(dp); }
  const dfrom = Number(url.searchParams.get('from')); if (dfrom > 0) { dw.push('last_seen >= ?'); dargs.push(dfrom); }
  const dwhere = dw.length ? 'WHERE ' + dw.join(' AND ') : '';
  const qModel = () => (src === 'devices'
    ? env.DB.prepare(
        `SELECT COALESCE(NULLIF(model,''),'(未知)') AS v, COUNT(*) AS c FROM devices ${dwhere} GROUP BY v ORDER BY c DESC LIMIT 30`
      ).bind(...dargs).all()
    : env.DB.prepare(
        `SELECT v, COUNT(*) AS c FROM (
           SELECT CASE WHEN instr(device_id,' ')>0 THEN substr(device_id,instr(device_id,' ')+1) ELSE device_id END AS v
           FROM events ${w}) WHERE v IS NOT NULL AND v != '' GROUP BY v ORDER BY c DESC LIMIT 30`
      ).bind(...bargs).all());
  const asks = [
    q('product'),
    qModel(),
    q('version_name'),
    src === 'devices' ? q('os_version') : q('event'),
  ];
  const r = await Promise.all(asks);
  const out = { product: r[0].results || [], model: r[1].results || [], version: r[2].results || [] };
  if (src === 'devices') out.os = r[3].results || [];
  else out.event = r[3].results || [];
  return out;
}

async function events(env, url, u) {
  const allow = scopeProducts(u);
  const { cond, args } = evCond(url, allow, u);
  const where = cond.length ? 'WHERE ' + cond.join(' AND ') : '';
  const limit = Math.min(300, Number(url.searchParams.get('limit')) || 80);
  const offset = Math.max(0, Number(url.searchParams.get('offset')) || 0);
  const [r, c, f] = await Promise.all([
    env.DB.prepare(`SELECT product,event,ts,device_id,model,os_version,version_name,uid,name,ip FROM events
                    ${where} ORDER BY ts DESC LIMIT ? OFFSET ?`).bind(...args, limit, offset).all(),
    env.DB.prepare(`SELECT COUNT(*) AS c FROM events ${where}`).bind(...args).first(),
    facets(env, url, u, allow, 'events'),
  ]);
  return json({ ok: true, events: r.results || [], total: (c || {}).c || 0, options: f });
}

/* 终端用户：按 uid/name 聚合（跨产品） */
function evCond(url, allow, u) {
  const cond = [];
  const args = [];
  const add = (sql, ...vs) => { cond.push(sql); args.push(...vs); };
  if (allow && allow.length) { add(`product IN (${allow.map(() => '?').join(',')})`, ...allow); }
  const p = url.searchParams.get('product');
  if (p) { cond.push('product = ?'); args.push(p); }
  const ev = url.searchParams.get('event');
  if (ev) { cond.push('event = ?'); args.push(ev); }
  const vn = url.searchParams.get('version');
  if (vn) { cond.push('version_name = ?'); args.push(vn); }
  const model = url.searchParams.get('model');
  if (model) { cond.push("(device_id LIKE ? OR device_id = ?)"); args.push('% ' + model, model); }
  const dev = url.searchParams.get('device');
  if (dev) { cond.push('device_id = ?'); args.push(dev); }
  const from = Number(url.searchParams.get('from'));
  if (from > 0) { cond.push('ts >= ?'); args.push(from); }
  const to = Number(url.searchParams.get('to'));
  if (to > 0) { cond.push('ts <= ?'); args.push(to); }
  const q = (url.searchParams.get('q') || '').trim();
  if (q) { cond.push('(raw LIKE ? OR event LIKE ? OR name LIKE ? OR uid LIKE ?)'); args.push(`%${q}%`, `%${q}%`, `%${q}%`, `%${q}%`); }
  return { cond, args };
}

async function endUsers(env, url, u) {
  const q = (url.searchParams.get('q') || '').trim();
  const allow = scopeProducts(u);
  const prod = url.searchParams.get('product');
  const from = Number(url.searchParams.get('from')) || Number(url.searchParams.get('since')) || 0;

  const mk = (tsCol) => {
    const c = ["COALESCE(NULLIF(uid,''),name) IS NOT NULL", "COALESCE(NULLIF(uid,''),name) != ''"];
    const a = [];
    if (prod) { c.push('product = ?'); a.push(prod); }
    else if (allow && allow.length) { c.push(`product IN (${allow.map(() => '?').join(',')})`); a.push(...allow); }
    if (q) { c.push('(uid LIKE ? OR name LIKE ?)'); a.push(`%${q}%`, `%${q}%`); }
    if (from > 0) { c.push(`${tsCol} >= ?`); a.push(from); }
    return { c, a };
  };
  const E = mk('ts');
  const D = mk('last_seen');
  const sql = `SELECT key, MAX(uid) AS uid, MAX(name) AS name,
      GROUP_CONCAT(DISTINCT product) AS products,
      COUNT(DISTINCT device_id) AS devices,
      MAX(ts) AS last_seen, COUNT(*) AS events
    FROM (
      SELECT COALESCE(NULLIF(uid,''),name) AS key, uid, name, product, device_id, ts
        FROM events WHERE ${E.c.join(' AND ')}
      UNION ALL
      SELECT COALESCE(NULLIF(uid,''),name) AS key, uid, name, product, device_id, last_seen AS ts
        FROM devices WHERE ${D.c.join(' AND ')}
    ) GROUP BY key ORDER BY last_seen DESC LIMIT 200`;
  const r = await env.DB.prepare(sql).bind(...E.a, ...D.a).all();
  return json({ ok: true, users: r.results || [] });
}

/* 单个用户：用过哪些产品、各产品日志、设备清单，带多条件筛选 */
async function userDetail(env, url, u) {
  const key = (url.searchParams.get('key') || '').trim();
  if (!key) return json({ ok: false, error: '缺少用户标识' }, 400);
  const allow = scopeProducts(u);

  // 这个用户的设备
  const dels = await env.DB.prepare(
    `SELECT product,device_id,first_seen,last_seen,model,os_version,version_name,events_count
     FROM devices WHERE uid = ? OR name = ? ORDER BY last_seen DESC LIMIT 60`
  ).bind(key, key).all();
  const devIds = (dels.results || []).map((x) => x.device_id);

  // 各产品用量
  const per = await env.DB.prepare(
    `SELECT product, COUNT(*) AS n, MIN(ts) AS first_at, MAX(ts) AS last_at
     FROM events WHERE (uid = ? OR name = ?) GROUP BY product ORDER BY n DESC`
  ).bind(key, key).all();

  // 事件筛选（默认只筛这个用户）
  const { cond, args } = evCond(url, allow, u);
  cond.unshift('(uid = ? OR name = ?)');
  args.unshift(key, key);
  const limit = Math.min(300, Number(url.searchParams.get('limit')) || 80);
  const offset = Math.max(0, Number(url.searchParams.get('offset')) || 0);

  const rows = await env.DB.prepare(
    `SELECT product,event,ts,device_id,model,os_version,version_name,version_code,uid,name,ip
     FROM events WHERE ${cond.join(' AND ')} ORDER BY ts DESC LIMIT ? OFFSET ?`
  ).bind(...args, limit, offset).all();

  const total = await env.DB.prepare(
    `SELECT COUNT(*) AS c FROM events WHERE ${cond.join(' AND ')}`
  ).bind(...args).first();

  // 筛选候选值（只在这个用户范围内，保证下拉都是他真实用过的）
  const evs = await env.DB.prepare(
    `SELECT event AS v, COUNT(*) AS c FROM events WHERE (uid = ? OR name = ?) GROUP BY v ORDER BY c DESC LIMIT 40`
  ).bind(key, key).all();
  const vers = await env.DB.prepare(
    `SELECT version_name AS v, COUNT(*) AS c FROM events WHERE (uid = ? OR name = ?) AND version_name IS NOT NULL AND version_name != ''
     GROUP BY v ORDER BY c DESC LIMIT 30`
  ).bind(key, key).all();
  const mods = await env.DB.prepare(
    `SELECT v, COUNT(*) AS c FROM (
       SELECT CASE WHEN instr(device_id,' ')>0 THEN substr(device_id,instr(device_id,' ')+1) ELSE device_id END AS v
       FROM events WHERE uid = ? OR name = ?) WHERE v != '' GROUP BY v ORDER BY c DESC LIMIT 30`
  ).bind(key, key).all();

  return json({
    ok: true,
    key,
    products: per.results || [],
    devices: dels.results || [],
    events: rows.results || [],
    total: total?.c || 0,
    options: {
      events: evs.results || [],
      versions: vers.results || [],
      models: mods.results || [],
    },
  });
}

/* ---------------- 页面 ---------------- */
async function html(req, env) {
  // 已登录时把首屏数据直接内联进 HTML，手机跨洋访问只跑一次往返
  let inline = '';
  try {
    const u = await currentUser(req, env);
    if (u) {
      const url = new URL(req.url);
      const [ps, ov] = await Promise.all([productsData(env, u), overviewData(env, url, u)]);
      const payload = {
        user: { username: u.username, display: u.display || u.username, role: u.role, is_admin: u.role === 'super' },
        products: ps,
        overview: ov,
        at: Date.now(),
      };
      inline = `<script>window.__DASH__=${JSON.stringify(payload).replace(/</g, '\\u003c')};</script>`;
    }
  } catch {}
  return new Response(PAGE.replace('</head>', inline + '</head>'), {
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
let ME=null, PRODUCT='', VIEW='overview', USERKEY='', UF={product:'',event:'',version:'',model:'',range:'',q:''}, RANGE='', DASH=null;

function esc(s){return String(s==null?'':s).replace(/[&<>"]/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]))}
function fmt(ts){if(!ts)return '-';const d=new Date(ts);const p=n=>String(n).padStart(2,'0');return p(d.getMonth()+1)+'-'+p(d.getDate())+' '+p(d.getHours())+':'+p(d.getMinutes())}
async function api(path,opt){const r=await fetch(path,opt||{});if(r.status===401){renderLogin();throw new Error('auth')}return r.json()}

function renderLogin(msg){
  ME=null;
  $('#app').innerHTML=\`
  <div class="login">
    <h1>Demu 控制台</h1>
    <div class="sub">用你的 Demu 账户登录</div>
    <input id="u" placeholder="用户名 / 邮箱" autocomplete="username">
    <input id="p" type="password" placeholder="账户密码" autocomplete="current-password">
    <button onclick="doLogin()">登录</button>
    <div class="hint \${msg?'err':''}" id="hint">\${esc(msg||'')}</div>
    <div class="hint">用注册 Demu 账户时的用户名或邮箱登录</div>
  </div>\`;
}
async function doLogin(){
  const identifier=$('#u').value.trim(), password=$('#p').value;
  if(!identifier||!password){$('#hint').textContent='请填账户和密码';return}
  const r=await fetch('/api/auth/login',{method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify({identifier,password})});
  const d=await r.json();
  if(!d.ok){renderLogin(d.error||'登录失败');return}
  ME=d.user; boot();
}

function shell(){
  const tabs=[['overview','总览'],['devices','设备'],['events','事件'],['users','用户']];
  if(ME.role==='super'){tabs.push(['fans','粉丝']);tabs.push(['portal','权限'])}
  return \`
  <div class="top">
    <div><h1>Demu 控制台</h1><div class="sub">多产品统一数据后台</div></div>
    <div class="who">\${esc(ME.display)} <span class="tag \${ME.role==='super'?'super':''}">\${ME.role==='super'?'超级管理员':'管理员'}</span><br>
      <a href="#" onclick="openPwd();return false" style="color:var(--blue);text-decoration:none">改密码</a>
      · <a href="#" onclick="doLogout();return false" style="color:var(--sub);text-decoration:none">退出</a></div>
  </div>

  <div class="tabs">\${tabs.map(([k,l])=>\`<div class="tab \${VIEW===k?'on':''}" onclick="go('\${k}')">\${l}</div>\`).join('')}</div>
  <div id="body"><div class="card sub">加载中…</div></div>\`;
}
function go(v){VIEW=v;PRODUCT='';USERKEY='';render(true)}
function pickProduct(p){
  const sc=document.scrollingElement||document.documentElement, st=sc.scrollTop;
  PRODUCT=p;
  renderOverview().then(()=>{sc.scrollTop=st});
}
function doLogout(){fetch('/api/auth/logout',{method:'POST'}).then(()=>location.reload())}
function openPwd(){
  const m=document.createElement('div');m.className='mask';
  m.innerHTML=\`<div class="card"><h2>改密码</h2>
    <div class="sub" style="margin-bottom:8px">改的是你的 Demu 账户密码，改完要重新登录</div>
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
  alert('密码已更新，请重新登录'); location.reload();
}
async function boot(){
  if(!DASH && window.__DASH__){ DASH=window.__DASH__; ME=DASH.user; }
  if(!DASH){
    try{
      const d=await api('/api/admin/dashboard');
      ME=d.user; DASH=d; DASH.at=Date.now();
    }catch(e){return}
  }
  await render();
}
async function render(reset){
  const sc=document.scrollingElement||document.documentElement, st=sc.scrollTop;
  $('#app').innerHTML=shell();
  if(VIEW==='overview')await renderOverview();
  else if(VIEW==='devices')await renderDevices();
  else if(VIEW==='events')await renderEvents();
  else if(VIEW==='users')await (USERKEY?renderUser():renderUsers());
  else if(VIEW==='fans')await renderFans();
  else if(VIEW==='portal')await renderPortal();
  sc.scrollTop=reset?0:st;
}

async function renderOverview(){
  const fresh = DASH && !PRODUCT && !RANGE && (Date.now() - DASH.at < 30000);
  const ps = fresh ? { products: DASH.products } : await api('/api/admin/products');
  const bar=\`<div class="tabs" style="margin-top:0">
    <div class="tab \${PRODUCT?'':'on'}" onclick="pickProduct('')">总平台</div>
    \${(ps.products||[]).map(p=>\`<div class="tab \${PRODUCT===p.product?'on':''}" onclick="pickProduct('\${p.product}')">\${esc(p.label)} · \${p.events}</div>\`).join('')}
    \${ME&&ME.is_admin?'<div class="tab" onclick="editProduct()" style="margin-left:auto">＋ 产品</div>':''}
  </div>\`;
  const q='?range='+encodeURIComponent(RANGE||'all')+(PRODUCT?('&product='+encodeURIComponent(PRODUCT)):'');
  const d = fresh ? DASH.overview : await api('/api/admin/overview'+q);
  const t=d.totals||{};
  const maxD=Math.max(1,...(d.daily||[]).map(x=>x.c));
  const maxC=Math.max(1,...(d.compare||[]).map(x=>x.events));
  const cmp=\`<div class="card"><h2>各产品对比（事件数）</h2>\${
    (d.compare||[]).length
    ? d.compare.map(x=>\`<div class="bar"><div class="name">\${esc(x.label)}<span style="color:var(--sub);font-size:11px;margin-left:6px">\${(x.users||0)||(x.demu_users||0)} 人</span></div><div class="track"><div class="fill" style="width:\${Math.round((x.events||0)/maxC*100)}%"></div></div><div class="c">\${x.events}</div></div>\`).join('')
    : '<div class="sub">还没有任何产品上报</div>'
  }</div>\`;
  const rf=(v,l)=>\`<div class="tab \${(RANGE||'all')===v?'on':''}" onclick="RANGE='\${v}';renderOverview()">\${l}</div>\`;
  $('#body').innerHTML=bar+\`
  <div class="card"><div class="tabs" style="margin:0 0 10px">
    \${rf('all','全部')}\${rf('today','今天')}\${rf('7d','近 7 天')}\${rf('30d','近 30 天')}
  </div><div class="grid">
    <div class="kpi"><div class="n">\${t.events||0}</div><div class="l">事件总数</div></div>
    <div class="kpi"><div class="n">\${t.devices||0}</div><div class="l">覆盖设备</div></div>
    <div class="kpi"><div class="n">\${t.ev_users||0}</div><div class="l">覆盖酷安用户</div></div>
    <div class="kpi"><div class="n">\${t.ev_accounts||0}</div><div class="l">覆盖 Demu 账户</div></div>
    <div class="kpi"><div class="n">\${t.events_today||0}</div><div class="l">今日事件</div></div>
  </div>
  <div class="sub" style="margin-top:10px">数据区间 \${t.first_ts?fmt(t.first_ts):'-'} 至 \${t.last_ts?fmt(t.last_ts):'-'}</div></div>
  \${PRODUCT?'':cmp}
  <div class="card"><h2>活跃设备趋势</h2>
    <div class="daily">\${(d.daily||[]).map(x=>\`<div style="height:\${Math.max(3,x.c/maxD*90)}%" title="\${x.d} · \${x.c} 台"></div>\`).join('')}</div>
    <div class="dl">\${(d.daily||[]).length?\`<span>\${d.daily[0].d}</span><span>\${d.daily[d.daily.length-1].d}</span>\`:''}</div>
  </div>
  <div class="card"><h2>行为分布</h2>\${bars(d.events,Math.max(1,...(d.events||[]).map(x=>x.c)))}</div>
  <div class="card"><h2>机型分布</h2>\${bars(d.models,Math.max(1,...(d.models||[]).map(x=>x.c)))}</div>
  <div class="card"><h2>系统版本</h2>\${bars(d.systems,Math.max(1,...(d.systems||[]).map(x=>x.c)))}</div>
  <div class="card"><h2>应用/模块版本</h2>\${bars(d.versions,Math.max(1,...(d.versions||[]).map(x=>x.c)))}</div>\`;
}

const FS={
  ev:{product:'',event:'',model:'',version:'',range:'',q:''},
  dv:{product:'',model:'',os:'',version:'',range:'',q:''},
  us:{product:'',range:'',q:''}
};
function fsQS(kind){
  const S=FS[kind], p=[];
  if(S.product)p.push('product='+encodeURIComponent(S.product));
  ['event','model','os','version'].forEach(function(k){if(S[k])p.push(k+'='+encodeURIComponent(S[k]))});
  if(S.q)p.push('q='+encodeURIComponent(S.q));
  if(S.range){const d0=Number(S.range);if(d0>0){var from;if(d0===1){var s=new Date();s.setHours(0,0,0,0);from=s.getTime()}else{from=Date.now()-d0*86400000}p.push('from='+from)}}
  return p.length?('?'+p.join('&')):'';
}
function selH(kind,key,list,allLabel){
  const cur=FS[kind][key]||'';
  let h='<select id="s_'+kind+'_'+key+'" onchange="setF(\\''+kind+'\\',\\''+key+'\\',this.value)" style="flex:1;min-width:130px">';
  h+='<option value="">'+allLabel+'</option>';
  (list||[]).forEach(function(x){
    h+='<option value="'+esc(x.v)+'"'+(cur===x.v?' selected':'')+'>'+esc(x.v)+(x.c?(' · '+x.c):'')+'</option>';
  });
  return h+'</select>';
}
function rangeH(kind){
  const S=FS[kind];
  const items=[['','全部'],['1','今天'],['7','近7天'],['30','近30天']];
  let h='<div class="row" style="flex-wrap:wrap;gap:6px">';
  items.forEach(function(it){
    h+='<div class="tab'+(S.range===it[0]?' on':'')+'" onclick="setF(\\''+kind+'\\',\\'range\\',\\''+it[0]+'\\')">'+it[1]+'</div>';
  });
  return h+'</div>';
}
function qH(kind,ph){
  return '<div class="row" style="margin-top:8px"><input id="s_'+kind+'_q" placeholder="'+ph+'" value="'+esc(FS[kind].q||'')+'">'
    +'<button class="mini" onclick="setF(\\''+kind+'\\',\\'q\\',(document.getElementById(\\'s_'+kind+'_q\\')||{}).value||\\'\\')">搜索</button>'
    +'<button class="mini" onclick="resetF(\\''+kind+'\\')">重置</button></div>';
}
function syncF(kind){
  const S=FS[kind];
  Object.keys(S).forEach(function(k){
    const e=document.getElementById('s_'+kind+'_'+k);
    if(e&&e.tagName==='SELECT')e.value=S[k]||'';
  });
  const qi=document.getElementById('s_'+kind+'_q');
  if(qi)qi.value=S.q||'';
}
function renderF(kind){
  if(kind==='ev')return renderEvents();
  if(kind==='dv')return renderDevices();
  return renderUsers();
}
function setF(kind,k,v){
  const sc=document.scrollingElement||document.documentElement,st=sc.scrollTop;
  FS[kind][k]=v;
  renderF(kind).then(function(){syncF(kind);sc.scrollTop=st});
}
function resetF(kind){
  const sc=document.scrollingElement||document.documentElement,st=sc.scrollTop;
  FS[kind]={product:'',event:'',model:'',os:'',version:'',range:'',q:''};
  renderF(kind).then(function(){syncF(kind);sc.scrollTop=st});
}

async function renderDevices(){
  const q0=fsQS('dv');
  const d=await api('/api/admin/devices'+(q0?q0+'&':'?')+'limit=300');
  const o=d.options||{};
  let h='<div class="card"><h2>筛选</h2>'+rangeH('dv')
    +'<div class="row" style="margin-top:8px;flex-wrap:wrap;gap:6px">'+selH('dv','product',o.product,'全部服务')+selH('dv','model',o.model,'全部机型')+'</div>'
    +'<div class="row" style="margin-top:8px;flex-wrap:wrap;gap:6px">'+selH('dv','os',o.os,'全部系统')+selH('dv','version',o.version,'全部版本')+'</div>'
    +qH('dv','搜机型 / 昵称 / 设备号')
    +'<div class="sub" style="margin-top:8px">匹配 '+(d.total||0)+' 台，显示最近 '+(d.devices||[]).length+' 台</div></div>';
  h+='<div class="card"><h2>最近设备</h2><div class="scroll"><table><tr><th>最后活跃</th><th>服务</th><th>机型</th><th>系统</th><th>版本</th><th>账户</th><th>事件</th></tr>'
    +(d.devices||[]).map(function(x){
      return '<tr><td>'+fmt(x.last_seen)+'</td><td>'+esc(plabel(x.product))+'</td><td>'+esc(x.model||'-')+'</td><td>'+esc(x.os_version||x.android||'-')+'</td><td>'+esc(x.version_name||'-')+'</td><td>'+esc(x.name||x.uid||'-')+'</td><td>'+x.events_count+'</td></tr>';
    }).join('')+'</table></div></div>';
  $('#body').innerHTML=h;
  syncF('dv');
}
var EVROWS=[],EVOFF=0,EVTOTAL=0;
function rowEv(x){
  return '<tr><td>'+fmt(x.ts)+'</td><td>'+esc(plabel(x.product))+'</td><td>'+esc(x.event)+'</td><td>'+esc(x.model||'-')+'</td><td>'+esc(x.version_name||'-')+'</td><td>'+esc(x.name||x.uid||'-')+'</td><td>'+esc(x.ip||'-')+'</td></tr>';
}
async function renderEvents(){
  const d=await api('/api/admin/events'+fsQS('ev')+'&limit=80&offset=0');
  const o=d.options||{};
  EVROWS=(d.events||[]); EVOFF=EVROWS.length; EVTOTAL=d.total||0;
  let h='<div class="card"><h2>筛选</h2>'+rangeH('ev')
    +'<div class="row" style="margin-top:8px;flex-wrap:wrap;gap:6px">'+selH('ev','product',o.product,'全部服务')+selH('ev','event',o.event,'全部行为')+'</div>'
    +'<div class="row" style="margin-top:8px;flex-wrap:wrap;gap:6px">'+selH('ev','model',o.model,'全部机型')+selH('ev','version',o.version,'全部版本')+'</div>'
    +qH('ev','搜关键词 / 账户 / 昵称')
    +'<div class="sub" id="evcnt" style="margin-top:8px">匹配 '+(d.total||0)+' 条，已显示 '+EVOFF+' 条</div></div>';
  h+='<div class="card"><h2>最近事件</h2><div class="scroll"><table><tr><th>时间</th><th>服务</th><th>行为</th><th>机型</th><th>版本</th><th>账户</th><th>IP</th></tr>'
    +EVROWS.map(rowEv).join('')+'</table></div>'
    +'<div class="row" style="margin-top:10px"><button class="mini" id="evmore" onclick="moreEvents()">加载更多</button></div></div>';
  $('#body').innerHTML=h;
  syncF('ev');
  updMoreBtn();
}
async function moreEvents(){
  const d=await api('/api/admin/events'+fsQS('ev')+'&limit=80&offset='+EVOFF);
  EVROWS=EVROWS.concat(d.events||[]); EVOFF=EVROWS.length;
  const tb=document.querySelector('#body .scroll table');
  if(tb){tb.innerHTML='<tr><th>时间</th><th>服务</th><th>行为</th><th>机型</th><th>版本</th><th>账户</th><th>IP</th></tr>'+EVROWS.map(rowEv).join('')}
  const c=document.getElementById('evcnt');
  if(c)c.textContent='匹配 '+EVTOTAL+' 条，已显示 '+EVROWS.length+' 条';
  updMoreBtn();
}
function updMoreBtn(){
  const b=document.getElementById('evmore');
  if(!b)return;
  if(EVTOTAL&&EVROWS.length>=EVTOTAL){b.textContent='已全部加载';b.disabled=true}
  else{b.textContent='加载更多';b.disabled=false}
}
async function renderUsers(){
  const d=await api('/api/admin/users'+fsQS('us'));
  const ps=((DASH&&DASH.products)||[]).map(function(p){return {v:p.product,c:p.events}});
  let h='<div class="card"><h2>筛选</h2>'+rangeH('us')
    +'<div class="row" style="margin-top:8px">'+selH('us','product',ps,'全部服务')+'</div>'
    +qH('us','搜 UID / 昵称')
    +'<div class="sub" style="margin-top:8px">共 '+(d.users||[]).length+' 个账户</div></div>';
  h+='<div class="card"><h2>用户</h2><div class="sub">按酷安账户聚合，点任意一行看他用过哪些服务与全部日志</div>'
    +'<div class="scroll" style="margin-top:10px"><table><tr><th>UID/昵称</th><th>用过</th><th>设备</th><th>事件</th><th>最后活跃</th></tr>'
    +(d.users||[]).map(function(x){
      var tags=(x.products||'').split(',').filter(Boolean).map(function(pp){return '<span class="tag">'+esc(plabel(pp))+'</span>'}).join(' ');
      return '<tr style="cursor:pointer" onclick="openUser(\\''+esc(x.key)+'\\')"><td>'+esc(x.name||x.uid||'-')+'</td><td>'+tags+'</td><td>'+x.devices+'</td><td>'+x.events+'</td><td>'+fmt(x.last_seen)+'</td></tr>';
    }).join('')+'</table></div>'
    +((d.users&&d.users.length)?'':'<div class="sub">没有匹配的用户</div>')+'</div>';
  $('#body').innerHTML=h;
  syncF('us');
}

function plabel(p){return ({hyperflow:'HyperFlow',hyperisland:'录屏项目',demusteps:'DemuSteps',demuconnect:'DemuConnect',slim:'Demu轻册',elevate:'Demu提权',hookmod:'历史酷安模块'})[p]||p}

async function editProduct(){
  const k=prompt('产品标识（英文小写，与上报的 product 字段一致），例：hyperflow、demusteps','');
  if(!k) return;
  const l=prompt('显示名称，例：HyperFlow','');
  if(!l) return;
  const r=await fetch('/api/admin/product/save',{method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify({key:k,label:l})});
  const d=await r.json().catch(()=>({}));
  if(!d.ok) return alert(d.error||'保存失败');
  alert('已保存');
  renderOverview();
}

async function openUser(key){USERKEY=key;UF={product:'',event:'',version:'',model:'',range:'',q:''};VIEW='users';await renderUser()}
async function backUsers(){USERKEY='';await render()}

async function renderUser(){
  const d=await api('/api/admin/user?key='+encodeURIComponent(USERKEY)+userQS());
  const o=d.options||{};
  const ranges=[['','全部'],['1','今天'],['7','近 7 天'],['30','近 30 天']];
  $('#body').innerHTML=\`
  <div class="card">
    <div style="display:flex;justify-content:space-between;align-items:flex-start;gap:10px">
      <div><h1 style="font-size:18px;margin-bottom:2px">\${esc(USERKEY)}</h1>
        <div class="sub">用过 \${(d.products||[]).length} 个服务 · \${(d.devices||[]).length} 台设备 · \${d.total} 条匹配日志</div></div>
      <button class="mini" onclick="backUsers()">返回</button>
    </div>
    <div style="margin-top:10px">\${(d.products||[]).map(p=>\`<div class="bar"><div class="name">\${esc(plabel(p.product))}</div>
      <div class="track"><div class="fill" style="width:\${Math.round((p.n/Math.max(1,...d.products.map(q=>q.n)))*100)}%"></div></div>
      <div class="c">\${p.n}</div></div>\`).join('') || '<div class="sub">这个账户还没有日志</div>'}</div>
  </div>
  <div class="card"><h2>筛选</h2>
    <div class="row" style="flex-wrap:wrap;gap:6px">
      \${ranges.map(([v,l])=>\`<div class="tab \${UF.range===v?'on':''}" onclick="setUF('range','\${v}')">\${l}</div>\`).join('')}
    </div>
    <div class="row" style="margin-top:8px">
      <select id="fp" onchange="setUF('product',this.value)" style="flex:1">
        <option value="">全部服务</option>
        \${(d.products||[]).map(p=>\`<option value="\${p.product}" \${UF.product===p.product?'selected':''}>\${esc(plabel(p.product))}</option>\`).join('')}
      </select>
    </div>
    <div class="row" style="margin-top:8px">
      <select id="fe" onchange="setUF('event',this.value)" style="flex:1">
        <option value="">全部行为</option>
        \${(o.events||[]).map(x=>\`<option value="\${esc(x.v)}" \${UF.event===x.v?'selected':''}>\${esc(x.v)} · \${x.c}</option>\`).join('')}
      </select>
    </div>
    <div class="row" style="margin-top:8px">
      <select id="fv" onchange="setUF('version',this.value)" style="flex:1">
        <option value="">全部版本</option>
        \${(o.versions||[]).map(x=>\`<option value="\${esc(x.v)}" \${UF.version===x.v?'selected':''}>\${esc(x.v)} · \${x.c}</option>\`).join('')}
      </select>
    </div>
    <div class="row" style="margin-top:8px">
      <select id="fm" onchange="setUF('model',this.value)" style="flex:1">
        <option value="">全部机型</option>
        \${(o.models||[]).map(x=>\`<option value="\${esc(x.v)}" \${UF.model===x.v?'selected':''}>\${esc(x.v)} · \${x.c}</option>\`).join('')}
      </select>
    </div>
    <div class="row" style="margin-top:8px"><input id="fq" placeholder="在日志内容里搜关键词" value="\${esc(UF.q)}">
      <button class="mini" onclick="setUF('q',$('#fq').value.trim())">搜索</button>
      <button class="mini" onclick="resetUF()">重置</button></div>
  </div>
  <div class="card"><h2>日志</h2><div class="scroll" id="tl">加载中…</div>
    <div style="margin-top:10px" id="more"></div></div>\`;
  $('#tl').innerHTML=\`<table><tr><th>时间</th><th>服务</th><th>行为</th><th>机型</th><th>版本</th><th>设备</th><th>IP</th></tr>\`
    + (d.events||[]).map(x=>\`<tr><td>\${fmt(x.ts)}</td><td>\${esc(plabel(x.product))}</td><td>\${esc(x.event)}</td>
        <td>\${esc(x.model||'-')}</td><td>\${esc(x.version_name||'-')}</td><td>\${esc((x.device_id||'').slice(0,12))}</td><td>\${esc(x.ip||'-')}</td></tr>\`).join('')
    + '</table>';
  if(d.events&&d.events.length>=80) $('#more').innerHTML='<div class="sub">只显示最近 80 条，用筛选收窄范围</div>';
}
function userQS(){
  const p=[];
  if(UF.product)p.push('product='+encodeURIComponent(UF.product));
  if(UF.event)p.push('event='+encodeURIComponent(UF.event));
  if(UF.version)p.push('version='+encodeURIComponent(UF.version));
  if(UF.model)p.push('model='+encodeURIComponent(UF.model));
  if(UF.q)p.push('q='+encodeURIComponent(UF.q));
  if(UF.range){const d0=Number(UF.range);if(d0>0){const from=Date.now()-d0*86400000;if(d0===1){const s=new Date();s.setHours(0,0,0,0);p.push('from='+s.getTime())}else p.push('from='+from)}}
  return p.length?('&'+p.join('&')):'';
}
function syncUF(){
  const set=(id,v)=>{const e=document.getElementById(id);if(e)e.value=v||''};
  set('fp',UF.product);set('fe',UF.event);set('fv',UF.version);set('fm',UF.model);
  const q=document.getElementById('fq'); if(q)q.value=UF.q||'';
}
async function setUF(k,v){
  const sc=document.scrollingElement||document.documentElement, st=sc.scrollTop;
  UF[k]=v;await renderUser();
  syncUF();sc.scrollTop=st;
}
async function resetUF(){
  const sc=document.scrollingElement||document.documentElement, st=sc.scrollTop;
  UF={product:'',event:'',version:'',model:'',range:'',q:''};await renderUser();
  syncUF();sc.scrollTop=st;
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
async function renderPortal(){
  $('#body').innerHTML=\`<div class="card"><h2>后台权限</h2>
    <div class="sub">账户来自 Demu 账户中心；超级管理员（is_admin）默认可进，其他账户要在这里开通。</div>
    <div class="scroll" id="t" style="margin-top:10px">加载中…</div></div>\`;
  const d=await api('/api/admin/portal');
  const g=d.granted||{};
  $('#t').innerHTML=\`<table><tr><th>账户</th><th>昵称</th><th>身份</th><th>后台权限</th><th></th></tr>\`
    + (d.accounts||[]).map(a=>{
        const gr=g[a.id];
        const role = a.is_admin ? '超级管理员' : (gr ? (gr.role==='super'?'管理员(可管理)':'只读') : '—');
        const can = a.is_admin ? '' : (gr
          ? \`<button class="mini" onclick="grant(\${a.id},'revoke')">收回</button>\`
          : \`<button class="mini" onclick="grant(\${a.id},'viewer')">开通只读</button><button class="mini" onclick="grant(\${a.id},'super')">开通管理</button>\`);
        return \`<tr><td>\${esc(a.username)}</td><td>\${esc(a.nickname||'')}</td>
          <td><span class="tag \${a.is_admin?'super':''}">\${a.is_admin?'超级管理员':'普通账户'}</span></td>
          <td>\${role}</td><td>\${can}</td></tr>\`;
      }).join('')
    + '</table><div class="hint">超级管理员由账户中心的 is_admin 决定，不在这里改。</div>';
}
async function grant(id,role){
  const body = role==='revoke' ? {action:'revoke',demu_id:id} : {action:'grant',demu_id:id,role:(role==='super'?'super':'viewer'),products:'all'};
  const r=await fetch('/api/admin/portal',{method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify(body)});
  const d=await r.json(); if(!d.ok)alert(d.error||'失败'); renderPortal();
}
function bars(arr,max){
  if(!arr||!arr.length)return '<div class="sub">暂无数据</div>';
  return arr.map(x=>\`<div class="bar"><div class="name">\${esc(x.k)}</div><div class="track"><div class="fill" style="width:\${Math.round(x.c/max*100)}%"></div></div><div class="c">\${x.c}</div></div>\`).join('');
}
boot();
</script></body></html>`;
