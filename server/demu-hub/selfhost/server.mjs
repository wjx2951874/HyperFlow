// Demu 数据后台 · 自建版（Node 22 + node:sqlite）
// 复用同目录 worker.mjs（云端 Worker 源码），只把 Cloudflare 的 D1 / service binding 换成等价物。
import http from 'node:http';
import { DatabaseSync } from 'node:sqlite';
import { readFileSync, existsSync } from 'node:fs';
import worker from './worker.mjs';

const DIR = process.env.DIR || '/opt/demu-hub';
const PORT = Number(process.env.PORT || 8090);

// —— 读取粉丝抓取凭证（从 CF 搬过来的 secrets，放在同目录 secrets.json，权限 600）
let secrets = {};
try {
  if (existsSync(`${DIR}/secrets.json`)) secrets = JSON.parse(readFileSync(`${DIR}/secrets.json`, 'utf8'));
} catch {}

const conn = new DatabaseSync(`${DIR}/hub.db`);
conn.exec('PRAGMA journal_mode = WAL');
conn.exec('PRAGMA busy_timeout = 5000');

// —— D1 的最小兼容层：.prepare().bind(...).all()/.first()/.run()
function bound(st, args) {
  return {
    bind: (...a) => bound(st, a),
    all: async () => ({ results: st.all(...args) }),
    first: async () => st.get(...args) ?? null,
    run: async () => {
      const r = st.run(...args);
      return { success: true, meta: { changes: Number(r.changes), last_row_id: Number(r.lastInsertRowid) } };
    },
  };
}
function makeDB(c) {
  return {
    prepare(sql) {
      return bound(c.prepare(sql), []);
    },
    exec: (sql) => c.exec(sql),
  };
}

// 账户服务：登录/改密仍走 Demu 账户体系（公网 account.handemu.com），后台不存密码
const AUTH = {
  fetch: (url, opt) =>
    fetch(String(url).replace('https://auth.internal', 'https://account.handemu.com'), opt),
};

const env = {
  DB: makeDB(conn),
  AUTHDB: makeDB(conn), // users 表已并入同一个库，仅供后台只读列账户
  AUTH,
  FANS_UID: secrets.FANS_UID || '4112338',
  FANS_COOKIE: secrets.FANS_COOKIE || '',
  FANS_TOKEN: secrets.FANS_TOKEN || '',
  FANS_DEVICE: secrets.FANS_DEVICE || '',
};

const server = http.createServer(async (req, res) => {
  const started = Date.now();
  try {
    const chunks = [];
    for await (const c of req) chunks.push(c);
    const body = chunks.length ? Buffer.concat(chunks) : undefined;
    const headers = {};
    for (const [k, v] of Object.entries(req.headers)) {
      if (v !== undefined) headers[k] = Array.isArray(v) ? v.join(',') : v;
    }
    const rq = new Request(`https://admin.handemu.com${req.url}`, {
      method: req.method,
      headers,
      body,
    });
    const rs = await worker.fetch(rq, env);
    const out = {};
    rs.headers.forEach((v, k) => (out[k] = v));
    res.writeHead(rs.status, out);
    res.end(Buffer.from(await rs.arrayBuffer()));
  } catch (e) {
    res.writeHead(500, { 'content-type': 'application/json; charset=utf-8' });
    res.end(JSON.stringify({ ok: false, error: String(e && e.message ? e.message : e) }));
  }
  const ms = Date.now() - started;
  if (ms > 300) console.log(`[slow] ${req.method} ${req.url} ${ms}ms`);
});

server.listen(PORT, '0.0.0.0', () => console.log(`demu-hub listening on :${PORT}`));
