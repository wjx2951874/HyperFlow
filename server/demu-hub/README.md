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
