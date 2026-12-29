"""Check public downloads against a locally verified Lighting distribution.

Run after publishing the binary tag and before making a GitHub release visible.
The optional --live check also validates the public release feed after publishing.
"""
import argparse
import hashlib
import json
from pathlib import Path
import re
import time
import urllib.request

import lighting_distribution as distribution

REPO = "harshsinghalh/meetube"


def read(url, limit, consume):
    request = urllib.request.Request(url, headers={"User-Agent":"MeeTube-MyOTT", "Accept-Encoding":"identity"})
    with urllib.request.urlopen(request,timeout=45) as response:
        if response.status != 200 or not response.geturl().startswith("https://"):
            raise ValueError("Unexpected response")
        for block in iter(lambda:response.read(1024*1024), b""):
            limit -= len(block)
            if limit < 0:
                raise ValueError("Public file exceeds limit")
            consume(block)


def public_hash(url, size):
    for attempt in range(3):
        digest = hashlib.sha256()
        try:
            read(url,size,digest.update)
            return digest.hexdigest()
        except OSError:
            if attempt == 2:
                raise
            time.sleep(2**attempt)


def verify_artifact(root, suffix, apk, digest, live):
    name = apk.name
    size = apk.stat().st_size
    # GitHub rejects large Git blobs. Larger releases use numbered parts for
    # older clients and an asset on the actual GitHub release for direct links.
    large = size >= 100*1024*1024
    split = (apk.parent/(name+".part1")).exists()
    distribution.require(not large or split, "Large builds require --parts before publication")
    if not large or live:
        url = ("https://github.com/"+REPO+"/releases/download/lighting-"+suffix+"/"+name
               if large else root+name)
        distribution.require(public_hash(url,size) == digest, "Bad file "+name)
        print("Public APK matches", name, digest, flush=True)
    if split:
        combined=hashlib.sha256()
        for index in (1,2,3):
            part=name+".part"+str(index)
            data=(apk.parent/part).read_bytes()
            distribution.require(0 < len(data) < 100*1024*1024, "Invalid part "+part)
            combined.update(data)
            distribution.require(public_hash(root+part,len(data)) == hashlib.sha256(data).hexdigest(),
                                 "Bad part "+part)
        distribution.require(combined.hexdigest()==digest, "Incorrect part order or payload")
        print("All three public parts match",name,flush=True)
    if large and not live:
        print("Verify the GitHub release asset after upload with --live",name,flush=True)


def check(folder, version, revision, live):
    distribution.require(re.fullmatch(r"1\.0\.[1-9][0-9]{0,3}", version) and
                         1 <= revision <= 9999, "Invalid version or revision")
    suffix = version+"-"+str(revision)
    tag = "lighting-apk-"+suffix
    root = "https://raw.githubusercontent.com/"+REPO+"/refs/tags/"+tag+"/"
    local = (folder/"SHA256SUMS").read_bytes()
    remote = bytearray()
    read(root+"SHA256SUMS",8192,remote.extend)
    distribution.require(local == remote, "Checksum manifest differs")
    for abi in distribution.ABIS:
        name = "MeeTube-Lighting-"+version+("" if abi == distribution.ABIS[0] else "-"+abi)+".apk"
        apk = folder/name
        digest = hashlib.sha256()
        with apk.open("rb") as f:
            for block in iter(lambda:f.read(1048576), b""):
                digest.update(block)
        lines = [line for line in local.decode("ascii").splitlines() if line.endswith("  "+name)]
        distribution.require(lines == [digest.hexdigest()+"  "+name], "Stale local manifest")
        verify_artifact(root,suffix,apk,digest.hexdigest(),live)
    if live:
        feed=bytearray()
        read("https://api.github.com/repos/"+REPO+"/releases?per_page=30",2097152,feed.extend)
        match=[r for r in json.loads(feed) if r.get("tag_name") == "lighting-"+suffix]
        distribution.require(len(match)==1 and match[0].get("draft") is False and
                             match[0].get("prerelease") == (live=="preview"), "Unexpected release channel")
        print("Public release visible on", live)


if __name__ == "__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory",type=Path)
    parser.add_argument("version")
    parser.add_argument("--revision",type=int,default=1)
    parser.add_argument("--live",choices=["preview","stable"])
    args=parser.parse_args()
    check(args.directory,args.version,args.revision,args.live)
