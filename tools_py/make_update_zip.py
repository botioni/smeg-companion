"""Creeaza un pachet de update pentru SMEG+ (structura oficiala pe stick USB).

build_update(base, bin, out_zip, cid=None, version=120, work=None)

Actualizeaza: 020.BIN (+md5), DESCRI.DAT (size + CRC), CD_VER.NAV.INF (VERSION + CID_SIZE),
.inf-urile (CRC32 + SIZE), md5 media. Nu exista limita de dimensiune.
"""
import os, sys, shutil, zipfile, hashlib, argparse, time, re, zlib

def md5(p):
    h = hashlib.md5()
    with open(p, 'rb') as f:
        for b in iter(lambda: f.read(1 << 20), b''): h.update(b)
    return h.hexdigest()

def crc32_file(p):
    c = 0
    with open(p, 'rb') as f:
        for b in iter(lambda: f.read(1 << 20), b''): c = zlib.crc32(b, c)
    return c & 0xffffffff

def get_size_line(path, key):
    try:
        for ln in open(path, 'r', encoding='latin1').read().splitlines():
            if ln.startswith(key) and ',size,' in ln:
                return int(ln.rsplit(',size,', 1)[1])
    except Exception:
        pass
    return None

def update_inf(inf_path, data_path):
    """Scrie CRC32 (8 hex) + SIZE in .inf (pastreaza restul liniilor)."""
    if not os.path.exists(inf_path): return
    crc = crc32_file(data_path); size = os.path.getsize(data_path)
    d = open(inf_path, 'rb').read().split(b'\r\n')
    out = []
    for i, x in enumerate(d):
        if i == 0: out.append(('%08x' % crc).encode())
        elif x.startswith(b'SIZE:'): out.append(b'SIZE:%d' % size)
        else: out.append(x)
    open(inf_path, 'wb').write(b'\r\n'.join(out))

def build_update(base, bin_path, out_zip, cid=None, version=120, work=None, license_path=None):
    work = work or (os.path.splitext(out_zip)[0] + '_dir')
    if os.path.isdir(work): shutil.rmtree(work)
    print('copiez structura oficiala...', flush=True)
    shutil.copytree(base, work)
    d020 = os.path.join(work, 'DATA', 'MAPPE', '020')
    descri = os.path.join(work, 'MAPPE', '020', 'DESCRI.DAT')
    old_bin = get_size_line(descri, 'CID,020,')
    target = os.path.join(d020, '020.BIN')
    new_bin = os.path.getsize(bin_path)
    print('inlocuiesc 020.BIN: %s -> %s B' % (old_bin, new_bin), flush=True)
    shutil.copyfile(bin_path, target)
    old_cid = new_cid = None
    if cid:
        old_cid = get_size_line(descri, 'GRUPPO_CID,020,')
        new_cid = os.path.getsize(cid)
        print('inlocuiesc GRUPPO_4_CID.DAT: %s -> %s B' % (old_cid, new_cid), flush=True)
        shutil.copyfile(cid, os.path.join(d020, 'GRUPPO_4_CID.DAT'))
        update_inf(os.path.join(d020, 'GRUPPO_4_CID.DAT.inf'), os.path.join(d020, 'GRUPPO_4_CID.DAT'))
    # CD_VER.NAV.INF: versiune + dimensiuni + .inf CRC/SIZE
    cdv = os.path.join(d020, 'CD_VER.NAV.INF')
    delta = (new_bin - (old_bin or new_bin)) + ((new_cid - old_cid) if (cid and old_cid) else 0)
    if os.path.exists(cdv):
        lines = open(cdv, 'r', encoding='latin1').read().splitlines(); out = []
        for ln in lines:
            if ln.startswith('VERSION:') and version > 0:
                out.append('VERSION:%d' % version)
            elif ln.startswith('CID_SIZE') and delta:
                m = re.match(r'(CID_SIZE(?:_\d+)?):(\d+)', ln)
                out.append('%s:%d' % (m.group(1), int(m.group(2)) + delta) if m else ln)
            else:
                out.append(ln)
        open(cdv, 'w', encoding='latin1', newline='\r\n').write('\n'.join(out) + '\n')
        update_inf(cdv + '.inf', cdv)
    # DESCRI.DAT: size-uri + CRC-uri pentru fisierele modificate (dupa actualizarea .inf)
    crc_map = {
        'CD_VER.NAV.INF': os.path.join(d020, 'CD_VER.NAV.INF'),
    }
    if cid:
        crc_map['GRUPPO_4_CID.DAT'] = os.path.join(d020, 'GRUPPO_4_CID.DAT')
        crc_map['GRUPPO_4_CID.DAT.inf'] = os.path.join(d020, 'GRUPPO_4_CID.DAT.inf')
    if os.path.exists(os.path.join(d020, 'CD_VER.NAV.INF.inf')):
        crc_map['CD_VER.NAV.INF.inf'] = os.path.join(d020, 'CD_VER.NAV.INF.inf')
    txt = open(descri, 'r', encoding='latin1').read().splitlines(); out = []
    for ln in txt:
        if ln.startswith('CID,020,') and ',size,' in ln:
            out.append(ln.rsplit(',size,', 1)[0] + ',size,%d' % new_bin)
        elif cid and ln.startswith('GRUPPO_CID,020,') and ',size,' in ln:
            out.append(ln.rsplit(',size,', 1)[0] + ',size,%d' % new_cid)
        elif ',CRC,' in ln:
            base = ln.split('\\')[-1].split(',')[0]
            if base in crc_map and os.path.exists(crc_map[base]):
                out.append(ln.rsplit(',CRC,', 1)[0] + ',CRC,%04x' % (crc32_file(crc_map[base]) & 0xffff))
            else:
                out.append(ln)
        else:
            out.append(ln)
    open(descri, 'w', encoding='latin1', newline='\r\n').write('\n'.join(out) + '\n')
    # md5 media
    mp = os.path.join(work, 'UHD6E2P01190REU_MEDIA_CONTENT.md5')
    if os.path.exists(mp):
        up = {
            'DATA\\MAPPE\\020\\020.BIN': target,
            'MAPPE\\020\\DESCRI.DAT': descri,
            'DATA\\MAPPE\\020\\CD_VER.NAV.INF': cdv,
            'DATA\\MAPPE\\020\\CD_VER.NAV.INF.inf': cdv + '.inf',
        }
        if cid:
            up['DATA\\MAPPE\\020\\GRUPPO_4_CID.DAT'] = os.path.join(d020, 'GRUPPO_4_CID.DAT')
            up['DATA\\MAPPE\\020\\GRUPPO_4_CID.DAT.inf'] = os.path.join(d020, 'GRUPPO_4_CID.DAT.inf')
        lines = open(mp, 'r', encoding='latin1').read().splitlines(); out = []
        for ln in lines:
            done = False
            for rel, p in up.items():
                if ln.endswith('*' + rel):
                    out.append('%s *%s' % (md5(p), rel)); done = True; break
            if not done: out.append(ln)
        open(mp, 'w', encoding='latin1', newline='\r\n').write('\n'.join(out) + '\n')
    # README
    readme = os.path.join(work, 'CITESTE_UPDATE.txt')
    open(readme, 'w', encoding='utf8').write(
        'SMEG+ harta 020 - pachet de update\n'
        '================================\n\n'
        '1. Copiaza CONTINUTUL acestui folder in radacina stick-ului USB (FAT32),\n'
        '   astfel incat pe stick sa fie direct folderele DATA, MAPPE, UPG si fisierele din radacina.\n'
        '2. Scoate stick-ul, porneste unitatea, intra in NAVIGATIE si ruleaza update-ul de harta.\n'
        '3. Nu scoate stick-ul pana nu se termina; unitatea reporneste.\n\n'
        'Continut: 020.BIN nou (%d B), versiune CD_VER.NAV %s.\n'
        'BACKUP inainte: copiaza /sdhc:0/DATA/MAPPE/020/020.BIN pe stick.\n' % (new_bin, version))
    if license_path and os.path.exists(license_path):
        shutil.copyfile(license_path, os.path.join(work, 'license'))
        with open(readme, 'a', encoding='utf8') as rf:
            rf.write('Include fisierul "license" (activare harta pentru VIN-ul masinii).\n')
    print('creez arhiva...', flush=True); t0 = time.time()
    with zipfile.ZipFile(out_zip, 'w', zipfile.ZIP_STORED, allowZip64=True) as z:
        for root, dirs, files in os.walk(work):
            for f in files:
                p = os.path.join(root, f); rel = os.path.relpath(p, work)
                z.write(p, rel)
    print('OK: %s (%.0f MB, %.0f s)' % (out_zip, os.path.getsize(out_zip)/1e6, time.time()-t0), flush=True)
    return out_zip

def add_license_to_zip(zip_path, key, out_path=None):
    """Adauga/inlocuieste fisierul 'license' in radacina unui ZIP de update existent."""
    out_path = out_path or zip_path
    tmp = out_path + '.tmp'
    with zipfile.ZipFile(zip_path, 'r') as zi, zipfile.ZipFile(tmp, 'w', zipfile.ZIP_STORED, allowZip64=True) as zo:
        for item in zi.infolist():
            if item.filename.replace('\\', '/') == 'license':
                continue
            item.compress_type = zipfile.ZIP_STORED
            with zi.open(item, 'r') as src, zo.open(item, 'w') as dst:
                shutil.copyfileobj(src, dst, 1 << 20)
        zo.writestr('license', key.encode('ascii'))
    os.replace(tmp, out_path)
    return out_path

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--base', default=r'C:\psamap')
    ap.add_argument('--bin', required=True)
    ap.add_argument('--cid', default=None)
    ap.add_argument('--out', required=True)
    ap.add_argument('--version', type=int, default=120)
    a = ap.parse_args()
    build_update(a.base, a.bin, a.out, a.cid, a.version)
    q = os.path.join(os.path.dirname(a.out), 'quicktest'); os.makedirs(q, exist_ok=True)
    shutil.copyfile(a.bin, os.path.join(q, '020.BIN'))
    print('quicktest: %s' % os.path.join(q, '020.BIN'), flush=True)

if __name__ == '__main__':
    main()
