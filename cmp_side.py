from PIL import Image, ImageDraw, ImageFont

A = Image.open(r"C:\Users\user\smeg\cmp_now.png").convert("RGB")
B = Image.open(r"C:\Users\user\smeg\cmp_bak.png").convert("RGB")

W = max(A.width, B.width)
H = max(A.height, B.height)
PAD = 16
BAR = 30

out = Image.new("RGB", (W * 2 + PAD * 3, H + BAR + PAD * 2), (12, 16, 22))
d = ImageDraw.Draw(out)

try:
    font = ImageFont.truetype("arialbd.ttf", 18)
except Exception:
    font = ImageFont.load_default()

out.paste(A, (PAD, PAD + BAR))
out.paste(B, (PAD * 2 + W, PAD + BAR))

d.text((PAD + 4, PAD + 4), "ACUM (car.html / APK)", fill=(120, 220, 160), font=font)
d.text((PAD * 2 + W + 4, PAD + 4), "BACKUP (stick, vechi)", fill=(255, 160, 120), font=font)

out.save(r"C:\Users\user\smeg\cmp_side.png")
print("saved", out.size)
