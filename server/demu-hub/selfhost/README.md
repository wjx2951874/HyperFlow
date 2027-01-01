# Demu 数据后台 · 自建版（香港）

`admin.handemu.com` 不再走 Cloudflare Worker，改成阿里云香港 ECS 上直接跑的 Node 服务。
域名还是同一个，账号体系还是 Demu 账户，接口和页面与云端版完全一致——只是换了执行的地方。

## 为什么要搬

云端版功能没问题，问题出在网络路径：`admin.handemu.com` 的 A 记录是橙云代理，中国大陆访问被路由到
洛杉矶（`cf-ray: LAX`），单次往返 0.8s，首屏要串几次请求就三秒起步。香港机器在大陆的往返通常在
几十毫秒，搬过来之后已登录首屏从 1.19s 降到 0.14s。

## 文件

| 文件 | 作用 |
| --- | --- |
| `server.mjs` | Node 启动器。用 `node:sqlite` 的 `DatabaseSync` 实现 D1 的 `.prepare().bind().all()/.first()/.run()` 兼容层，把 `https://auth.internal` 改写到 `https://account.handemu.com`，再把手上的 HTTP 请求包成 `Request` 交给 worker。 |
| `worker.mjs` | 就是 `../worker.js` 的副本，业务逻辑一行没改。部署时直接拷过去。 |
| `sync_legacy.py` | 旧入口增量同步。见下。 |

## 服务器上的布局

```
/opt/demu-hub/
├── server.mjs          # 启动器
├── worker.mjs          # 业务逻辑（= worker.js）
├── hub.db              # SQLite，从 D1 全量导出 + 每日增量
├── cf.json             # {"token": "..."}，只给 sync_legacy.py 读旧 D1，权限 600
└── secrets.json        # FANS_* 酷安抓取凭证，权限 600
```

`/etc/systemd/system/demu-hub.service` 跑 `node server.mjs`，监听 `:8090`，日志在 `/var/log/demu-hub.log`。
Caddy（容器 `demu-steps-caddy`）把 `admin.handemu.com` 反代到 `172.17.0.1:8090`，证书自动签发。

## 为什么还要 sync_legacy.py

有一部分老客户端（主要是注入酷安的那个模块）上报地址写死成 `demu.handemu.com/api/collect`，
那条链路进的是旧 D1 `demu-logs`，不会经过新的后台。设备不升级就一直往旧库里写，后台就会漏账。

处理办法是不改客户端，反过来拉：每 5 分钟按事件时间水位从旧库拉一次增量，`INSERT OR REPLACE`
写进本地 `hub.db`，幂等，重复跑不会产生重复行。

```
*/5 * * * * /usr/bin/python3 /opt/demu-hub/sync_legacy.py >> /var/log/demu-hub-sync.log 2>&1
```

水位取本地 `max(ts)` 回退 15 分钟，容忍时钟偏差和边界重叠。

产品归属**只认报文里的 `app` 字段，不靠版本号猜**。`kind=hook` → `hookmod`；
`app=DemuLightAlbum` → `slim`；`app=hyperflow` → `hyperflow`；其余无 `app` 的一律 → `elevate`。

早期版本按版本号推（`2.x` → `demusteps`）是错的，已推翻。证据：`2.x` 那批 5570 条报文里，
`managers=me.weishu.kernelsu` 占 3553 条、`extra.backend=CVE-2026-98260` 占 1272 条、
`shizuku=true` 普遍存在，`run_start` 的 `extra` 直接就是提权后端。这些是提权动作，不是 DemuSteps。

**DemuSteps 在这个库里没有任何独立数据**。它的客户端要么没接入上报，要么上报时没带 `app`
字段——那就和提权混在一起无法事后拆分。要接它，必须让客户端在上报体里带 `product` 或 `app`。

## 用户维度有两条通道

产品按用户识别方式分两类，统计不能混用一个口径：

| 通道 | 报表字段 | 适用产品 |
| --- | --- | --- |
| 酷安账户 | `coolapkUid` / `uid`、`coolapkName` / `name` | 走酷安激活的：提权、轻册 |
| Demu 账户 | `demuId` / `demu_id` / `accountId` / `account_id` | 不走酷安激活、属于 Demu 账户体系的：DemuSteps |

上报体带哪个字段就落哪个，`events.demu_id` 与 `events.uid` 是两列独立数据。
后台分开统计：产品对比里显示「人数」（有酷安用户优先显示酷安，否则显示 Demu 账户），
总览 KPI 有「覆盖酷安用户」和「覆盖 Demu 账户」两格。


## 登录

后台不存密码。登录时用 `AUTH` 去 `account.handemu.com` 验密，再读 `users.is_admin` 判超管。
`AUTHDB` 只是同一个库的只读引用，供后台列账户用。

## 回退

云端版（Worker `demu-hub` + D1 `demu-hub-db`）的代码和数据都还在。要退回去，把
`admin.handemu.com` 的 A 记录改回橙云（`192.0.2.1`，proxy 打开）即可，Worker route 一直是保留状态。
