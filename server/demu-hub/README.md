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
