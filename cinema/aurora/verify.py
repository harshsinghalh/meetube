"""Read-only release guardrails. These checks complement runtime tests and a dependency advisory scan."""
import json
from pathlib import Path
import re
import xml.etree.ElementTree as xml

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
MOBILE = ROOT / "mobile/src/stmobile"
SRC = MOBILE / "java/com/newtube/mobile"
ANDROID = "{http://schemas.android.com/apk/res/android}"


def require(condition, message):
    if not condition:
        raise SystemExit(message)


def components():
    manifest = xml.parse(MOBILE / "AndroidManifest.xml")
    package = "com.newtube.mobile.meesave."
    nodes = {x.get(ANDROID + "name")[len(package):]: x
             for x in manifest.find("application") if x.get(ANDROID + "name", "").startswith(package)}
    require(set(nodes) == {"MeeSaveActivity", "MeeSaveService", "MeeSaveShareActivity"}, "Review component surface")
    for name, node in nodes.items():
        exported = name == "MeeSaveShareActivity"
        require(node.get(ANDROID + "exported") == str(exported).lower(), "Unexpected export " + name)
    receiver = nodes["MeeSaveShareActivity"]
    require([i.get(ANDROID + "name") for i in receiver.iter("action")] == ["android.intent.action.SEND"], "Share action")
    require([i.attrib for i in receiver.iter("data")] == [{ANDROID + "mimeType": "text/plain"}], "Share data")
    require(nodes["MeeSaveService"].get(ANDROID+"foregroundServiceType") == "dataSync", "Service type")
    icons = [x for x in manifest.iter("activity-alias") if x.get(ANDROID+"name","").startswith("com.newtube.mobile.icon.")]
    require(len(icons) == 37 and len(set(x.get(ANDROID+"name") for x in icons)) == 37, "Review icon registry")
    enabled = [x.get(ANDROID+"name") for x in icons if x.get(ANDROID+"enabled","true") == "true"]
    require(enabled == ["com.newtube.mobile.icon.Default"], "Expected a single original launcher icon")


def policy():
    core = "\n".join(f.read_text() for f in (SRC / "meesave").glob("*.java"))
    for pattern in [r"\bLog\.", r"\.hostnameVerifier\(", r"\.sslSocketFactory\(",
                    r"\.followRedirects\(true\)", r"(?i)http://", r"(?i)https://(?:api\.)?cobalt\.tools",
                    r"BEGIN [A-Z ]*PRIVATE KEY", r"\bWebView\b"]:
        require(not re.search(pattern,core), "Review network or logging regression " + pattern)
    for token in [".followRedirects(false)", ".followSslRedirects(false)", "publicOnly(Dns.SYSTEM.lookup",
                  "FLAG_IMMUTABLE", "AndroidKeyStore", "FLAG_SECURE", "IS_PENDING"]:
        require(token in core, "Review missing safeguard " + token)
    for bom in (HERE / "evidence/android.cdx.json", HERE / "backend/backend.cdx.json"):
        info = json.loads(bom.read_text())
        require(info["bomFormat"] == "CycloneDX" and info["components"], "Incomplete inventory")
        keys = [x["bom-ref"] for x in info["components"] if "bom-ref" in x]
        require(all(x.get("name") for x in info["components"]), "Missing component name")
        require(len(keys) == len(set(keys)), "Duplicate inventory reference")
        print(bom.name, len(info["components"]), "components")
    compose = (HERE / "backend/compose.yaml").read_text()
    images = re.findall(r"^\s*image:\s*(\S+)", compose, re.M)
    require(len(images) == 2 and all(re.search(r"@sha256:[a-f0-9]{64}$", image) for image in images), "Review images")
    require("internal: true" in compose, "Isolated network required")
    source = json.loads((HERE / "backend/registry.json").read_text())
    matrix = (HERE / "COBALT_FEATURE_PARITY.md").read_text()
    require(source["revision"] in matrix, "Update source audit")
    for key, service in source["services"].items():
        require(service["name"].lower() in matrix.lower() or key.lower() in matrix.lower(), "Unmapped service " + key)
    print(len(source["services"]), "registered services accounted for")


if __name__ == "__main__":
    components()
    policy()
    print("Manifest, inventory, provenance and source guards passed")
