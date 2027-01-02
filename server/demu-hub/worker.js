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

/* ---------------- 多平台粉丝（酷安 / B站 / 抖音） ---------------- */
const PLATFORMS = {
  coolapk: { label: '酷安', idLabel: '酷安 UID', note: '后台直抓' },
  bili: { label: 'B站', idLabel: 'B站 UID', note: '国内服务器推送' },
  douyin: { label: '抖音', idLabel: '抖音号或 sec_uid', note: '国内服务器推送' },
};
const PLATFORM_ORDER = ['coolapk', 'bili', 'douyin'];
const STALE_MS = 12 * 3600 * 1000;   // 超过 12 小时没更新算陈旧
const DEAD_MS = 72 * 3600 * 1000;    // 超过 3 天没更新算不可用
// 推送鉴权（各平台轮询跑在国内服务器，抓完推上来）
const PUSH_KEY = 'demu1795854387sync';

let SCHEMA_READY = false;
async function ensureSchema(env) {
  if (SCHEMA_READY) return;
  await env.DB.prepare(
    `CREATE TABLE IF NOT EXISTS platform_fans(
       platform TEXT NOT NULL,
       uid TEXT NOT NULL,
       name TEXT NOT NULL DEFAULT '',
       extra TEXT NOT NULL DEFAULT '',
       updated_at INTEGER NOT NULL,
       PRIMARY KEY(platform, uid))`
  ).run();
  await env.DB.prepare(
    'CREATE INDEX IF NOT EXISTS idx_pf_plat ON platform_fans(platform, updated_at)'
  ).run();
  SCHEMA_READY = true;
}

// 平台健康度：ok / stale / down，以及是否还能继续用
function healthOf(updatedAt, count) {
  if (!updatedAt || !count) return 'down';
  const age = Date.now() - Number(updatedAt);
  if (age > DEAD_MS) return 'down';
  if (age > STALE_MS) return 'stale';
  return 'ok';
}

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
    await ensureSchema(env).catch(() => {});

    // ---- 公开接口
    if (path === '/api/collect') {
      if (req.method !== 'POST') return json({ ok: false, error: 'POST only' }, 405);
      return collect(req, env);
    }
    if (path === '/api/verify') return verify(req, env);

    // ---- 贡献名单（App 致谢页远程配置；加人/补条目/换头像都不必重新出包）
    if (path === '/api/contributors') return contributorsPublic(env);
    if (path === '/api/contributors/submit' && req.method === 'POST')
      return contributorsSubmit(req, env);
    // 反馈附图：先单张上传拿 id，再和文本一起提交（图片存 SQLite，备份 hub.db 就带走）
    if (path === '/api/contributors/upload' && req.method === 'POST')
      return contributorsUpload(req, env);
    if (path === '/api/contributors/image') return contributorsImage(url, env);
    // 我提过的反馈：按酷安 uid 或设备标识查，重装/重新激活后照样能查到
    if (path === '/api/contributors/mine') return contributorsMine(url, env);
    // 改进度：作者在后台点一下就走这里，状态与历史一起落库
    if (path === '/api/contributors/progress' && req.method === 'POST')
      return contributorsProgress(req, env);
    // 简陋后台：一个 HTML 页，列出反馈、点按钮改进度，不用另开系统
    if (path === '/admin/contributors') return adminContributors(url, env);
    if (path === '/api/contributors/admin/list') return contributorsAdminList(req, env);
    if (path === '/api/fans/health') return fansHealth(env);
    if (path === '/api/fans/push' && req.method === 'POST') return fansPush(req, env);
    // 抓取 Coolapk 粉丝名单（CF 出口 + 酷安 App 凭证直连），用推送密钥鉴权，供定时任务与运维手动触发
    if (path === '/api/fans/fetch' && req.method === 'POST') {
      if ((req.headers.get('x-push-key') || '') !== PUSH_KEY) return json({ ok: false, error: 'unauthorized' }, 401);
      const out = await refreshFansInternal(env);
      return json(out, out.ok ? 200 : 502);
    }
    // 粉丝核对：给闸门轮查用。名单不新鲜时明确告诉调用方「别据此吊销」
    if (path === '/api/fans/check') {
      if ((req.headers.get('x-push-key') || '') !== PUSH_KEY) return json({ ok: false, error: 'unauthorized' }, 401);
      // 表里哔哩哔哩记作 bili、抖音记作 douyin，这里把外部叫法归一
      const pfIn = (url.searchParams.get('platform') || 'coolapk').trim().toLowerCase();
      const pf = pfIn === 'bilibili' ? 'bili' : pfIn;
      const uid = (url.searchParams.get('uid') || '').trim();
      if (!uid) return json({ ok: false, error: 'missing uid' }, 400);
      let updatedAt = 0, count = 0, hit = null;
      if (pf === 'coolapk') {
        const m = await q1(env, "SELECT v FROM meta WHERE k='fans:updated_at'");
        updatedAt = m ? Number(m.v) : 0;
        const c = await q1(env, 'SELECT COUNT(*) AS c FROM fans');
        count = c ? Number(c.c) : 0;
        hit = await q1(env, 'SELECT uid,name FROM fans WHERE uid=?', uid);
      } else {
        const st = await pfStat(env, pf);
        updatedAt = Number(st.updatedAt || 0); count = Number(st.count || 0);
        hit = await q1(env, 'SELECT uid,name FROM platform_fans WHERE platform=? AND uid=?', pf, uid);
      }
      const age = updatedAt ? Date.now() - updatedAt : Infinity;
      return json({
        ok: true, platform: pf, uid, isFan: !!hit, name: hit ? hit.name : '',
        updatedAt, count, accused: (updatedAt ? new Date(updatedAt).toISOString() : ''),
        ageHours: updatedAt ? Math.round(age / 3600000) : -1,
        fresh: age < FANS_FRESH_MS,
      });
    }

    // 酷安评论 / 私信（闸门核对用；凭证与编译号跟抓粉丝共用同一套）
    if (path === '/api/cp/replies') {
      if ((req.headers.get('x-push-key') || '') !== PUSH_KEY) return json({ ok: false, error: 'unauthorized' }, 401);
      const id = (url.searchParams.get('feed_id') || '').trim();
      const page = (url.searchParams.get('page') || '1').trim();
      if (!id) return json({ ok: false, error: 'missing feed_id' }, 400);
      const j = await cpApi(env, '/v6/feed/replyList?id=' + encodeURIComponent(id) + '&page=' + page +
        '&listType=lastupdate_desc&discussMode=1&feedType=feed&blockStatus=0&fromFeedAuthor=0');
      if (!j) return json({ ok: false, error: 'cp_unavailable' }, 502);
      const items = (j.data || []).map((x) => ({
        uid: String(x.uid || ''), name: x.username || '', text: x.message || '',
        time: Number(x.dateline || 0),
      }));
      return json({ ok: true, items });
    }
    if (path === '/api/cp/dm') {
      if ((req.headers.get('x-push-key') || '') !== PUSH_KEY) return json({ ok: false, error: 'unauthorized' }, 401);
      const j = await cpApi(env, '/v6/message/list?page=1');
      if (!j) return json({ ok: false, error: 'cp_unavailable' }, 502);
      const items = (j.data || []).map((x) => ({
        uid: String(x.fromuid || ''), name: x.fromusername || '', text: x.message || '',
        time: Number(x.dateline || x.lastupdate || 0), ukey: x.ukey || '',
      }));
      return json({ ok: true, items });
    }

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
      return withUser(req, env, (u) => refreshFans(env, u, url));
    if (path === '/api/admin/portal') return withUser(req, env, (u) => portal(req, env, url, u));
    if (path === '/api/admin/product/save' && req.method === 'POST')
      return withUser(req, env, (u) => productSave(req, env, u));

    if (path === '/admin' || path === '/') return html(req, env);
    return json({ ok: false, error: 'not found', path: path, url: req.url }, 404);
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
  await env.DB.prepare(`CREATE TABLE IF NOT EXISTS contributor_images (
    id TEXT PRIMARY KEY,
    mime TEXT,
    data TEXT,
    size INTEGER,
    created_at INTEGER
  )`).run();
  // 反馈进度：一条反馈的状态可以一步步往前走，每一步都留时间与备注（后台改，App 里能看见）
  await env.DB.prepare(`CREATE TABLE IF NOT EXISTS contributor_progress (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    submission_id INTEGER, state TEXT, note TEXT, at INTEGER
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
    'ALTER TABLE contributor_submissions ADD COLUMN images TEXT',
    'ALTER TABLE contributor_submissions ADD COLUMN result TEXT',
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
       (name, platform, uid, coolapk_name, device_id, kind, text, app_version, device, log, images, created_at, state)
       VALUES (?,?,?,?,?,?,?,?,?,?,?,?,'new')`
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
      (() => {
        const list = Array.isArray(b && b.images) ? b.images : [];
        return JSON.stringify(list.slice(0, 6).map((x) => String(x).slice(0, 64)));
      })(),
      Math.floor(Date.now() / 1000)
    ).run();
    return json({ ok: true });
  } catch (e) {
    return json({ ok: false, error: String(e && e.message ? e.message : e) }, 500);
  }
}

/* ---------------- 反馈附图 ---------------- */
// 单张上限按 base64 长度算（约 900KB 原始数据）；客户端上传前已经压到长边 1440、JPEG 70
const IMG_MAX_B64 = 1300 * 1024;

async function contributorsUpload(req, env) {
  let b = {};
  try { b = await req.json(); } catch {}
  let data = String((b && b.data) || '').replace(/^data:[^,]*,/, '');
  if (!data) return json({ ok: false, error: '没有图片数据' }, 400);
  if (data.length > IMG_MAX_B64) return json({ ok: false, error: '图片太大了，换一张或者少选几张' }, 413);
  let mime = String((b && b.mime) || 'image/jpeg').toLowerCase().trim();
  if (!/^image\/(jpeg|jpg|png|webp)$/.test(mime)) mime = 'image/jpeg';
  if (mime === 'image/jpg') mime = 'image/jpeg';
  const id = (globalThis.crypto && typeof globalThis.crypto.randomUUID === 'function')
    ? globalThis.crypto.randomUUID().replace(/-/g, '')
    : Math.random().toString(36).slice(2) + Date.now().toString(36);
  const origin = (() => { try { return new URL(req.url).origin; } catch { return 'https://admin.handemu.com'; } })();
  try {
    await ensureContribSchema(env);
    await env.DB.prepare(
      'INSERT INTO contributor_images (id, mime, data, size, created_at) VALUES (?,?,?,?,?)'
    ).bind(id, mime, data, data.length, Math.floor(Date.now() / 1000)).run();
    return json({ ok: true, id, url: origin + '/api/contributors/image?id=' + id });
  } catch (e) {
    return json({ ok: false, error: String(e && e.message ? e.message : e) }, 500);
  }
}

async function contributorsImage(url, env) {
  const id = String(url.searchParams.get('id') || '').trim();
  if (!/^[a-z0-9]{8,64}$/i.test(id)) return new Response('bad id', { status: 400 });
  const row = await q1(env, 'SELECT mime, data FROM contributor_images WHERE id=?', id);
  if (!row) return new Response('not found', { status: 404 });
  let buf;
  try { buf = Buffer.from(String(row.data), 'base64'); } catch { return new Response('bad data', { status: 500 }); }
  return new Response(buf, {
    status: 200,
    headers: {
      'content-type': row.mime || 'image/jpeg',
      'cache-control': 'public, max-age=31536000, immutable',
    },
  });
}

/* 进度阶段：后台点按钮改的就是这几个，App 里按顺序画成时间线。
   「暂不采纳」是终态分支，走到它就不再往前。 */
const PROGRESS_STATES = ['new', 'reading', 'accepted', 'doing', 'done', 'rejected'];
const STATE_LABEL = {
  new: '已收到', reading: '已查看', accepted: '已立项',
  doing: '开发中', done: '已完成', rejected: '暂不采纳',
};

async function contributorsProgress(req, env) {
  if ((req.headers.get('x-admin-key') || '') !== PUSH_KEY) {
    return json({ ok: false, error: 'unauthorized' }, 401);
  }
  let body;
  try { body = await req.json(); } catch { return json({ ok: false, error: 'invalid json' }, 400); }
  const id = Number(body && body.id ? body.id : 0);
  const state = String((body && body.state) || '').trim();
  const note = String((body && body.note) || '').trim().slice(0, 500);
  if (!id || !PROGRESS_STATES.includes(state)) return json({ ok: false, error: 'bad id or state' }, 400);
  try {
    await ensureContribSchema(env);
    const row = await q1(env, 'SELECT id FROM contributor_submissions WHERE id=?', id);
    if (!row) return json({ ok: false, error: 'not found' }, 404);
    const now = Math.floor(Date.now() / 1000);
    await env.DB.prepare('UPDATE contributor_submissions SET state=? WHERE id=?').bind(state, id).run();
    await env.DB.prepare(
      'INSERT INTO contributor_progress (submission_id, state, note, at) VALUES (?,?,?,?)'
    ).bind(id, state, note, now).run();
    return json({ ok: true, id, state, at: now });
  } catch (e) {
    return json({ ok: false, error: String(e && e.message ? e.message : e) }, 500);
  }
}

/* 简陋后台页：不开新系统，作者拿 key 打开就能看反馈、点按钮推进度。
   页面数据走 /api/contributors/admin/list，改状态走 /api/contributors/progress。 */
async function adminContributors(url, env) {
  const key = String(url.searchParams.get('key') || '');
  if (key !== PUSH_KEY) {
    return new Response('unauthorized', { status: 401, headers: { 'content-type': 'text/plain; charset=utf-8' } });
  }
  const html = [
    '<!doctype html><html lang="zh-CN"><head><meta charset="utf-8">',
    '<meta name="viewport" content="width=device-width,initial-scale=1">',
    '<title>反馈管理</title><style>',
    'body{font:15px/1.5 -apple-system,"Noto Sans SC",sans-serif;margin:0;padding:16px;background:#f6f6f6;color:#111}',
    'h1{font-size:20px;margin:0 0 4px}.sub{color:#666;font-size:13px;margin-bottom:16px}',
    '.card{background:#fff;border-radius:14px;padding:14px;margin-bottom:12px;box-shadow:0 1px 2px rgba(0,0,0,.06)}',
    '.meta{color:#666;font-size:12px;margin-bottom:6px}.text{white-space:pre-wrap;margin:6px 0}',
    '.badge{display:inline-block;padding:2px 8px;border-radius:8px;background:#eef2ff;color:#3355ff;font-size:12px}',
    '.row{display:flex;flex-wrap:wrap;gap:8px;margin-top:10px}',
    'button{border:0;border-radius:10px;padding:8px 12px;background:#eef2ff;color:#3355ff;font-size:13px;cursor:pointer}',
    'button.on{background:#3355ff;color:#fff}input{flex:1;min-width:180px;border:1px solid #e3e3e3;border-radius:10px;padding:8px 10px;font-size:13px}',
    'img{width:84px;height:84px;object-fit:cover;border-radius:10px;margin:6px 6px 0 0}',
    'details{margin-top:8px;font-size:12px;color:#555}pre{white-space:pre-wrap;background:#fafafa;padding:8px;border-radius:8px;max-height:240px;overflow:auto}',
    '</style></head><body><h1>反馈管理</h1>',
    '<div class="sub">点状态就落库，App 里那条反馈的进度会跟着变。</div><div id="list">加载中…</div>',
    '<script>',
    'const KEY=' + JSON.stringify(PUSH_KEY) + ';',
    'const LABEL=' + JSON.stringify(STATE_LABEL) + ';',
    'const STATES=' + JSON.stringify(PROGRESS_STATES) + ';',
    'const esc=s=>String(s==null?"":s).replace(/[&<>]/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;"}[c]));',
    'async function load(){const r=await fetch("/api/contributors/admin/list",{headers:{"x-admin-key":KEY}});',
    'const d=await r.json();const box=document.getElementById("list");',
    'if(!d.ok){box.textContent="加载失败："+(d.error||"");return}',
    'if(!d.items.length){box.textContent="还没有反馈";return}',
    'box.innerHTML=d.items.map(it=>{',
    'const btns=STATES.map(s=>`<button class="${it.state===s?"on":""}" onclick="setState(${it.id},${JSON.stringify(s)})">${LABEL[s]}</button>`).join("");',
    'const imgs=(it.images||[]).map(id=>`<img src="/api/contributors/image?id=${id}" alt="">`).join("");',
    'const steps=(it.progress||[]).map(p=>`${LABEL[p.state]||p.state}${p.at?" · "+new Date(p.at*1000).toLocaleString("zh-CN"):""}${p.note?" · "+esc(p.note):""}`).join("<br>");',
    'return `<div class="card"><div class="meta">#${it.id} · ${it.kind||"反馈"} · ${esc(it.coolapkName||it.name||"")} ${it.uid?("("+it.uid+")"):""} · ${new Date((it.at||0)*1000).toLocaleString("zh-CN")} · ${it.version||""}</div>`',
    '+`<span class="badge">${LABEL[it.state]||it.state}</span><div class="text">${esc(it.text)}</div>${imgs}`',
    '+`<details><summary>进度记录</summary>${steps||"（空）"}</details>`',
    '+`<details><summary>运行日志</summary><pre>${esc(it.log||"")}</pre></details>`',
    '+`<div class="row">${btns}<input id="n${it.id}" placeholder="备注（可选，会显示在 App 里）">`',
    '+`<button class="notebtn" data-id="${it.id}" data-state="${it.state}">更新并附备注</button></div></div>`;',
    '}).join("")}',
    'async function setState(id,state,note){const r=await fetch("/api/contributors/progress",{method:"POST",',
    'headers:{"x-admin-key":KEY,"content-type":"application/json"},body:JSON.stringify({id,state,note:note||""})});',
    'const d=await r.json();if(!d.ok)alert("失败："+(d.error||""));await load()}',
    'document.addEventListener("click",e=>{const b=e.target.closest(".notebtn");if(!b)return;',
    'const n=document.getElementById("n"+b.dataset.id);setState(b.dataset.id,b.dataset.state,n?n.value:"")});',
    'load();',
    '</script></body></html>',
  ].join('\n');
  return new Response(html, { status: 200, headers: { 'content-type': 'text/html; charset=utf-8' } });
}

async function contributorsAdminList(req, env) {
  if ((req.headers.get('x-admin-key') || '') !== PUSH_KEY) {
    return json({ ok: false, error: 'unauthorized' }, 401);
  }
  try {
    await ensureContribSchema(env);
    const r = await env.DB.prepare(
      `SELECT id, kind, text, state, images, log, created_at, app_version, uid, coolapk_name, name, device_id
       FROM contributor_submissions ORDER BY id DESC LIMIT 100`
    ).all();
    const rows = r.results || [];
    const ids = rows.map((x) => x.id);
    let steps = [];
    if (ids.length) {
      const qs = ids.map(() => '?').join(',');
      const pr = await env.DB.prepare(
        `SELECT submission_id, state, note, at FROM contributor_progress
         WHERE submission_id IN (${qs}) ORDER BY at ASC, id ASC`
      ).bind(...ids).all();
      steps = pr.results || [];
    }
    const items = rows.map((row) => {
      let imgs = [];
      try { imgs = JSON.parse(row.images || '[]'); } catch {}
      return {
        id: row.id, kind: row.kind || '', text: row.text || '', state: row.state || 'new',
        images: Array.isArray(imgs) ? imgs : [], log: row.log || '', at: row.created_at || 0,
        version: row.app_version || '', uid: row.uid || '', coolapkName: row.coolapk_name || '',
        deviceId: row.device_id || '',
        name: row.name || '',
        progress: steps.filter((x) => x.submission_id === row.id),
      };
    });
    return json({ ok: true, items });
  } catch (e) {
    return json({ ok: false, error: String(e && e.message ? e.message : e) }, 500);
  }
}

async function contributorsMine(url, env) {
  const uid = String(url.searchParams.get('uid') || '').trim();
  const dev = String(url.searchParams.get('device') || '').trim();
  if (!uid && !dev) return json({ ok: true, items: [] });
  try {
    await ensureContribSchema(env);
    const r = await env.DB.prepare(
      `SELECT id, kind, text, state, result, images, created_at, app_version
       FROM contributor_submissions
       WHERE (uid != '' AND uid = ?) OR (device_id != '' AND device_id = ?)
       ORDER BY id DESC LIMIT 50`
    ).bind(uid, dev).all();
    const ids = (r.results || []).map((row) => row.id);
    let steps = [];
    if (ids.length) {
      const qs = ids.map(() => '?').join(',');
      const pr = await env.DB.prepare(
        `SELECT submission_id, state, note, at FROM contributor_progress
         WHERE submission_id IN (${qs}) ORDER BY at ASC, id ASC`
      ).bind(...ids).all();
      steps = pr.results || [];
    }
    const items = (r.results || []).map((row) => {
      let imgs = [];
      try { imgs = JSON.parse(row.images || '[]'); } catch {}
      return {
        id: row.id,
        kind: row.kind || '',
        text: row.text || '',
        state: row.state || 'new',
        result: row.result || '',
        version: row.app_version || '',
        at: row.created_at || 0,
        images: Array.isArray(imgs) ? imgs.slice(0, 6) : [],
        // 没有进度记录的老反馈，用"已收到"补第一步，App 里进度条才不会是空的
        progress: steps.filter((x) => x.submission_id === row.id).map((x) => ({
          state: x.state || 'new',
          note: x.note || '',
          at: x.at || 0,
        })).concat(
          steps.some((x) => x.submission_id === row.id)
            ? []
            : [{ state: row.state || 'new', note: '', at: row.created_at || 0 }]
        ),
      };
    });
    return json({ ok: true, items });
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
  const platform = (u.searchParams.get('platform') || '').trim().toLowerCase();
  const uid = (u.searchParams.get('uid') || '').trim();
  const name = (u.searchParams.get('name') || '').trim();
  if (!uid && !name) return json({ known: false, found: false, message: '缺少 uid 或 name' }, 400);
  if (platform && !PLATFORMS[platform])
    return json({ ok: false, error: '未知平台，可选 coolapk / bili / douyin' }, 400);

  const targets = platform ? [platform] : PLATFORM_ORDER;
  // 判定范围：指定平台就只认那个平台；不指定时按老行为只认酷安，
  // 免得抖音/B站的同名昵称冒充酷安粉丝
  const scoped = platform ? [platform] : ['coolapk'];

  const stats = {};
  const hits = {};
  for (const p of targets) {
    stats[p] = await pfStat(env, p);
    hits[p] = await pfMatch(env, p, uid, name);
  }

  const primary = platform || 'coolapk';
  const primaryStat = stats[primary] || { count: 0, updatedAt: 0, health: 'down' };
  const firstHit = scoped.map((p) => ({ p, m: hits[p] })).find((x) => x.m);

  return json({
    platform: platform || 'any',
    known: scoped.some((p) => (stats[p]?.count || 0) > 0),
    found: !!firstHit,
    count: primaryStat.count || 0,
    updatedAt: primaryStat.updatedAt ? new Date(primaryStat.updatedAt).toISOString() : '',
    health: primaryStat.health || 'down',
    match: firstHit ? firstHit.m : null,
    key: uid ? 'uid' : 'name',
    account: {
      uid: (firstHit ? firstHit.m.uid : uid) || uid,
      name: (firstHit ? firstHit.m.name : name) || name,
      platform: firstHit ? firstHit.p : primary,
      source: firstHit ? 'fans' : 'input',
    },
    platforms: Object.fromEntries(
      targets.map((p) => [
        p,
        {
          found: !!hits[p],
          count: stats[p]?.count || 0,
          updatedAt: stats[p]?.updatedAt ? new Date(stats[p].updatedAt).toISOString() : '',
          health: stats[p]?.health || 'down',
        },
      ])
    ),
  });
}

// 某平台名单统计（优先新表，酷安回退老的 fans 表）
async function pfStat(env, platform) {
  const row = await env.DB.prepare(
    'SELECT COUNT(*) c, MAX(updated_at) t FROM platform_fans WHERE platform = ?'
  ).bind(platform).first().catch(() => null);
  let count = row?.c || 0;
  let updatedAt = row?.t || 0;
  if (platform === 'coolapk' && !count) {
    const legacy = await env.DB.prepare('SELECT COUNT(*) c FROM fans').first().catch(() => null);
    const metaRow = await env.DB.prepare("SELECT v FROM meta WHERE k='fans:updated_at'").first().catch(() => null);
    count = legacy?.c || 0;
    updatedAt = metaRow ? Number(metaRow.v) : 0;
  }
  return { count, updatedAt, health: healthOf(updatedAt, count) };
}

// 名单里找人：UID 精确 → 昵称精确 → 昵称前缀
async function pfMatch(env, platform, uid, name) {
  const q = async (sql, ...args) => {
    try { return await env.DB.prepare(sql).bind(...args).first(); } catch { return null; }
  };
  if (uid) {
    const m = await q('SELECT uid,name FROM platform_fans WHERE platform = ? AND uid = ?', platform, uid);
    if (m) return m;
    if (platform === 'coolapk') return await q('SELECT uid,name FROM fans WHERE uid = ?', uid);
    return null;
  }
  let m = await q('SELECT uid,name FROM platform_fans WHERE platform = ? AND name = ? LIMIT 1', platform, name);
  if (!m) m = await q('SELECT uid,name FROM platform_fans WHERE platform = ? AND name LIKE ? LIMIT 1', platform, name + '%');
  if (!m && platform === 'coolapk') {
    m = await q('SELECT uid,name FROM fans WHERE name = ? LIMIT 1', name);
    if (!m) m = await q('SELECT uid,name FROM fans WHERE name LIKE ? LIMIT 1', name + '%');
  }
  return m;
}

// 三平台健康度（页面据此灰掉不可用的平台）
async function fansHealth(env) {
  const out = {};
  for (const p of PLATFORM_ORDER) {
    const st = await pfStat(env, p);
    out[p] = {
      label: PLATFORMS[p].label,
      count: st.count,
      updatedAt: st.updatedAt ? new Date(st.updatedAt).toISOString() : '',
      health: st.health,
      usable: st.health !== 'down',
      note: PLATFORMS[p].note,
    };
  }
  return json({ ok: true, platforms: out });
}

// 国内服务器抓完推上来（全量覆盖该平台）
async function fansPush(req, env) {
  const key = req.headers.get('x-sync-key') || '';
  if (key !== PUSH_KEY) return json({ ok: false, error: 'unauthorized' }, 401);

  let body;
  try { body = await req.json(); } catch { return json({ ok: false, error: 'invalid json' }, 400); }

  const platform = String(body.platform || '').trim().toLowerCase();
  if (!PLATFORMS[platform]) return json({ ok: false, error: 'unknown platform' }, 400);

  const list = Array.isArray(body.fans) ? body.fans : [];
  const full = body.full !== false;
  const ts = Number(body.ts) > 0 ? Number(body.ts) : Date.now();

  const clean = [];
  const seen = new Set();
  for (const x of list) {
    const id = String((x && (x.uid ?? x.id ?? x.mid ?? x.sec_uid)) || '').trim();
    if (!id || seen.has(id)) continue;
    seen.add(id);
    const extra = typeof x.extra === 'string' ? x.extra : JSON.stringify(x.extra || {});
    clean.push({ uid: id.slice(0, 80), name: String(x.name || x.nickname || '').slice(0, 120), extra: extra.slice(0, 500) });
  }

  for (let i = 0; i < clean.length; i += 50) {
    const chunk = clean.slice(i, i + 50);
    const values = chunk
      .map((x) => `(${sqlStr(platform)},${sqlStr(x.uid)},${sqlStr(x.name)},${sqlStr(x.extra)},${ts})`)
      .join(',');
    await env.DB.prepare(
      `INSERT INTO platform_fans(platform,uid,name,extra,updated_at) VALUES ${values}
       ON CONFLICT(platform,uid) DO UPDATE SET name=excluded.name, extra=excluded.extra, updated_at=excluded.updated_at`
    ).run();
  }
  if (full) {
    await env.DB.prepare('DELETE FROM platform_fans WHERE platform = ? AND updated_at != ?')
      .bind(platform, ts).run();
  }

  const total = await env.DB.prepare('SELECT COUNT(*) c FROM platform_fans WHERE platform = ?')
    .bind(platform).first().catch(() => null);

  await env.DB.prepare(
    "INSERT INTO meta(k,v) VALUES (?,?) ON CONFLICT(k) DO UPDATE SET v=excluded.v"
  ).bind(`pf:${platform}:updated_at`, String(ts)).run();
  await env.DB.prepare(
    "INSERT INTO meta(k,v) VALUES (?,?) ON CONFLICT(k) DO UPDATE SET v=excluded.v"
  ).bind(`pf:${platform}:count`, String(total?.c || 0)).run();

  return json({ ok: true, platform, count: total?.c || 0, pushed: clean.length, full });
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
  const platform = (url.searchParams.get('platform') || 'coolapk').trim().toLowerCase();
  if (!PLATFORMS[platform]) return json({ ok: false, error: 'unknown platform' }, 400);

  const q = (url.searchParams.get('q') || '').trim();
  let sql = 'SELECT uid,name,extra,updated_at FROM platform_fans WHERE platform = ?';
  const args = [platform];
  if (q) { sql += ' AND (uid LIKE ? OR name LIKE ?)'; args.push(`%${q}%`, `%${q}%`); }
  sql += ' ORDER BY updated_at DESC, uid LIMIT 300';
  const r = await env.DB.prepare(sql).bind(...args).all().catch(() => ({ results: [] }));
  let rows = r.results || [];

  // 酷安若还没推到新表，回退老的 fans 表，不让人看不到名单
  const st = await pfStat(env, platform);
  if (platform === 'coolapk' && !rows.length && st.count) {
    let ls = 'SELECT uid,name,updated_at FROM fans';
    const la = [];
    if (q) { ls += ' WHERE uid LIKE ? OR name LIKE ?'; la.push(`%${q}%`, `%${q}%`); }
    ls += ' ORDER BY uid LIMIT 300';
    const lr = await env.DB.prepare(ls).bind(...la).all().catch(() => ({ results: [] }));
    rows = lr.results || [];
  }

  return json({
    ok: true,
    platform,
    label: PLATFORMS[platform].label,
    health: st.health,
    count: st.count,
    updatedAt: st.updatedAt ? new Date(st.updatedAt).toISOString() : '',
    fans: rows,
  });
}

const UA_BASE = 'Dalvik/2.1.0 (Linux; U; Android 17; 23049RAD8C Build/CP2A.260605.016) (#Build; Redmi; 23049RAD8C; CP2A.260605.016; 17)';
const APP_VER = '16.7.5';
const APP_CODE = '2612081';   // 16.7.5 的真实编译号，酷安只认这个，按日期推算的一律 1032
const FANS_FRESH_MS = 30 * 3600 * 1000;   // 名单超过这个时长不参与吊销判断（哔哩哔哩每日同步一次，阈值放宽到 30 小时）

async function q1(env, sql, ...args) {
  const st = env.DB.prepare(sql);
  const r = await (args.length ? st.bind(...args) : st).all();
  const rows = (r && r.results) || [];
  return rows[0] || null;
}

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

/** 通用酷安 App 接口调用：评论、私信都走这里，凭证与编译号跟抓粉丝完全一致 */
async function cpApi(env, path, code) {
  if (!env.FANS_COOKIE || !env.FANS_TOKEN) return null;
  const c = String(code || APP_CODE);
  const ua = UA_BASE + ` +CoolMarket/${APP_VER}-${c}-community`;
  const r = await fetch('https://api.coolapk.com' + path, {
    headers: {
      Cookie: env.FANS_COOKIE,
      'X-App-Token': env.FANS_TOKEN,
      'X-App-Device': env.FANS_DEVICE || '',
      'X-App-Id': 'com.coolapk.market',
      'X-App-Version': APP_VER,
      'X-App-Code': c,
      'X-Api-Version': '16',
      'X-Sdk-Int': '37',
      'X-Sdk-Locale': 'zh-CN',
      'X-Requested-With': 'XMLHttpRequest',
      'X-App-Mode': 'community',
      'X-App-Supported': c,
      'User-Agent': ua,
    },
  });
  if (!r.ok) return null;
  const j = await r.json().catch(() => null);
  if (j && j.status !== undefined && j.status !== 0) return null;
  return j;
}

async function refreshFans(env, u, url) {
  if (!isSuper(u)) return json({ ok: false, error: '仅超级管理员可刷新名单' }, 403);
  const platform = (url?.searchParams.get('platform') || 'coolapk').trim().toLowerCase();
  if (platform !== 'coolapk')
    return json({ ok: false, error: `${PLATFORMS[platform]?.label || platform} 名单由国内服务器抓取后推送，后台不直抓` }, 400);
  const out = await refreshFansInternal(env);
  return json(out, out.ok ? 200 : 502);
}

async function refreshFansInternal(env) {
  if (!env.FANS_COOKIE || !env.FANS_TOKEN) return { ok: false, error: '未配置酷安凭证' };
  const uid = env.FANS_UID || '4112338';

  let code = null;
  let first = null;
  for (const c of [APP_CODE, ...dateCodes()]) {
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

  // 同步写进多平台表，页面和 /verify 统一走 platform_fans
  for (let i = 0; i < all.length; i += 50) {
    const chunk = all.slice(i, i + 50);
    const values = chunk.map((x) => `('coolapk',${sqlStr(x.uid)},${sqlStr(x.name)},'',${ts})`).join(',');
    await env.DB.prepare(
      `INSERT INTO platform_fans(platform,uid,name,extra,updated_at) VALUES ${values}
       ON CONFLICT(platform,uid) DO UPDATE SET name=excluded.name, updated_at=excluded.updated_at`
    ).run().catch(() => {});
  }
  await env.DB.prepare('DELETE FROM platform_fans WHERE platform = ? AND updated_at != ?')
    .bind('coolapk', ts).run().catch(() => {});
  await env.DB.prepare(
    "INSERT INTO meta(k,v) VALUES ('pf:coolapk:updated_at',?) ON CONFLICT(k) DO UPDATE SET v=excluded.v"
  ).bind(String(ts)).run().catch(() => {});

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
  if (model) { cond.push('model = ?'); args.push(model); }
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
  const since = Number(url.searchParams.get('since')) || 0;

  const cond = ["COALESCE(NULLIF(products,''),'') != ''"];
  const args = [];
  const base = ["COALESCE(uid,name) IS NOT NULL", "COALESCE(uid,name) != ''"];
  return (async () => {
    const c = [...base];
    const a = [];
    if (prod) { c.push('product = ?'); a.push(prod); }
    else if (allow && allow.length) { c.push(`product IN (${allow.map(() => '?').join(',')})`); a.push(...allow); }
    if (q) { c.push('(uid LIKE ? OR name LIKE ?)'); a.push(`%${q}%`, `%${q}%`); }
    const r = await env.DB.prepare(
      `SELECT COALESCE(NULLIF(uid,''),name) AS key, MAX(uid) AS uid, MAX(name) AS name,
              GROUP_CONCAT(DISTINCT product) AS products,
              COUNT(DISTINCT device_id) AS devices,
              MAX(last_seen) AS last_seen,
              SUM(events_count) AS events
       FROM devices WHERE ${c.join(' AND ')}
       GROUP BY key ORDER BY last_seen DESC LIMIT 200`
    ).bind(...a).all();
    return json({ ok: true, users: r.results || [] });
  })();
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
    `SELECT COALESCE(NULLIF(model,''),'未知') AS v, COUNT(*) AS c FROM events WHERE (uid = ? OR name = ?) GROUP BY v ORDER BY c DESC LIMIT 30`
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
.tag.ok{background:rgba(23,163,91,.15);color:var(--green)}
.tag.warn{background:rgba(220,150,30,.16);color:#b8770f}
.tag.err{background:rgba(229,72,77,.15);color:var(--red)}
.tab.off{opacity:.42;cursor:not-allowed}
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
function go(v){VIEW=v;PRODUCT='';USERKEY='';render()}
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
async function render(){
  $('#app').innerHTML=shell();
  if(VIEW==='overview')return renderOverview();
  if(VIEW==='devices')return renderDevices();
  if(VIEW==='events')return renderEvents();
  if(VIEW==='users')return USERKEY?renderUser():renderUsers();
  if(VIEW==='fans')return renderFans();
  if(VIEW==='portal')return renderPortal();
}

async function renderOverview(){
  const fresh = DASH && !PRODUCT && !RANGE && (Date.now() - DASH.at < 30000);
  const ps = fresh ? { products: DASH.products } : await api('/api/admin/products');
  const bar=\`<div class="tabs" style="margin-top:0">
    <div class="tab \${PRODUCT?'':'on'}" onclick="PRODUCT='';renderOverview()">总平台</div>
    \${(ps.products||[]).map(p=>\`<div class="tab \${PRODUCT===p.product?'on':''}" onclick="PRODUCT='\${p.product}';renderOverview()">\${esc(p.label)} · \${p.events}</div>\`).join('')}
    \${ME&&ME.is_admin?'<div class="tab" onclick="editProduct()" style="margin-left:auto">＋ 产品</div>':''}
  </div>\`;
  const q='?range='+encodeURIComponent(RANGE||'all')+(PRODUCT?('&product='+encodeURIComponent(PRODUCT)):'');
  const d = fresh ? DASH.overview : await api('/api/admin/overview'+q);
  const t=d.totals||{};
  const maxD=Math.max(1,...(d.daily||[]).map(x=>x.c));
  const maxC=Math.max(1,...(d.compare||[]).map(x=>x.events));
  const cmp=\`<div class="card"><h2>各产品对比（事件数）</h2>\${
    (d.compare||[]).length
    ? d.compare.map(x=>\`<div class="bar"><div class="name">\${esc(x.label)}</div><div class="track"><div class="fill" style="width:\${Math.round((x.events||0)/maxC*100)}%"></div></div><div class="c">\${x.events}</div></div>\`).join('')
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
  $('#body').innerHTML=\`<div class="card"><h2>用户</h2>
    <div class="sub">按酷安账户聚合，点任意一行看他用过哪些服务与全部日志</div>
    <div class="row" style="margin-top:10px"><input id="uq" placeholder="搜 UID 或昵称"><button class="mini" onclick="renderUsersWith()">搜索</button></div>
    <div class="scroll" id="t" style="margin-top:10px">加载中…</div></div>\`;
  renderUsersWith();
}
async function renderUsersWith(){
  const q=$('#uq')?$('#uq').value.trim():'';
  const d=await api('/api/admin/users'+(q?('?q='+encodeURIComponent(q)):''));
  $('#t').innerHTML=\`<table><tr><th>UID/昵称</th><th>用过</th><th>设备</th><th>事件</th><th>最后活跃</th></tr>\`
    + (d.users||[]).map(x=>\`<tr style="cursor:pointer" onclick="openUser('\${esc(x.key)}')">
        <td>\${esc(x.name||x.uid||'-')}</td>
        <td>\${(x.products||'').split(',').filter(Boolean).map(p=>\`<span class="tag">\${esc(plabel(p))}</span>\`).join(' ')}</td>
        <td>\${x.devices}</td><td>\${x.events}</td><td>\${fmt(x.last_seen)}</td></tr>\`).join('')
    + '</table>'+(d.users&&d.users.length?'':'<div class="sub">没有匹配的用户</div>');
}

function plabel(p){return ({hyperflow:'HyperFlow',hyperisland:'录屏项目',demusteps:'DemuSteps',demuconnect:'DemuConnect',slim:'Demu轻册',elevate:'Demu提权',hookmod:'历史酷安模块'})[p]||p}

async function editProduct(){
  const k=prompt('产品标识（英文小写，和上报里的 product 字段一致）\n例：hyperflow、demusteps','');
  if(!k) return;
  const l=prompt('显示名称\n例：HyperFlow','');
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
async function setUF(k,v){UF[k]=v;await renderUser()}
async function resetUF(){UF={product:'',event:'',version:'',model:'',range:'',q:''};await renderUser()}

let FP='coolapk';
async function renderFans(){
  $('#body').innerHTML=\`<div class="card"><h2>粉丝名单</h2>
    <div class="tabs" id="ptabs" style="margin:10px 0 6px"></div>
    <div class="sub" id="meta">加载中…</div>
    <div class="row" style="margin-top:10px"><input id="q" placeholder="搜 UID 或昵称"><button class="mini" onclick="renderFansWith()">搜索</button>
    <button class="mini" id="rf" onclick="refreshFans()">立即刷新</button></div>
    <div class="scroll" id="t" style="margin-top:10px"></div></div>\`;
  await loadFanTabs();
  await renderFansWith();
}
async function loadFanTabs(){
  const h=await fetch('/api/fans/health').then(r=>r.json()).catch(()=>({platforms:{}}));
  window.__PFH=(h&&h.platforms)||{};
  const P=window.__PFH;
  const keys=Object.keys(P);
  if(!keys.length){$('#ptabs').innerHTML='';return}
  $('#ptabs').innerHTML=keys.map(k=>{
    const x=P[k]||{};
    const on=k===FP?' on':'';
    const off=x.usable?'':' off';
    const badge=x.usable?'':' · 不可用';
    return \`<div class="tab\${on}\${off}" onclick="pickFanPlatform('\${k}')">\${esc(x.label||k)} \${x.count||0}\${badge}</div>\`;
  }).join('');
}
async function pickFanPlatform(k){
  const P=window.__PFH||{};
  if(P[k]&&P[k].usable===false){alert((P[k].label||k)+' 名单暂时不可用（数据太旧），先别用它验证粉丝');return}
  FP=k; await loadFanTabs(); await renderFansWith();
}
async function renderFansWith(){
  const q=$('#q')?$('#q').value.trim():'';
  const P=window.__PFH||{};
  const h=P[FP]||{};
  const d=await api('/api/admin/fans?platform='+FP+(q?('&q='+encodeURIComponent(q)):''));
  const hv=d.health||h.health||'down';
  const tag = hv==='ok'?'<span class="tag ok">名单正常</span>'
    : (hv==='stale'?'<span class="tag warn">名单偏旧</span>':'<span class="tag err">名单不可用</span>');
  const upd = d.updatedAt?fmt(Date.parse(d.updatedAt)):'从未更新';
  $('#meta').innerHTML='共 '+(d.count||0)+' 人 · 更新 '+upd+' '+tag;
  const rf=$('#rf');
  if(rf){
    const auto=(FP==='coolapk');
    rf.textContent = auto?'立即刷新':'由服务器推送';
    if(auto){rf.classList.remove('ghost')}else{rf.classList.add('ghost')}
  }
  $('#t').innerHTML=\`<table><tr><th>\${esc((P[FP]&&P[FP].label)||'')} UID</th><th>昵称</th><th>更新</th></tr>\`
    + (d.fans||[]).map(x=>\`<tr><td>\${esc(x.uid)}</td><td>\${esc(x.name)}</td><td>\${x.updated_at?fmt(x.updated_at):'-'}</td></tr>\`).join('')
    + '</table>';
}
async function refreshFans(){
  if(FP!=='coolapk'){alert('B站 / 抖音名单由国内服务器定时抓取后推送，后台不直抓');return}
  const b=$('#meta'); b.textContent='正在抓取…';
  const r=await fetch('/api/admin/fans/refresh?platform='+FP,{method:'POST'});
  const d=await r.json();
  b.textContent = d.ok ? ('刷新完成，共 '+d.total+' 人') : ('失败：'+(d.error||''));
  await loadFanTabs(); await renderFansWith();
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