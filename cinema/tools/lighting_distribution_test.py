"""Negative release tests without any private material or remote writes."""
from hashlib import sha256
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

import lighting_distribution as channel
import lighting_channel as public


class Distribution(unittest.TestCase):
    def setUp(self):
        directory = TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)

    def test_reassembly(self):
        # Include all three residues mod 3, and sizes around the stream buffer.
        for size in list(range(3,70))+[1048575,1048576,1048577,3145729,3145730,9174251]:
            file = self.root/f"test-{size}.apk"
            data = bytes(n%256 for n in range(256)) * (size//256) + bytes(range(size%256))
            file.write_bytes(data)
            self.assertEqual(channel.parts(file),sha256(data).hexdigest())
            self.assertEqual(data,b"".join(Path(f"{file}.part{n}").read_bytes() for n in (1,2,3)))
            self.assertRaises(FileExistsError, channel.parts, file)

    def test_no_partial_publication(self):
        target = self.root/"ready"
        with patch("builtins.print"), patch.object(channel,"checked_apk",side_effect=[{"classes.dex":"a"},{"classes.dex":"b"}]):
            for suffix in ("","-armeabi-v7a","-x86_64"):
                (self.root/("MeeTube-Lighting-1.0.23"+suffix+".apk")).write_bytes(b"test")
            self.assertRaises(ValueError, channel.prepare,None,self.root,target,"1.0.23",True)
        self.assertFalse(target.exists())
        target.mkdir()
        self.assertRaises(ValueError, channel.prepare,None,self.root,target,"1.0.23",True)

    def test_wrong_signer_and_abi(self):
        file=self.root/"test.apk"
        file.write_bytes(b"example")
        args=(self.root,file,"arm64-v8a","1.0.23",10023)
        with patch.object(channel.subprocess,"check_output",return_value="Signer #1 certificate SHA-256 digest: bad"):
            self.assertRaisesRegex(ValueError,"signer",channel.checked_apk,*args)
        sig="Signer #1 certificate SHA-256 digest: "+channel.CERT
        info=f"package: name='{channel.PACKAGE}' versionCode='10023' versionName='1.0.23 Lighting' \nnative-code: 'x86_64'"
        with patch.object(channel.subprocess,"check_output",side_effect=[sig,info]):
            self.assertRaisesRegex(ValueError,"CPU",channel.checked_apk,*args)

    def test_large_release_requires_public_parts_and_live_asset(self):
        apk=self.root/"example.apk"
        # Use a sparse file at the binary history cutoff. The content here is mocked.
        with apk.open("wb") as out:
            out.truncate(100*1024*1024)
        digest=sha256(b"abc").hexdigest()
        args=("https://raw.example/","1.0.24-1",apk,digest)
        self.assertRaisesRegex(ValueError,"require",public.verify_artifact,*args,None)
        for i,piece in enumerate((b"a",b"b",b"c"),1):
            Path(str(apk)+".part"+str(i)).write_bytes(piece)
        def remote(url,size):
            if url.endswith(".apk"):
                self.assertIn("/releases/download/lighting-1.0.24-1/",url)
                return digest
            return sha256((self.root/url.split("/")[-1]).read_bytes()).hexdigest()
        with patch("builtins.print"), patch.object(public,"public_hash",side_effect=remote) as fetch:
            public.verify_artifact(*args,None)
            self.assertEqual(3,fetch.call_count)
            public.verify_artifact(*args,"preview")
            self.assertEqual(7,fetch.call_count)
            Path(str(apk)+".part3").write_bytes(b"d")
            self.assertRaisesRegex(ValueError,"payload",public.verify_artifact,*args,None)

    def test_rejects_malformed_versions(self):
        for version in ("../1.0.23","v1.0.23","1.0.0001","1.0.0","1.0.10000","1.0.23\n"):
            self.assertRaises(ValueError,channel.prepare,None,self.root,self.root/"target",version,False)


if __name__ == "__main__":
    unittest.main()
