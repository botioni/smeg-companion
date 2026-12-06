"""Raport HTML read-only al bazelor SQLite SMEG. Folosire: python db_report.py out.html baza1.sqlite baza2.sqlite ...
Foloseste smeg_probe/app/src/main/assets/dict.json pentru explicatii (aceleasi ca in APK)."""
import sqlite3, json, sys, os, html
D = json.load(open(os.path.join(os.path.dirname(__file__), '..', 'smeg_probe', 'app', 'src', 'main', 'assets', 'dict.json'), encoding='utf-8'))
e = html.escape
def render(path):
    name = os.path.splitext(os.path.basename(path))[0]
    c = sqlite3.connect('file:' + path + '?mode=ro', uri=True)
    h = [f'<h2>{e(name)}</h2><p class=d>{e(D["db"].get(name, ""))}</p>']
    for tn, sql in c.execute("select name,sql from sqlite_master where type='table' and name not like 'sqlite_%'"):
        rows = c.execute(f'select * from "{tn}"').fetchall()
        cols = [x[1] for x in c.execute(f'pragma table_info("{tn}")')]
        h.append(f'<h3>{e(tn)} <small>({len(rows)} randuri)</small></h3><p class=d>{e(D["table"].get(tn, ""))}</p>')
        if tn == 'UP_Keys':
            h.append('<p class=d>Tip: ' + e(', '.join(f'{k}={v}' for k, v in D['up_type'].items())) + '. "reset" = revine la valoarea din fabrica la reset.</p>')
            h.append('<table><tr><th>Sectiune</th><th>Nume</th><th>Tip</th><th>Idx</th><th>Valoare</th><th>reset</th><th>Ce inseamna</th></tr>')
            last = None
            for r in c.execute('select Section,Name,Type,Idx,IntValue,FloatValue,StringValue,BlobValue,reset_factory_enabled from UP_Keys order by Section,Name,Idx'):
                sec, nm, ty, ix, iv, fv, sv, bv, rf = r
                val = iv if iv is not None else fv if fv is not None else sv if sv is not None else ('<blob %dB>' % len(bv) if bv is not None else '')
                if sec != last:
                    h.append(f'<tr><td colspan=7 style="background:#dde"><b>{e(sec)}</b> - {e(D["up_section"].get(sec, ""))}</td></tr>'); last = sec
                note = D['up_key'].get(sec + '.' + nm, '')
                h.append(f'<tr><td>{e(sec)}</td><td>{e(nm)}</td><td>{e(D["up_type"].get(str(ty), str(ty)))}</td><td>{ix}</td><td>{e(str(val))}</td><td>{rf}</td><td>{e(note)}</td></tr>')
            h.append('</table>')
            continue
        h.append('<table><tr>' + ''.join(f'<th>{e(k)}<br><small>{e(D["col"].get(k, ""))}</small></th>' for k in cols) + '</tr>')
        for r in rows[:200]:
            h.append('<tr>' + ''.join(f'<td>{e(str(v)) if not isinstance(v, bytes) else "&lt;blob %dB&gt;" % len(v)}</td>' for v in r) + '</tr>')
        if name == 'cheatcodes':
            pass
        h.append('</table>')
        if tn == 'cheatcodes':
            h.append('<h4>Ce face fiecare cod</h4><ul>' + ''.join(f'<li><b>{e(k)}</b>: {e(D["cheatcodes"].get(k, "?"))}</li>' for k, in c.execute('select name from cheatcodes')) + '</ul>')
    return '\n'.join(h)
out = sys.argv[1]
body = '\n'.join(render(p) for p in sys.argv[2:])
flags = ''.join(f'<tr><td>{e(k)}</td><td>{e(v)}</td></tr>' for k, v in sorted(D['flags'].items()))
open(out, 'w', encoding='utf-8').write(f'''<!doctype html><meta charset=utf-8><title>SMEG+ baze config (read-only)</title>
<style>body{{font:14px system-ui;margin:20px;max-width:1100px}}table{{border-collapse:collapse;margin:8px 0}}td,th{{border:1px solid #ccc;padding:3px 8px;vertical-align:top}}th{{background:#eee;text-align:left}}small{{color:#666;font-weight:400}}.d{{color:#333;background:#f6f6f0;padding:6px 10px;border-left:3px solid #888}}</style>
<h1>SMEG+ I - baze de configurare (read-only, din sablonul firmware 5.43)</h1>
<p>Sursa: SMEG_PLUS_UPG/NAV/system.bin. Valorile sunt cele din sablon; bazele vii de pe unitate pot diferi. Explicatiile vin din analiza firmware-ului; "necunoscut" = neidentificat.</p>
{body}
<h2>Dictionar flag-uri / optiuni gasite in firmware</h2><table><tr><th>Nume</th><th>Inseamna</th></tr>{flags}</table>''')
print('scris', out)
