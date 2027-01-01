"""Creeaza MAPFILES_020_<ver>.zip: fisierele de harta modificate (despachetate) care
se copiaza pe unitate in /sdhc:0/MAPPE/020 (test rapid, fara updater oficial).

Continut:
  MAPFILES/<cale relativa la MAPPE/020>  = membrii 020.BIN schimbati fata de original
  MAPFILES/fonemi.lzw                    = 020/fonemi.lzw din noul 020_PHONEMES.BIN
  MAPFILES/GRUPPO_4_CID.DAT + .inf
  MAPFILES/020_PHONEMES.BIN.inf
  MAPFILES/CD_VER.NAV.INF + .inf
  MAPFILES_MANIFEST.txt                  = <size>\\t<relpath> (la radacina zip-ului)
"""
import gzip, hashlib, io, json, os, shutil, sys, tarfile, time, zipfile

ROOT = r'C:\Users\user\smeg'
ORIG_BIN = r'C:\psamap\DATA\MAPPE\020\020.BIN'
NEW_DIR = os.path.join(ROOT, 'out', 'reg020_v12',
                       'SMEG_020_UPDATE_Toata_regiunea_020_dir')
NEW_BIN = os.path.join(NEW_DIR, 'DATA', 'MAPPE', '020', '020.BIN')
NEW_PH = os.path.join(NEW_DIR, 'DATA', 'MAPPE', '020', '020_PHONEMES.BIN')
OUT_ZIP = os.path.join(ROOT, 'out', 'reg020_v12', 'MAPFILES_020_v12.zip')
STATS = os.path.join(ROOT, 'out', 'reg020_v12', 'map_patch_stats.json')


def scan_tar(path):
    out = {}
    with gzip.open(path, 'rb') as g:
        with tarfile.open(fileobj=g, mode='r|') as t:
            for m in t:
                if not m.isfile():
                    continue
                f = t.extractfile(m)
                h = hashlib.md5()
                n = 0
                while True:
                    b = f.read(1 << 20)
                    if not b:
                        break
                    h.update(b)
                    n += len(b)
                out[m.name] = (n, h.hexdigest())
    return out


def main():
    t0 = time.time()
    print('scanez 020.BIN original...', flush=True)
    old = scan_tar(ORIG_BIN)
    print('scanez 020.BIN nou...', flush=True)
    new = scan_tar(NEW_BIN)
    changed = sorted(k for k, v in new.items() if old.get(k) != v)
    print(f'original {len(old)} membri, nou {len(new)}, schimbati {len(changed)}', flush=True)

    os.makedirs(os.path.dirname(OUT_ZIP), exist_ok=True)
    manifest = []   # (relpath, size)
    with zipfile.ZipFile(OUT_ZIP, 'w', zipfile.ZIP_DEFLATED, allowZip64=True, compresslevel=6) as z:
        # membrii schimbati din 020.BIN (in ordinea din arhiva)
        with gzip.open(NEW_BIN, 'rb') as g:
            with tarfile.open(fileobj=g, mode='r|') as t:
                for m in t:
                    if not m.isfile() or m.name not in set(changed):
                        continue
                    rel = m.name.split('/', 1)[1]
                    arc = 'MAPFILES/' + rel
                    f = t.extractfile(m)
                    with z.open(arc, 'w') as zo:
                        shutil.copyfileobj(f, zo, 1 << 20)
                    manifest.append((rel, m.size))

        # fonemi.lzw din noul 020_PHONEMES.BIN
        print('extrag fonemi.lzw...', flush=True)
        with gzip.open(NEW_PH, 'rb') as g:
            with tarfile.open(fileobj=g, mode='r|') as t:
                for m in t:
                    if m.isfile() and m.name.endswith('fonemi.lzw'):
                        f = t.extractfile(m)
                        with z.open('MAPFILES/fonemi.lzw', 'w') as zo:
                            shutil.copyfileobj(f, zo, 1 << 20)
                        manifest.append(('fonemi.lzw', m.size))
                        break

        # fisiere mici din DATA/MAPPE/020
        small = ['GRUPPO_4_CID.DAT', 'GRUPPO_4_CID.DAT.inf',
                 '020_PHONEMES.BIN.inf',
                 'CD_VER.NAV.INF', 'CD_VER.NAV.INF.inf']
        for n in small:
            p = os.path.join(NEW_DIR, 'DATA', 'MAPPE', '020', n)
            if not os.path.exists(p):
                print('LIPSA', p, flush=True)
                continue
            z.write(p, 'MAPFILES/' + n, compress_type=zipfile.ZIP_DEFLATED)
            manifest.append((n, os.path.getsize(p)))

        z.writestr('MAPFILES_MANIFEST.txt',
                   ''.join(f'{sz}\t{rel}\n' for rel, sz in sorted(manifest)))

    tot = sum(s for _, s in manifest)
    st = dict(zip=OUT_ZIP, zip_size=os.path.getsize(OUT_ZIP),
              files=len(manifest), total_bytes=tot,
              changed_bin=len(changed), elapsed=round(time.time() - t0, 1))
    json.dump(st, open(STATS, 'w'), indent=2)
    print('GATA:', st['zip'], st['zip_size'], 'B;', st['files'], 'fis;', tot, 'B', flush=True)


if __name__ == '__main__':
    main()
