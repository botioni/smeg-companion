"""Redenumeste (aceeasi lungime) un toponim din NAMETOP.LZW si reconstruieste 020.BIN.
python map020_patch_name.py <020.BIN orig> <out.BIN> VECHI NOU   (VECHI si NOU in UTF-8, aceeasi lungime in octeti)"""
import sys, gzip, tarfile, io, os
sys.path.insert(0, os.path.dirname(__file__))
from rs_lzw import rs_decompress
from rs_lzw_enc import rs_compress
from map020_pack import pack
src, dst, old, new = sys.argv[1:5]
old = old.encode('utf8'); new = new.encode('utf8')
assert len(old) == len(new), 'aceeasi lungime in octeti'
t = tarfile.open(fileobj=io.BytesIO(gzip.open(src, 'rb').read()))
name = '020/49_00/TOP/NAMETOP.LZW'
d = t.extractfile(name).read()
nm = rs_decompress(d)[0]
needle = b'\0' + old + b'\0'
assert nm.count(needle) >= 1, 'nu exista'
nm2 = nm.replace(needle, b'\0' + new + b'\0')
enc = rs_compress(nm2, d[2:6])
assert rs_decompress(enc)[0] == nm2
tmp = os.path.join(os.path.dirname(dst) or '.', '_nametop.tmp')
open(tmp, 'wb').write(enc)
pack(src, dst, {name: tmp})
os.remove(tmp)
print('inlocuiri:', nm.count(needle), 'NAMETOP', len(d), '->', len(enc), 'BIN', os.path.getsize(dst))
