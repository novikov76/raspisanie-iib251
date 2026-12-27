"""Download public timetable tables, with a small delay and conditional requests."""
import json, re, time, sys, subprocess
from pathlib import Path
from urllib.request import Request, urlopen
from urllib.parse import quote
from urllib.error import HTTPError

base = 'https://kuzstu.ru/web-content/sitecontent/studentu/raspisanie/'
tmp = Path('.tables')
tmp.mkdir(exist_ok=True)
def fetch(file, stamp=None):
    headers = {'User-Agent':'KuzSTU student timetable mirror/1.0'}
    if stamp:
        headers['If-Modified-Since'] = stamp
    with urlopen(Request(base + quote(file), headers=headers), timeout=15) as r:
        return r.read(3000000), r.headers.get('Last-Modified')

html = fetch('raspisan.html')[0].decode('cp1251')
groups = {}
spo = False
for row in re.findall(r'<TR\b.*?</TR>',html,re.S|re.I):
    if 'HREF="СПО"' in row:
        spo = True
        continue
    for course,cell in enumerate(re.findall(r'<TD\b.*?</TD>',row,re.S|re.I),1):
        m = re.search(r'HREF="([А-Яа-яЁё]+-\d+)\.html"',cell,re.I)
        if m:
            groups[m[1]] = dict(name=m[1], course=course, spo=spo)
if len(groups)<200 or 'ИИб-251' not in groups:
    raise ValueError('Invalid catalog')
print(len(groups),flush=True)
catalog = Path('data/groups.json')
old = {g['name']:g for g in json.loads(catalog.read_text('utf8'))} if catalog.exists() else {}
for i,(name,g) in enumerate(groups.items()):
    out = tmp/(name+'.html')
    if '--reuse' in sys.argv and out.exists():
        g['stamp'] = old.get(name,{}).get('stamp')
        continue
    stamp = old.get(name,{}).get('stamp')
    time.sleep(.28)
    try:
        raw, updated = fetch(name+'.html',stamp)
        if name not in raw.decode('cp1251') or b'<TABLE' not in raw:
            raise ValueError('Invalid page')
        out.write_bytes(raw)
        g['stamp'] = updated
    except Exception as e:
        if not isinstance(e,HTTPError) or e.code!=304:
            print(name,e,flush=True)
        g['stamp'] = stamp
    if i%50==0: print(i,flush=True)
(tmp/'list.json').write_text(json.dumps(list(groups.values()),ensure_ascii=False),'utf8')
subprocess.run(['node','generate.js'],check=True)
