"""Verify the Android Gradle Plugin resource optimization against the SDK.

Use the linked resource file and the unsigned APK before ABI packaging and signing.
The original APK remains untouched. Resource names and IDs are preserved.
"""
import argparse
from pathlib import Path
import re
import subprocess
import tempfile
import zipfile


def verify(tool, source, universal):
    with tempfile.TemporaryDirectory() as tmp:
        apk = Path(tmp)/"optimized.apk"
        mapping = Path(tmp)/"paths.txt"
        subprocess.run([tool,"optimize","--shorten-resource-paths","--resource-path-shortening-map",
                        mapping,"-o",apk,source],check=True)
        pairs = [line.split(" -> ") for line in mapping.read_text().splitlines()]
        names = dict(pairs)
        original = {b:a for a,b in pairs}
        if len(names)!=len(pairs) or len(names)!=len(original):
            raise ValueError("Ambiguous resource paths")
        with zipfile.ZipFile(source) as before, zipfile.ZipFile(apk) as after:
            old, new = before.namelist(), after.namelist()
            if not set(names).issubset(old) or len(set(old))!=len(old) or len(set(new))!=len(new):
                raise ValueError("Unexpected entries in resource map")
            if len(new)!=len(old) or set(new)!={names.get(n,n) for n in old}:
                raise ValueError("APK payload changed")
            for name in old:
                if name == "resources.arsc":
                    continue
                target=names.get(name,name)
                if before.read(name)!=after.read(target):
                    raise ValueError("Changed resource payload "+name)
                if before.getinfo(name).compress_type==0 and after.getinfo(target).compress_type!=0:
                    raise ValueError("Stored resource lost direct access "+name)
        def dump(path):
            return subprocess.check_output([tool,"dump","resources",path],text=True)
        actual=re.sub(r"\(file\) (res/\S+)",lambda match:"(file) "+original.get(match[1],match[1]),dump(apk))
        if actual!=dump(source):
            raise ValueError("Resource table differs after reversing the path map")
        with zipfile.ZipFile(universal) as final, zipfile.ZipFile(apk) as reference:
            entries = set(reference.namelist())
            if {n for n in final.namelist() if n.startswith("res/")} - entries:
                raise ValueError("Unexpected resources in the unsigned package")
            for name in sorted(entries):
                if reference.read(name)!=final.read(name):
                    raise ValueError("Gradle output differs from verified resource package: "+name)
                if reference.getinfo(name).compress_type==0 and final.getinfo(name).compress_type!=0:
                    raise ValueError("Direct access lost in final package: "+name)
        print(len(names),"paths verified against the linked resource table.")
        print(len(entries),"entries match the optimized resources in the unsigned APK byte for byte.")


if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("tool",type=Path)
    parser.add_argument("linked",type=Path)
    parser.add_argument("universal",type=Path)
    args=parser.parse_args()
    verify(args.tool,args.linked,args.universal)
