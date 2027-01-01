# demu-hub · 多产品统一数据后台

Cloudflare Worker + D1。所有产品（HyperFlow、录屏项目、DemuSteps、DemuConnect）共用这一个后台。

## 域名

- 后台页面：https://admin.handemu.com/admin
- 上报：`POST /api/collect`（body 必带 `product` + 设备标识）
- 粉丝校验：`GET /api/verify?uid=|name=`

## 账号

后台**不存任何密码**，登录直接走 Demu 账户中心（`account.handemu.com`，Worker `demu-auth`）：

- 登录时 hub 通过 service binding `AUTH` 调 `/api/auth/login` 校验密码，再用 `/api/auth/me` 取账户资料。
- 权限：账户的 `is_admin=1` → 超级管理员（`小太阳` = `sun2951874` 就是）；其余账户要在「权限」页被开通才能进（`portal_users` 表只记"谁被允许"，不存密码）。
- 改密码/找回密码统一去账户中心，后台不提供。

`AUTHDB` 绑定到账户库（只读），用于在「权限」页列出所有 Demu 账户并授予/收回后台权限。

## 数据

- D1 `demu-hub-db`：`events`（原始事件）、`devices`（设备维度）、`fans`（粉丝名单）、`portal_users`（后台访问授权）/`sessions`/`login_fails`（会话与登录失败计数）、`meta`。
- 粉丝名单由 cron 每天抓一次酷安 `fansList`（凭据放 Worker secret：`FANS_COOKIE`/`FANS_TOKEN`/`FANS_DEVICE`），也可在后台点「立即刷新」。

## 部署

```bash
curl -X PUT "https://api.cloudflare.com/client/v4/accounts/<ACC>/workers/scripts/demu-hub" \
  -F "metadata=@metadata.json;type=application/json" \
  -F "worker.js=@worker.js;type=application/javascript+module"
```

`metadata.json` 里 `compatibility_date` 必须是 Cloudflare 已支持的日期（填未来日期会报 10021）。
注意：`service` 绑定要在部署 metadata 里声明（`{"type":"service","name":"AUTH","service":"demu-auth"}`）。

## 产品注册表（新产品自动合入）

不再把产品名写死在代码里。D1 里有一张 `products` 表：

```sql
CREATE TABLE products (key TEXT PRIMARY KEY, label TEXT NOT NULL, note TEXT, sort INTEGER DEFAULT 0, created_at INTEGER);
```

- **新产品接入**：只要 `POST /api/collect` 里带新的 `product` 值，第一次上报就会 `INSERT OR IGNORE` 自动登记，后台产品页立刻多一个 tab，无需改代码或重新部署。
- **显示名称**：`products.label` 优先，未登记时回退代码里的 `PRODUCT_NAME`，再回退原始 key。默认新登记的产品先用 key 本身当名字。
- **改名接口**：`POST /api/admin/product/save`，body `{ key, label, note? }`，仅超管可用；后台概览页右上角「＋ 产品」就是它的入口。
- **前端标签**：`/api/admin/products` 与 `/api/admin/overview` 的 `label` 均取自此表。

现有已登记产品：HyperFlow、录屏项目、DemuSteps、DemuConnect、Demu轻册、Demu提权、历史酷安模块。

### 历史酷安模块（hookmod）

`hook` 那 5376 条事件来自一个注入 `com.coolapk.market` 的 Xposed 模块（原始记录里带 `process=com.coolapk.market`、模块版本 1.8），既不是 HyperFlow 也不是 Demu提权，且全部没有 uid/昵称，因此单列成 `hookmod`，避免污染提权统计。

## 列表页筛选与搜索

后台的「事件 / 设备 / 用户」三个列表页共用一套筛选控件，筛选状态各自独立、互不干扰：

| 页面 | 可选条件 |
|---|---|
| 事件 | 时间范围 · 服务 · 行为 · 机型 · 版本 · 关键词 |
| 设备 | 时间范围 · 服务 · 机型 · 系统 · 版本 · 关键词 |
| 用户 | 时间范围 · 服务 · 关键词（UID / 昵称） |

要点：

- 下拉候选项由 `facets()` 按「当前服务 + 时间范围」收窄后返回，但**不按自身维度收窄**，所以选完某项不会把自己锁死成唯一值。
- 筛选不会重置滚动位置，也不会把下拉回弹到第一项（`setF` 里保存 `scrollTop`、`syncF` 回填控件值）。
- 机型口径有两套，别混：`devices.model` 是纯机型代号（如 `V2425A`）；`events.device_id` 历史上存的是 `"Xiaomi V2425A"` 这种带品牌前缀的设备名，所以事件页筛机型走 `device_id LIKE '% <机型>'`，候选值从后缀里切。
- 用户列表把 `events` 与 `devices` 两个来源 UNION 后按账户聚合。只读 `devices` 会漏人（实测 92 vs 135），因为部分客户端只有事件上报没落设备行。

