# 已下线的旧后台（留档）

## slim-admin

- 域名：`slim.handemu.com/*`（Cloudflare Workers route，已于 2027-01-01 删除）
- Worker 脚本：`slim-admin`（已删除）
- 性质：纯读取后台。读 KV namespace `21a53131753a45d081916957a12dbfaf`，用 `ADMIN_KEY` 口令鉴权，**没有任何上报接口**，因此删除不影响 App 数据上报。

### 为什么要下线

Demu轻册 与 Demu提权 的 134 台设备、4500 条事件已经全部并入统一后台 `admin.handemu.com`（Worker `demu-hub`，D1 `demu-hub-db`）。两套后台并存会让数据对不上，所以只保留统一后台。

### 注意：同名域名仍是轻册的分发页

`slim.handemu.com` 的 DNS 是 CNAME 到 `public.r2.dev`，并作为 R2 桶 `handemu-app-releases` 的自定义域，桶内存放 Demu轻册 的下载介绍页与 `update.json` 更新清单。删掉 Worker route 后露出的是这层静态页，属于轻册 App 的正常分发链路，**不要删除**。

### KV 数据

原 KV namespace 未删除，作为历史备份保留；统一后台的数据已迁移完毕。
