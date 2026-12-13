"""Gera o update.json lido pelo atualizador do app (anexado a cada release do GitHub)."""
import datetime, hashlib, json, os, re, sys

apk_path, version_code = sys.argv[1], int(sys.argv[2])
gradle = open("app/build.gradle.kts", encoding="utf-8").read()
version_name = re.search(r'versionName\s*=\s*"([^"]+)"', gradle).group(1)
min_sdk = int(re.search(r'minSdk\s*=\s*(\d+)', gradle).group(1))
data = open(apk_path, "rb").read()
notes = open("RELEASE_NOTES.md", encoding="utf-8").read().strip() if os.path.exists("RELEASE_NOTES.md") else ""
info = {
    "versionCode": version_code,
    "versionName": version_name,
    "apk": os.path.basename(apk_path),
    "sha256": hashlib.sha256(data).hexdigest(),
    "size": len(data),
    "minSdk": min_sdk,
    "publishedAt": datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
    "notes": notes,
}
out = os.path.join(os.path.dirname(apk_path), "update.json")
json.dump(info, open(out, "w", encoding="utf-8"), ensure_ascii=False, indent=2)
print(json.dumps({k: v for k, v in info.items() if k != "notes"}, indent=2))
