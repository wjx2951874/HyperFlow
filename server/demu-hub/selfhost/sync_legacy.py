#!/usr/bin/env python3
"""旧入口（demu.handemu.com/api/collect）增量同步到本地 hub.db
用事件时间水位 + INSERT OR REPLACE 幂等，可反复跑。
"""
import json
import sqlite3
import urllib.request
import datetime

DBP = '/opt/demu-hub/hub.db'
CFG = '/opt/demu-hub/cf.json'
ACC = 'f7ef343bb134c6856c799e81d43ca14d'
OLD = 'd3038fcb-02d1-4c57-a00c-4d0e915011ab'
LOOKBACK_MIN = 15


def d1(sql, params):
    token = json.load(open(CFG))['token']
    body = json.dumps({'sql': sql, 'params': params}).encode()
    req = urllib.request.Request(
        f'https://api.cloudflare.com/client/v4/accounts/{ACC}/d1/database/{OLD}/query',
        data=body, headers={'Authorization': 'Bearer ' + token, 'Content-Type': 'application/json'})
    d = json.load(urllib.request.urlopen(req, timeout=40))
    if not d.get('success'):
        raise RuntimeError(str(d.get('errors'))[:300])
    return d['result'][0]['results'] or []


def ms(s):
    try:
        return int(datetime.datetime.fromisoformat(str(s).replace('Z', '+00:00')[:26]).timestamp() * 1000)
    except Exception:
        return 0


def prod_of(kind, payload):
    """只认报文里的 app 标识，不靠版本号猜。

    老客户端（app 为空）的 2.x 版本实测全是提权：报文里带
    managers=me.weishu.kernelsu、extra.backend=CVE-2026-98260、shizuku=true，
    run_start 的 extra 就是提权后端。因此无 app 标识的一律归 elevate。
    """
    if kind == 'hook':
        return 'hookmod'
    app = ''
    if isinstance(payload, dict):
        app = str(payload.get('app') or '').lower()
    if 'lightalbum' in app or app == 'slim':
        return 'slim'
    if 'hyperflow' in app:
        return 'hyperflow'
    if 'facetool' in app:
        return 'facetool'
    if 'recorder' in app or 'hyperisland' in app:
        return 'hyperisland'
    if 'steps' in app or 'demusteps' in app:
        return 'demusteps'
    return 'elevate'


def split_ver(v):
    v = str(v or '')
    if '(' in v and v.endswith(')'):
        a, b = v.rsplit('(', 1)
        code = b.rstrip(')')
        return a.strip(), int(code) if code.isdigit() else None
    return v.strip(), None


def main():
    db = sqlite3.connect(DBP, timeout=15)
    db.execute('PRAGMA busy_timeout = 15000')
    row = db.execute('SELECT max(ts) FROM events').fetchone()
    cur = int(row[0] or 0)
    if not cur:
        print('本地库为空，跳过（请先用全量迁移）')
        return 0
    since = datetime.datetime.utcfromtimestamp(cur / 1000 - LOOKBACK_MIN * 60).strftime('%Y-%m-%dT%H:%M:%SZ')
    total = 0
    offset = 0
    while True:
        rows = d1('SELECT id,at,kind,uid,name,device,ip,version,payload FROM events '
                  'WHERE at >= ? ORDER BY at LIMIT 500 OFFSET ?', [since, offset])
        if not rows:
            break
        for r in rows:
            vn, vc = split_ver(r.get('version'))
            raw = r.get('payload')
            pl = raw if isinstance(raw, dict) else None
            if not isinstance(raw, str):
                raw = json.dumps(raw, ensure_ascii=False)
            db.execute(
                'INSERT OR REPLACE INTO events (id,product,event,ts,device_id,brand,model,manufacturer,'
                'android,sdk,os_version,kernel,version_name,version_code,fingerprint,abi,locale,uid,name,ip,ua,raw) '
                'VALUES (?,?,?,?,?,NULL,NULL,NULL,NULL,NULL,NULL,NULL,?,?,NULL,NULL,NULL,?,?,?,NULL,?)',
                (r.get('id'), prod_of(r.get('kind'), pl), r.get('kind') or 'unknown',
                 ms(r.get('at')), r.get('device'), vn, vc, r.get('uid') or None,
                 r.get('name') or None, r.get('ip') or None, (raw or '')[:800]))
            total += 1
        db.commit()
        if len(rows) < 500:
            break
        offset += 500
    print(f'{datetime.datetime.now():%F %T} 同步完成，水位 {since}，写入 {total} 条')


if __name__ == '__main__':
    main()
