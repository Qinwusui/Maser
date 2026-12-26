#!/usr/bin/env python3
"""Verify the actual shipped bundle and ELF, including host-owned SPI exclusion."""
import hashlib, io, json, os, pathlib, re, struct, subprocess, sys, tempfile, zipfile
root = pathlib.Path(__file__).resolve().parents[3]
sdk = pathlib.Path(os.environ.get('ANDROID_SDK_ROOT') or os.environ.get('ANDROID_HOME') or pathlib.Path.home()/'Library/Android/sdk')
version = int(sys.argv[1]) if len(sys.argv) > 1 else 1
bundle = root/f'build/plugins/n2n-{version}.mvpn'
with zipfile.ZipFile(bundle) as z:
    manifest = json.loads(z.read('manifest.json'))
    assert manifest == dict(engineId='n2n', version=version, entryClass='xyz.liusui.maser.plugins.n2n.N2nEngine',hostApi=1,protocol=1,abi='arm64-v8a',minSdk=24,files=manifest['files'])
    assert set(z.namelist()) == {'manifest.json','plugin.jar','lib/arm64-v8a/libmaser_n2n.so'}
    for name, digest in manifest['files'].items(): assert hashlib.sha256(z.read(name)).hexdigest() == digest
    elf = z.read('lib/arm64-v8a/libmaser_n2n.so')
    assert elf[:6] == b'\x7fELF\x02\x01' and struct.unpack_from('<H',elf,18)[0] == 183
    offset = struct.unpack_from('<Q',elf,32)[0]
    stride, count = struct.unpack_from('<HH',elf,54)
    for i in range(count):
        kind, flags, at, va, pa, size, mem, align = struct.unpack_from('<IIQQQQQQ',elf,offset+i*stride)
        if kind == 1: assert align >= 16384 and (va-at) % 16384 == 0
        if kind == 0x6474e551: assert flags & 1 == 0
    with tempfile.TemporaryDirectory(dir=root/'plugins/n2n/build') as tmp:
        tmp=pathlib.Path(tmp); lib=tmp/'lib.so'; lib.write_bytes(elf)
        ndk=pathlib.Path(os.environ.get('ANDROID_NDK_HOME') or sdk/'ndk/27.3.13750724')
        readelf, = (ndk/'toolchains/llvm/prebuilt').glob('*/bin/llvm-readelf')
        dynamic=subprocess.check_output([readelf,'-d',lib],text=True)
        assert set(re.findall(r'Shared library: \[(.*?)\]',dynamic)) <= {'liblog.so','libc.so','libdl.so','libm.so'}
        symbols=subprocess.check_output([readelf,'--dyn-syms',lib],text=True)
        for method in ['nativeStart','nativeStop','nativeSelfTest']:
            assert 'Java_xyz_liusui_maser_plugins_n2n_N2nEngine_'+method in symbols
        with zipfile.ZipFile(io.BytesIO(z.read('plugin.jar'))) as dex:
            assert dex.namelist()==['classes.dex']
            data=dex.read('classes.dex');assert data[:8] == b'dex\n035\0' or data[:8] == b'dex\n037\0'
            path=tmp/'classes.dex';path.write_bytes(data)
            dump=subprocess.check_output([sdk/'build-tools/36.0.0/dexdump',path],text=True)
            classes=re.findall(r"Class descriptor\s*:\s*'(.*?)'",dump)
            assert 'Lxyz/liusui/maser/plugins/n2n/N2nEngine;' in classes
            assert not any(x.startswith('Lxyz/liusui/maser/vpn/') for x in classes)
            assert not any(x.startswith('Lwang/switchy/hin2n/') for x in classes)
print('PASS manifest, hashes, exact single SO, AArch64 ELF, 16 KiB loads, system dependencies, JNI exports, DEX API24, no duplicate SPI')
print('SHA256',hashlib.sha256(bundle.read_bytes()).hexdigest(),'bytes',bundle.stat().st_size)
