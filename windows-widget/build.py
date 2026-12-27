"""Build the native Windows widget using LLVM/MinGW and the .NET Framework compiler."""
import argparse
import json
import os
from pathlib import Path
import re
import shutil
import struct
import subprocess

HERE = Path(__file__).resolve().parent
OUT = HERE / 'build'
CSC = Path(os.environ['WINDIR']) / 'Microsoft.NET/Framework64/v4.0.30319/csc.exe'


def resource(t, i, data):
    header = struct.pack('<IIHHHHIHHII', len(data), 32, 65535, t, 65535, i,
                         0, 0x1030 if t else 0, 0, 0, 0)
    return header + data + b'\0' * (-len(data) % 4)


def compile_cs(target, *opts):
    subprocess.run([CSC, '/nologo', '/codepage:65001', '/platform:x86', '/optimize+',
                    '/r:System.Windows.Forms.dll', '/r:System.Drawing.dll', '/r:System.Web.Extensions.dll',
                    '/resource:' + str(HERE.parent / 'data/groups.json') + ',groups.json',
                    '/resource:' + str(HERE.parent / 'palettes.js') + ',palettes.js',
                    '/out:' + str(OUT / target), *opts, HERE / 'Update.cs', HERE / 'Appearance.cs'], check=True)


def schedule():
    html = (HERE.parent / 'index.html').read_text(encoding='utf-8')
    data = json.loads(re.search(r'<script id="data"[^>]*>(.*?)</script>', html, re.S)[1])
    rows = []
    for day, entries in sorted(data.items()):
        rows.append(day)
        for entry in entries:
            rows.append('\t'.join(str(entry[key]) for key in
                                  ('slot', 'group', 'type', 'subject', 'teacher', 'room')))
    return rows


def verify(rows):
    compile_cs('Check.exe', '/define:VERIFY', '/target:exe')
    subprocess.run([OUT / 'Check.exe', HERE.parent / 'data/groups'], check=True)
    imported = subprocess.check_output(
        [OUT / 'Check.exe', HERE.parent / 'data/rasp.html']).decode('utf-8-sig').splitlines()
    for i, (a, b) in enumerate(zip(rows, imported), 1):
        if a != b:
            raise ValueError(f'Row {i}: website={a!r}, widget={b!r}')
    if len(rows) != len(imported):
        raise ValueError(f'Row count: website={len(rows)}, widget={len(imported)}')
    print('Matching entries:', sum('\t' in row for row in rows))


def check_filters(rows):
    rendered = (OUT / 'filtered.tsv').read_text(encoding='utf-8').splitlines()
    expected = []
    for group in ('0', '1', '2'):
        matching = [r for r in rows if '\t' not in r or group == '0'
                    or r.split('\t')[1] in ('0', group)]
        expected.extend(matching)
        print('Filter', group, 'entries:', sum('\t' in row for row in matching))
    if rendered != expected:
        raise ValueError('Filtered records differ from the website')


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--cc', default=shutil.which('clang'))
    parser.add_argument('--check', action='store_true', help='Compare the two schedule snapshots')
    parser.add_argument('--preview', action='store_true', help='Build and run the offline preview tests')
    args = parser.parse_args()
    if not args.cc:
        parser.error('Supply --cc with the path to the LLVM-MinGW clang executable')
    OUT.mkdir(exist_ok=True)
    rows = schedule()
    if args.check:
        verify(rows)
    seed = ('\n'.join(rows) + '\n').encode()
    (OUT / 'seed.h').write_text('static const unsigned char seed[]={' +
                                ','.join(map(str, seed)) + ',0};', encoding='ascii')
    manifest = resource(24, 1, (HERE / 'card.manifest').read_bytes())
    (OUT / 'card.res').write_bytes(resource(0, 0, b'') + manifest)
    compile_cs('Update.exe', '/target:winexe')
    cmd = [args.cc, '--target=x86_64-w64-windows-gnu', '-Os', '-Wall', '-s',
           '-mwindows', '-I', str(OUT), HERE / 'widget.c', OUT / 'card.res',
           '-lgdi32', '-lshell32', '-lcomctl32']
    subprocess.run(cmd + ['-o', OUT / 'IIB251Lite.exe'], check=True)
    if args.preview:
        subprocess.run(cmd + ['-DPREVIEW', '-o', OUT / 'Preview.exe'], check=True)
        subprocess.run([OUT / 'Preview.exe'], cwd=OUT, check=True)
        check_filters(rows)


if __name__ == '__main__':
    main()
