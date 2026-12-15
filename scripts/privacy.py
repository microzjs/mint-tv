"""Offline preflight. Never print the matched text."""
import io, pathlib, re, subprocess, sys, zipfile
root = pathlib.Path(__file__).resolve().parents[1]
checks = {
    "email": rb"(?i)\b[\w.+-]{1,64}@(?!users\.noreply\.github\.com\b|example\.(?:com|org)\b)[\w.-]{1,120}\.[a-z]{2,15}\b",
    "home": rb"(?i)(?:[a-z]:[\\/]+users[\\/]+|/users/|/home/)[a-z0-9_.-]{2,}",
    "key": rb"-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----|github_pat_[a-zA-Z0-9_]{50,}|gh[pousr]_[a-zA-Z0-9]{35,}",
    "device": rb"(?i)\b(?:serialno|android_id|imei|bssid)\s*[:=]\s*[0-9a-z:-]{8,}",
}
issues = set()
def scan(path, data):
    if re.search(r"(?i)(?:^|/)(?:local\.properties|\.env(?:\..*)?|.*\.(?:p12|jks|keystore|pem|log))$",path):
        issues.add((path,"restricted file"))
    if path.lower().endswith((".zip",".apk")):
        with zipfile.ZipFile(io.BytesIO(data)) as z:
            for item in z.infolist():
                scan(path+"!"+item.filename,z.read(item))
        return
    if path.endswith((".jar",".so")):return
    if data.startswith(b"\x89PNG"):
        pos=8
        meta=[]
        while pos+12<=len(data):
            size=int.from_bytes(data[pos:pos+4],"big")
            if data[pos+4:pos+8]!=b"IDAT":meta.append(data[pos+8:pos+8+size])
            pos+=size+12
        data=b" ".join(meta)
    data=data.replace(b"\0",b"")
    for name,pattern in checks.items():
        if name=="email" and b"@" not in data:continue
        if re.search(pattern,data): issues.add((path,name))
if "--git" in sys.argv:
    for f in subprocess.check_output(["git","ls-files","-z"],cwd=root).decode().split("\0"):
        if f:scan(f,(root/f).read_bytes())
    scan("commit",subprocess.check_output(["git","log","-1","--format=%ae %ce %B"],cwd=root))
else:
    for f in root.rglob("*"):
        rel=f.relative_to(root)
        if f.is_file() and not set(rel.parts)&{".git",".gradle","build",".idea"}:
            scan(rel.as_posix(),f.read_bytes())
for arg in sys.argv[1:]:
    if arg!="--git":scan("artifact"+pathlib.Path(arg).suffix,pathlib.Path(arg).read_bytes())
for path,kind in sorted(issues):print(kind,path)
print("Review findings:",len(issues))
sys.exit(bool(issues))