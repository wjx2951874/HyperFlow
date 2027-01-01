const KEY = typeof ADMIN_KEY !== "undefined" ? ADMIN_KEY : "";
const EV_LABEL = {
  app_open: "打开应用", activation_open: "打开激活页", activate_try: "尝试激活",
  activate_ok: "激活成功", activate_denied: "激活被拒", activate_offline: "激活核验失败",
  activate: "激活", agreement_accept: "同意协议", agreement_accepted: "已同意",
  agreement_declined: "拒绝协议", agreement_revoke: "撤回同意", agreement_revoked: "已撤回",
  open_agreement: "阅读协议", open_profile: "查看资料",
  verify_ok: "校验通过", verify_denied: "校验未通过", verify_offline: "校验失败（服务端）", verify_limited: "校验被限流",
  slim_done: "瘦身完成",
  slim_failed: "瘦身失败", restore_done: "还原完成", restore_failed: "还原失败",
  purge_done: "清空暂存区", purge_failed: "清空失败", launch_check_ok: "启动核验通过",
  launch_check_revoked: "启动核验被撤", launch_check_offline: "启动核验离线",
  launch_check_local_test: "本地测试"
};
const FIELD_LABEL = {
  market: "市场名称", device: "整机名称", model: "型号编号", brand: "品牌", product: "设备代号",
  system: "系统版本", android: "Android", sdk: "API", patch: "安全补丁", soc: "芯片",
  ram: "内存", screen: "屏幕", abi: "架构", locale: "语言", timezone: "时区",
  kernel: "内核", fingerprint: "构建指纹", manager: "Root 方案", rootReady: "检测到 root",
  shizuku: "Shizuku", emulator: "模拟器", installer: "安装来源", versionName: "应用版本",
  versionCode: "版本代码", gallery: "相册版本", battery: "电量", charging: "充电中",
  network: "网络", storageTotalMB: "存储总量(MB)", storageFreeMB: "可用存储(MB)",
  ramTotalMB: "内存总量(MB)", ramFreeMB: "可用内存(MB)", firstInstall: "首次安装",
  lastUpdate: "最近更新", uptimeMin: "开机时长(分)", ts: "上报时间", session: "会话",
  coolapkName: "酷安昵称", coolapkUid: "酷安 UID", supported: "适配判定", board: "主板",
  hardware: "硬件", bootloader: "Bootloader", buildId: "构建 ID", buildTags: "构建标签",
  firstSeen: "首次出现", lastSeen: "最后活跃", events: "事件数", abis: "ABI 列表"
};
const esc = (s) => String(s == null ? "" : s).replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));

function fmtIso(iso) {
  if (!iso) return "-";
  const d = new Date(iso);
  if (isNaN(d)) return String(iso);
  return new Date(d.getTime() + 8 * 3600 * 1000).toISOString().replace("T", " ").slice(0, 19);
}
function ago(iso) {
  const t = Date.parse(iso);
  if (!Number.isFinite(t)) return "";
  const m = Math.floor((Date.now() - t) / 60000);
  if (m < 1) return "刚刚";
  if (m < 60) return m + " 分钟前";
  const h = Math.floor(m / 60);
  if (h < 24) return h + " 小时前";
  return Math.floor(h / 24) + " 天前";
}
function isSlim(app) { return app === "DemuLightAlbum" || app === "DemuSlim" || /slim|light/i.test(String(app || "")); }
function activated(rec) { return !!(rec.coolapkName || rec.coolapkUid) || (rec.trail || []).some(t => t.event === "activate_ok" || t.event === "activate"); }
function bucket(d) { return isSlim(d.app) ? "slim" : "ghost"; }
function whoKey(d) {
  const b = bucket(d);
  if (d.coolapkName) return b + "|n:" + d.coolapkName;
  if (d.coolapkUid) return b + "|u:" + d.coolapkUid;
  return b + "|d:" + d.id;
}
function slimTotals(rec) {
  const hits = (rec.trail || []).filter(t => t.event === "slim_done");
  const files = hits.reduce((n, t) => n + Number((t.extra || {}).pendingFiles || 0), 0);
  const mb = hits.reduce((n, t) => n + Number((t.extra || {}).pendingMB || 0), 0);
  return { count: hits.length, files, mb };
}

async function readDevices() {
  const names = [];
  let cursor;
  for (let i = 0; i < 2; i++) {
    const res = await EVENTS.list({ prefix: "dev:", limit: 1000, cursor });
    for (const k of res.keys) names.push(k.name);
    if (res.list_complete) break;
    cursor = res.cursor;
  }
  const out = [];
  for (let i = 0; i < names.length; i += 8) {
    const chunk = names.slice(i, i + 8);
    const got = await Promise.all(chunk.map(async n => {
      try { const raw = await EVENTS.get(n); return raw ? { id: n, ...JSON.parse(raw) } : null; } catch (e) { return null; }
    }));
    for (const g of got) if (g) out.push(g);
  }
  out.sort((a, b) => String(b.lastSeen || "").localeCompare(String(a.lastSeen || "")));
  return out;
}

function peopleOf(list) {
  const m = new Map();
  for (const d of list) {
    const k = whoKey(d);
    const cur = m.get(k) || { key: k, memberIds: [], name: d.coolapkName || (d.coolapkUid ? "UID " + d.coolapkUid : ""), events: 0, lastSeen: "", firstSeen: "" };
    cur.members = cur.members || [];
    cur.members.push(d);
    cur.events += Number(d.events || 0);
    if (!cur.lastSeen || String(d.lastSeen || "") > cur.lastSeen) { cur.lastSeen = d.lastSeen || ""; cur.main = d; }
    if (!cur.firstSeen || String(d.firstSeen || "") < cur.firstSeen) cur.firstSeen = d.firstSeen || "";
    cur.name = cur.name || d.coolapkName || (d.coolapkUid ? "UID " + d.coolapkUid : "");
    m.set(k, cur);
  }
  return [...m.values()].map(x => { x.members.sort((a, b) => String(b.lastSeen || "").localeCompare(String(a.lastSeen || ""))); x.main = x.main || x.members[0]; return x; })
    .sort((a, b) => String(b.lastSeen).localeCompare(String(a.lastSeen)));
}

function baseStyle() {
  return `*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
:root{--bg:#f4f5f8;--card:#fff;--text:#111114;--sub:#6b6b74;--line:#ebebf0;--blue:#3482ff;--ok:#0f9d58;--warn:#c77700}
@media(prefers-color-scheme:dark){:root{--bg:#0f0f12;--card:#1a1a1f;--text:#f2f2f5;--sub:#9b9ba6;--line:#2a2a33;--blue:#4a8dff;--ok:#4dd08a;--warn:#ffc86b}}
body{margin:0;background:var(--bg);color:var(--text);font-family:-apple-system,BlinkMacSystemFont,"PingFang SC","MiSans",Roboto,sans-serif;padding:0 16px 44px;line-height:1.5}
.wrap{max-width:760px;margin:0 auto}
h1{font-size:30px;font-weight:800;margin:34px 0 4px;letter-spacing:-.5px}
.sub{color:var(--sub);font-size:13px;margin-bottom:16px}
.tabs{display:flex;gap:8px;margin:0 0 14px}
.tab{flex:1;text-align:center;padding:10px 0;border-radius:14px;background:var(--card);color:var(--sub);text-decoration:none;font-size:14px}
.tab.on{background:var(--blue);color:#fff;font-weight:600}
.card{background:var(--card);border-radius:20px;padding:16px;margin:10px 0;box-shadow:0 2px 12px rgba(17,17,20,.05);display:block;text-decoration:none;color:inherit}
.row{display:flex;justify-content:space-between;align-items:flex-start;gap:10px}
.name{font-size:17px;font-weight:700;letter-spacing:-.2px}
.badge{font-size:11px;padding:3px 8px;border-radius:9px;white-space:nowrap}
.badge.ok{background:rgba(15,157,88,.12);color:var(--ok)}
.badge.warn{background:rgba(199,119,0,.12);color:var(--warn)}
.meta{color:var(--sub);font-size:12.5px;margin-top:5px}
.kv{display:grid;grid-template-columns:34% 66%;font-size:13px;margin-top:6px}
.kv div{padding:5px 0;border-bottom:1px solid var(--line);word-break:break-all}
.kv div:nth-last-child(-n+2){border-bottom:0}
.kv .k{color:var(--sub)}
.tl{list-style:none;margin:0;padding:0}
.tl li{position:relative;padding:0 0 14px 16px;border-left:2px solid var(--line);margin-left:4px}
.tl li:last-child{border-left-color:transparent;padding-bottom:0}
.tl .dot{position:absolute;left:-5px;top:4px;width:8px;height:8px;border-radius:50%;background:var(--blue)}
.tl .t{color:var(--sub);font-size:12px}
.tl .e{font-weight:600;font-size:14px}
.tl .x{color:var(--sub);font-size:12px;margin-top:2px}
.back{display:inline-block;margin:22px 0 0;color:var(--blue);text-decoration:none;font-size:14px}
h2{font-size:15px;margin:0 0 10px;font-weight:700}
h3{font-size:15px;margin:0 0 6px;font-weight:700}
details{margin-top:8px}
summary{color:var(--blue);font-size:13px;cursor:pointer;list-style:none}
summary::-webkit-details-marker{display:none}
.note{font-size:12px;color:var(--sub);margin-top:8px}
.dev{background:rgba(52,130,255,.05);border-radius:16px;padding:14px;margin-top:10px}
.tag{font-size:10.5px;font-weight:600;padding:2px 6px;border-radius:7px;margin-left:2px;vertical-align:middle}
.tag.slim{background:rgba(52,130,255,.14);color:var(--blue)}
.tag.ghost{background:rgba(120,120,130,.16);color:var(--sub)}
.none{color:var(--sub);font-style:italic}
.raw{white-space:pre-wrap;word-break:break-all;font-size:11.5px;background:rgba(0,0,0,.04);border-radius:10px;padding:10px;margin:8px 0 0;max-height:320px;overflow:auto}
h2.sec{font-size:16px;margin:22px 0 6px;font-weight:800}
h4{font-size:12.5px;color:var(--sub);margin:12px 0 6px;font-weight:600}`
}

function appTag(d) {
  return isSlim(d.app) ? '<span class="tag slim">Demu轻册</span>' : '<span class="tag ghost">Demu提权</span>';
}

function personCard(g) {
  const d = g.main;
  const title = g.name || d.market || d.device || d.model || d.id.replace("dev:", "");
  const act = activated(d) || g.members.some(activated);
  const last = (d.trail || [])[d.trail.length - 1];
  return `<a class="card" href="?k=${encodeURIComponent(KEY)}&who=${encodeURIComponent(g.key)}">
    <div class="row"><div><div class="name">${esc(title)} ${appTag(d)}</div>
    <div class="meta">${esc(d.market || d.device || "")}${g.members.length > 1 ? " · " + g.members.length + " 台设备" : ""}${d.versionName ? " · v" + esc(d.versionName) : ""}</div></div>
    <div class="badge ${act ? "ok" : "warn"}">${act ? "已激活" : "未激活"}</div></div>
    <div class="meta">${esc(d.system || d.android || "")} · 共 ${g.events} 条 · 最近 ${esc(EV_LABEL[last && last.event] || (last && last.event) || "-")}</div>
    <div class="meta">最后活跃 ${esc(fmtIso(g.lastSeen))}（${esc(ago(g.lastSeen))}）</div>
  </a>`;
}

function renderList(who, tab) {
  const tabs = [["all", "全部"], ["slim", "Demu轻册"], ["ghost", "Demu提权"]].map(([k, label]) =>
    `<a class="tab${k === tab ? " on" : ""}" href="?k=${encodeURIComponent(KEY)}&tab=${k}">${label}</a>`).join("");
  const slimList = who.filter(g => g.members.some(d => isSlim(d.app)));
  const ghostList = who.filter(g => g.members.some(d => !isSlim(d.app)));
  const section = (title, list, withTitle) => {
    if (!list.length) return "";
    return `${withTitle ? `<h2 class="sec">${title} · ${list.length} 人</h2>` : ""}${list.map(personCard).join("")}`;
  };
  let body = "";
  if (tab === "slim") body = section("Demu轻册", slimList, false);
  else if (tab === "ghost") body = section("Demu提权", ghostList, false);
  else body = section("Demu轻册", slimList, true) + section("Demu提权", ghostList, true);
  return `<!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover"><meta name="robots" content="noindex"><title>Demu轻册 · 后台</title>
<style>${baseStyle()}</style></head><body><div class="wrap">
<h1>Demu轻册 · 后台</h1><div class="sub">设备档案直读 KV · 刷新即最新 · ${esc(fmtIso(new Date().toISOString()))}（北京时间）</div>
<div class="tabs">${tabs}</div>
${body || '<div class="card"><div class="meta">这个分类下还没有记录</div></div>'}
<div class="note">轻册 ${slimList.length} 人 / ${slimList.reduce((n, g) => n + g.members.length, 0)} 台设备 · 提权 ${ghostList.length} 人 / ${ghostList.reduce((n, g) => n + g.members.length, 0)} 台设备。点任意一条看这个人的全部设备与操作时间线。</div>
</div></body></html>`;
}

const EXTRA_LABEL = {
  input: "输入内容", kind: "输入类型", key: "填的是", name: "昵称", uid: "UID", via: "通道",
  result: "结果", detail: "说明", fresh: "实时刻对", ip: "IP", ua: "客户端", dev: "设备",
  videos: "含视频", photos: "含照片", days: "门槛（天）", pendingFiles: "移走文件", pendingMB: "移走体积 MB",
  sec: "耗时秒", account: "账号", threshold: "门槛", total: "总数", restored: "还原数", removed: "清理数",
  files: "文件数", mb: "体积 MB", version: "版本"
};
function fmtExtra(x) {
  if (!x || typeof x !== "object") return [];
  const out = [];
  for (const [k, v] of Object.entries(x)) {
    if (v === "" || v === null || v === undefined) continue;
    const label = EXTRA_LABEL[k] || k;
    const val = v === "true" ? "是" : v === "false" ? "否" : String(v);
    if (k === "days" && v === "0") { out.push("门槛：不限"); continue; }
    if ((k === "videos" || k === "photos") && v !== "true") continue;
    out.push(label + "：" + val);
  }
  return out;
}
async function userHistory(d) {
  const uid = String(d.coolapkUid || "").trim();
  if (!uid) return null;
  const raw = await EVENTS.get("user:" + uid).catch(() => null);
  if (!raw) return null;
  try { return JSON.parse(raw); } catch (e) { return null; }
}
function blockExtra(x) { return fmtExtra(x).join(" · "); }

function deviceBlock(d, uhist) {
  const skip = new Set(["trail", "id"]);
  const allKeys = Object.keys(d).filter(k => !skip.has(k));
  const kv = allKeys.map(k => {
    const v = d[k];
    const text = v === "" || v === null || v === undefined ? '<span class="none">未上报</span>'
      : typeof v === "object" ? esc(JSON.stringify(v)) : esc(v);
    return `<div class="k">${esc(FIELD_LABEL[k] || k)}</div><div>${text}</div>`;
  }).join("");
  const slim = slimTotals(d);
  const trail = (d.trail || []).slice().reverse();
  const counts = {};
  for (const t of trail) counts[t.event] = (counts[t.event] || 0) + 1;
  const countStr = Object.entries(counts).sort((x, y) => y[1] - x[1]).map(([e, n]) => `${EV_LABEL[e] || e} ×${n}`).join(" · ") || "—";
  const li = (t) => {
    const parts = blockExtra(t.extra);
    return `<li><span class="dot"></span><div class="t">${esc(fmtIso(t.at))}</div>
      <div class="e">${esc(EV_LABEL[t.event] || t.event || "-")}</div>
      ${parts ? `<div class="x">${esc(parts)}</div>` : ""}</li>`;
  };
  const days = {};
  for (const t of trail) {
    const day = fmtIso(t.at).slice(0, 10);
    (days[day] = days[day] || []).push(t);
  }
  const groups = Object.entries(days).map(([day, items]) => `<h4>${esc(day)} · ${items.length} 条</h4><ul class="tl">${items.map(li).join("")}</ul>`).join("");
  const raw = esc(JSON.stringify(d, null, 2));
  return `<div class="dev">
    <div class="row"><h3>${esc(d.market || d.device || d.model || d.id)}</h3>${appTag(d)}</div>
    <div class="meta">${esc(d.system || d.android || "")}${d.manager || d.rootReady ? " · root " + esc(d.manager || "已检测") : ""}${d.versionName ? " · v" + esc(d.versionName) : ""}${d.coolapkName || d.coolapkUid ? " · 酷安 " + esc(d.coolapkName || d.coolapkUid) : ""}</div>
    <div class="meta">首次 ${esc(fmtIso(d.firstSeen))} · 最后 ${esc(fmtIso(d.lastSeen))}（${esc(ago(d.lastSeen))}）· ${d.events || 0} 条 · 瘦身 ${slim.count} 次${slim.count ? `，${slim.files} 个 / ${slim.mb.toFixed(0)} MB` : ""}</div>
    ${uhist ? `<details open><summary>激活校验记录（${(uhist.history || []).length} 次，填过什么都在这里）</summary>
      <div class="meta">共核对 ${uhist.checks || 0} 次 · 命中 ${uhist.follows || 0} 次 · 未命中 ${uhist.misses || 0} 次 · 当前 ${esc(uhist.lastResult || "-")}</div>
      <ul class="tl">${(uhist.history || []).slice().reverse().map(h => `<li><span class="dot"></span><div class="t">${esc(fmtIso(h.at))}</div><div class="e">${h.result === "following" ? "命中关注" : "未命中"}</div><div class="x">填的是 ${esc(h.query || "-")} · ${h.fresh ? "实时" : "缓存"}${h.ip ? " · " + esc(h.ip) : ""}</div></li>`).join("")}</ul></details>` : ""}
    <details><summary>设备信息（${allKeys.length} 项，含未上报）</summary><div class="kv">${kv}</div></details>
    <details><summary>原始上报数据（JSON）</summary><pre class="raw">${raw}</pre></details>
    <details><summary>事件分布</summary><div class="meta">${esc(countStr)}</div></details>
    <details open><summary>操作时间线（${trail.length} 条，按日期）</summary>${groups || '<div class="meta">暂无记录</div>'}</details>
  </div>`;
}

async function renderWho(g) {
  const title = g.name || g.main.market || g.main.device || g.main.model || "未知设备";
  const totalSlim = g.members.reduce((acc, d) => { const s = slimTotals(d); acc.count += s.count; acc.files += s.files; acc.mb += s.mb; return acc; }, { count: 0, files: 0, mb: 0 });
  return `<!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover"><meta name="robots" content="noindex"><title>${esc(title)} · Demu轻册</title>
<style>${baseStyle()}</style></head><body><div class="wrap">
<h1>${esc(title)}</h1>
<div class="sub">${g.key.startsWith("slim") ? "Demu轻册" : "Demu提权"} · ${g.members.some(activated) ? "已激活" : "未激活"} · ${g.members.length} 台设备 · 共 ${g.events} 条记录</div>
<div class="card"><h2>概览</h2><div class="kv">
<div class="k">首次出现</div><div>${esc(fmtIso(g.firstSeen))}</div>
<div class="k">最后活跃</div><div>${esc(fmtIso(g.lastSeen))}（${esc(ago(g.lastSeen))}）</div>
<div class="k">瘦身合计</div><div>${totalSlim.count} 次${totalSlim.count ? `，${totalSlim.files} 个 / ${totalSlim.mb.toFixed(0)} MB` : ""}</div>
<div class="k">档案键</div><div>${esc(g.key)}</div>
</div></div>
${(await Promise.all(g.members.map(async d => deviceBlock(d, await userHistory(d))))) .join("")}
<a class="back" href="?k=${encodeURIComponent(KEY)}">← 返回列表</a>
</div></body></html>`;
}

addEventListener("fetch", (event) => event.respondWith(handle(event.request).catch(e => new Response("ERR " + (e && e.stack || e), { status: 500, headers: { "content-type": "text/plain;charset=utf-8" } }))));

async function handle(req) {
  const url = new URL(req.url);
  const cookie = (req.headers.get("Cookie") || "").match(/k=([^;]+)/);
  const k = url.searchParams.get("k") || (cookie ? cookie[1] : "");
  if (k !== KEY) {
    return new Response(`<!doctype html><meta name="viewport" content="width=device-width,initial-scale=1"><body style="font-family:-apple-system,sans-serif;padding:40px 20px"><h2>需要口令</h2><form><input name="k" placeholder="访问口令" style="padding:12px;font-size:16px;border-radius:12px;border:1px solid #ddd;width:100%;max-width:320px"><button style="margin-top:12px;padding:12px 20px;font-size:16px;border:0;border-radius:12px;background:#3482ff;color:#fff">进入</button></form></body>`, { status: 401, headers: { "content-type": "text/html;charset=utf-8", "x-robots-tag": "noindex" } });
  }
  const devices = await readDevices();
  const who = peopleOf(devices);
  const whoParam = url.searchParams.get("who");
  if (whoParam) {
    const g = who.find(x => x.key === whoParam);
    if (!g) return new Response("没有这条记录", { status: 404, headers: { "content-type": "text/plain;charset=utf-8" } });
    if (url.searchParams.get("format") === "json") return Response.json(g, { headers: { "x-robots-tag": "noindex" } });
    return new Response(await renderWho(g), { headers: { "content-type": "text/html;charset=utf-8", "x-robots-tag": "noindex", "cache-control": "no-store" } });
  }
  if (url.searchParams.get("format") === "json") return Response.json({ ok: true, count: who.length, people: who }, { headers: { "x-robots-tag": "noindex" } });
  return new Response(renderList(who, url.searchParams.get("tab") || "all"), { headers: { "content-type": "text/html;charset=utf-8", "x-robots-tag": "noindex", "cache-control": "no-store", "set-cookie": `k=${encodeURIComponent(KEY)}; Path=/; Max-Age=31536000; HttpOnly; SameSite=Lax` } });
}
