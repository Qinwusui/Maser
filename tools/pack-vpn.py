#!/usr/bin/env python3
"""Deterministic unsigned .mvpn upload bundle. The registry signs the final archive."""
import hashlib, io, json, os, re, sys, zipfile
from pathlib import Path


def archive(entries):
    out = io.BytesIO()
    with zipfile.ZipFile(out, 'w') as z:
        for name, content in sorted(entries.items()):
            entry = zipfile.ZipInfo(name)
            entry.external_attr = 0o100444 << 16
            z.writestr(entry, content, compress_type=zipfile.ZIP_DEFLATED)
    return out.getvalue()


def pack(engine, version, entry, dex, native):
    if not re.fullmatch('[a-z][a-z0-9_-]{0,47}', engine) or not 0 < int(version) <= 2**31-1:
        raise ValueError('bad engine or version')
    if not re.fullmatch(r'[a-zA-Z_]\w*(?:\.[a-zA-Z_]\w*)+', entry):
        raise ValueError('bad entry point')
    classes = {p.name: p.read_bytes() for p in Path(dex).glob('classes*.dex')}
    if not classes or set(classes) != {'classes%s.dex' % (i if i>1 else '') for i in range(1, len(classes)+1)}:
        raise ValueError('missing dex or gap')
    for data in classes.values():
        if data[:8] not in (b'dex\n035\0', b'dex\n037\0'):
            raise ValueError('D8 must target API 24')
    files = {'plugin.jar':archive(classes)}
    for path in Path(native).glob('lib*.so'):
        data = path.read_bytes()
        if data[:6] != b'\x7fELF\x02\x01' or data[18:20] != b'\xb7\x00':
            raise ValueError('not arm64: '+path.name)
        files['lib/arm64-v8a/'+path.name] = data
    if len(files)<2:
        raise ValueError('no native library')
    manifest = dict(engineId=engine,version=int(version),entryClass=entry,hostApi=1,protocol=1,abi='arm64-v8a',minSdk=24,
                    files={p:hashlib.sha256(b).hexdigest() for p,b in files.items()})
    development = os.getenv('MASER_DEV_PLUGIN') == '1'
    if development:
        manifest['development'] = True
    files['manifest.json']=json.dumps(manifest,sort_keys=True,separators=(',',':')).encode()
    dest=Path(__file__).resolve().parents[1]/'build'/'plugins'/f'{engine}-{int(version)}.mvpn'
    if development:
        dest = dest.parent / 'dev' / dest.name
    dest.parent.mkdir(exist_ok=True,parents=True)
    dest.write_bytes(archive(files))
    print(dest)

if __name__=='__main__':
    pack(*sys.argv[1:])
