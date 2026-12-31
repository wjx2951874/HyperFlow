# demu-hub · 多产品统一数据后台

Cloudflare Worker + D1。所有产品（HyperFlow、录屏项目、DemuSteps、DemuConnect）共用这一个后台。

## 域名

- 后台页面：https://admin.handemu.com/admin
- 上报：`POST /api/collect`（body 必带 `product` + 设备标识）
- 粉丝校验：`GET /api/verify?uid=|name=`

## 账号

后台不再使用访问密钥，改为账号登录：

| 账号 | 角色 | 能做什么 |
|---|---|---|
| `小太阳` | 超级管理员 | 总平台 + 各产品数据、粉丝名单与刷新、后台账号管理 |
| `demo` | 管理员 | 只看被授权产品的数据 |

初始账号首登会提示改密码。超级管理员可在「账号」页新建/停用/重置他人账号，并用 `products` 字段限制可见产品（`all` 或 `hyperflow,hyperisland`）。

## 数据

- D1 `demu-hub-db`：`events`（原始事件）、`devices`（设备维度）、`fans`（粉丝名单）、`accounts`/`sessions`/`login_fails`（账号与登录）、`meta`。
- 粉丝名单由 cron 每天抓一次酷安 `fansList`（凭据放 Worker secret：`FANS_COOKIE`/`FANS_TOKEN`/`FANS_DEVICE`），也可在后台点「立即刷新」。

## 部署

```bash
curl -X PUT "https://api.cloudflare.com/client/v4/accounts/<ACC>/workers/scripts/demu-hub" \
  -F "metadata=@metadata.json;type=application/json" \
  -F "worker.js=@worker.js;type=application/javascript+module"
```

`metadata.json` 里 `compatibility_date` 必须是 Cloudflare 已支持的日期（填未来日期会报 10021）。
注意：PBKDF2 迭代次数上限 100000，超过会导致登录 500。
