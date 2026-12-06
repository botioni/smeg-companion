import sys

path, out = sys.argv[1], sys.argv[2]
d = open(path, "rb").read()
REC = 92
n = len(d) // REC
print("size", len(d), "recs", n, "rem", len(d) % REC)

def nm(b):
    return b.split(b"\x00")[0].decode("latin1")

ok = 0
for i in range(min(n, 200)):
    r = d[i * REC:(i + 1) * REC]
    if nm(r[:41]) == nm(r[41:82]) and nm(r[:41]):
        ok += 1
print("first 200 recs where name1==name2:", ok)

want = ["BUCURESTI", "CLUJ-NAPOCA", "CONSTANTA", "TIMISOARA", "IASI", "BRASOV", "SIBIU",
        "ORADEA", "CRAIOVA", "GALATI", "PLOIESTI", "SOFIA", "BELGRAD", "ATHINA", "ATHENS",
        "THESSALONIKI", "ZAGREB", "BEOGRAD", "VARNA", "PLOVDIV", "SKOPJE", "TIRANA", "SARAJEVO"]
with open(out, "w", encoding="utf-8") as f:
    for i in range(n):
        r = d[i * REC:(i + 1) * REC]
        a = nm(r[:41])
        if any(a.upper().startswith(w) for w in want):
            f.write("%d %s tail=%s\n" % (i, a, r[82:].hex(" ")))
    f.write("--- first 12 recs ---\n")
    for i in range(12):
        r = d[i * REC:(i + 1) * REC]
        f.write("%d %s tail=%s\n" % (i, nm(r[:41]), r[82:].hex(" ")))
print("ok")
