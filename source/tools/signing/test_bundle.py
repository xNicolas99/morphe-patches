"""Use temporary keys only. Set MORPHE_VERIFY_JAR for the official Patcher interoperability test."""
from hashlib import sha256
from io import BytesIO
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from zipfile import ZipFile

import bundle

SCRIPT = Path(__file__).with_name("bundle.py")
JAR = os.getenv("MORPHE_VERIFY_JAR")
NAME = "patches-1.0.0.mpp"


class SigningTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.work = Path(temp.name)
        self.path = self.work / "private" / "signing.key"
        self.key = bundle.key_file(self.path, generate=True)
        self.source = {"version": "1.0.0", "download_url": "https://example.org/" + NAME}
        buf = BytesIO()
        with ZipFile(buf, "w") as archive:
            archive.writestr("META-INF/MANIFEST.MF", "Version: 1.0.0\r\n\r\n")
            archive.writestr("classes.dex", b"fixture")
        self.raw = buf.getvalue()
        self.signed, self.metadata = bundle.sign(self.raw, self.source, self.key)

    def test_signing(self):
        self.assertEqual(self.path.stat().st_mode & 0o777, 0o600)
        with self.assertRaises(FileExistsError):
            bundle.key_file(self.path, generate=True)
        self.assertEqual((self.signed, self.metadata), bundle.sign(self.raw, self.source, bundle.key_file(self.path)))
        with self.assertRaises(ValueError):
            bundle.sign(self.signed, self.metadata, self.key)
        with self.assertRaises(ValueError):
            bundle.sign(self.raw, self.metadata, bundle.Ed25519PrivateKey.generate())
        self.path.chmod(0o644)
        with self.assertRaises(ValueError):
            bundle.key_file(self.path)

    def test_cli_and_pin(self):
        manifest = self.work / "source.json"
        manifest.write_text(json.dumps(self.source))
        mpp = self.work / NAME
        mpp.write_bytes(self.raw)
        out = self.work / "output"
        cli = [sys.executable, "-B", SCRIPT]
        subprocess.run([*cli, "sign", "--key", self.path, "--manifest", manifest, "--out", out, mpp],
                       check=True, capture_output=True)
        self.assertEqual((out / NAME).read_bytes(), self.signed)
        self.assertEqual((out / "SHA256SUMS").read_text(), f"{sha256(self.signed).hexdigest()}  {NAME}\n")
        verify = [*cli, "verify", "--manifest", out / "patches-bundle.json", out / NAME]
        subprocess.run(verify, check=True, capture_output=True)
        manifest.write_text(json.dumps(dict(self.source, public_key="wrong")))
        error = subprocess.run([*verify, "--pin", manifest], capture_output=True)
        self.assertNotEqual(error.returncode, 0)
        self.assertIn(b"previous release", error.stderr)

    def test_reject_modified(self):
        for changed in (self.raw, self.signed[:-1], self.signed + b"x",
                        self.signed.replace(b"fixture", b"changed"), self.signed[:-4] + b"AAAA"):
            with self.assertRaises(ValueError):
                bundle.verify(changed, self.metadata)
        for metadata in (self.source, dict(self.metadata, public_key="wrong"), dict(self.metadata, version="1.0.1")):
            with self.assertRaises(ValueError):
                bundle.verify(self.signed, metadata)

    @unittest.skipUnless(JAR, "Set MORPHE_VERIFY_JAR to the Desktop 2.7.0 all-in-one JAR")
    def test_morphe_patcher(self):
        self.assertEqual(sha256(Path(JAR).read_bytes()).hexdigest(),
                         "7d6a28a58bd772f80646f6c4aa3bf5fae7836ded0702705750a5bd5d6144b583")
        source = self.work / "Check.java"
        source.write_text("""
import app.morphe.patcher.patch.PatchBundleSignature;
import java.io.File;
class Check {
    public static void main(String[] args) {
        var verifier = PatchBundleSignature.INSTANCE;
        String publicKey = verifier.verify(new File(args[0]));
        if (!args[1].equals(publicKey)) throw new AssertionError("Wrong signer");
        if (!args[2].equals(verifier.fingerprint(publicKey))) throw new AssertionError("Wrong fingerprint");
        try {
            verifier.verify(new File(args[3]));
            throw new AssertionError("Modified bundle passed verification");
        } catch (SecurityException rejected) {}
    }
}
""")
        mpp = self.work / NAME
        mpp.write_bytes(self.signed)
        changed = self.work / "changed.mpp"
        changed.write_bytes(self.signed.replace(b"fixture", b"changed"))
        subprocess.run(["java", "--class-path", JAR, source, mpp, self.metadata["public_key"],
                        bundle.verify(self.signed, self.metadata), changed], check=True)


if __name__ == "__main__":
    unittest.main()
