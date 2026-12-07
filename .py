p=r"C:\Users\user\smeg\unit.html"
s=open(p,encoding="utf-8").read()

# viteza mai mica
s=s.replace("#sp{position:absolute;left:0;top:34px;width:424px;text-align:center;font-size:172px;line-height:172px;font-weight:bold}",
            "#sp{position:absolute;left:0;top:64px;width:424px;text-align:center;font-size:118px;line-height:118px;font-weight:bold}")

# baterie mai mica (orizontala)
s=s.replace("#bat{position:absolute;left:584px;top:19px;width:56px;height:20px;border:2px solid #fff;overflow:hidden}",
            "#bat{position:absolute;left:598px;top:22px;width:40px;height:14px;border:1px solid #fff;overflow:hidden}")
s=s.replace("#bn{position:absolute;left:644px;top:27px;width:3px;height:8px;background:#fff}",
            "#bn{position:absolute;left:639px;top:26px;width:2px;height:6px;background:#fff}")
s=s.replace("#bf{position:absolute;left:0;top:0;height:20px;width:0;background:#37d67a}",
            "#bf{position:absolute;left:0;top:0;height:14px;width:0;background:#37d67a}")
s=s.replace("#bp{position:absolute;left:0;top:0;width:56px;line-height:20px;text-align:center;font-size:15px;font-weight:bold;color:#fff}",
            "#bp{position:absolute;left:0;top:0;width:40px;line-height:14px;text-align:center;font-size:10px;font-weight:bold;color:#fff}")
s=s.replace("*0.56)+'px'","*0.40)+'px'")
open(p,"w",encoding="utf-8").write(s)
print("unit: viteza 118px, baterie 40x14")
