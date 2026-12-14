"""Sign and verify portable MPP releases in Morphe Patcher's MorpheSig1 format."""
import argparse
from base64 import b64decode, b64encode
from hashlib import sha256
from io import BytesIO
import json
import os
from pathlib import Path
import re
import stat
from urllib.parse import urlsplit
from zipfile import BadZipFile, ZipFile

from cryptography.exceptions import InvalidSignature
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey, Ed25519PublicKey

MAGIC = b"MorpheSig1"
# Standard Base64 of the raw 32-byte public key and 64-byte signature, separated by spaces.
COMMENT_SIZE = len(MAGIC) + 1 + 44 + 1 + 88
ROOT = Path(__file__).resolve().parents[2]


def fingerprint(public):
    return sha256(public).digest()[:8].hex(" ", 2)


def key_file(path, generate=False):
    """Use a private directory outside the source and reject links and shared files."""
    path = path.absolute()
    parent = path.parent.resolve()
    if parent.is_relative_to(ROOT) or any((p / ".git").exists() for p in (parent, *parent.parents)):
        raise ValueError("Keep the signing key outside Git and source directories")
    parent.mkdir(parents=True, mode=0o700, exist_ok=True)
    if parent.stat().st_uid != os.getuid() or parent.stat().st_mode & 0o077:
        raise ValueError("Use a private signing directory (mode 0700)")
    if generate:
        key = Ed25519PrivateKey.generate()
        fd = os.open(path, os.O_CREAT | os.O_EXCL | os.O_WRONLY, 0o600)
        with os.fdopen(fd, "wb") as stream:
            stream.write(b64encode(key.private_bytes_raw()) + b"\n")
        return key
    with os.fdopen(os.open(path, os.O_RDONLY | os.O_NOFOLLOW | os.O_NONBLOCK), "rb") as stream:
        attrs = os.fstat(stream.fileno())
        if (not stat.S_ISREG(attrs.st_mode) or attrs.st_uid != os.getuid()
                or attrs.st_mode & 0o077 or attrs.st_nlink != 1 or attrs.st_size > 128):
            raise ValueError("Expected a private signing key file (mode 0600)")
        return Ed25519PrivateKey.from_private_bytes(b64decode(stream.read().strip(), validate=True))


def check_bundle(data, manifest):
    with ZipFile(BytesIO(data)) as archive:
        if len(set(archive.namelist())) != len(archive.namelist()) or archive.testzip() is not None:
            raise ValueError("Invalid bundle archive")
        if "classes.dex" not in archive.namelist() or "META-INF/MANIFEST.MF" not in archive.namelist():
            raise ValueError("Expected an Android patch bundle")
        versions = re.findall(rb"^Version: ([^\r\n]+)", archive.read("META-INF/MANIFEST.MF"), re.M)
        if versions != [manifest["version"].encode()]:
            raise ValueError("Manifest and bundle versions differ")


def sign(data, manifest, key):
    # The unsigned ZIP ends in a 22-byte end-of-central-directory record with no comment.
    if data[-22:-18] != b"PK\x05\x06" or data[-2:] != b"\0\0":
        raise ValueError("Expected a complete unsigned ZIP with no comment")
    check_bundle(data, manifest)
    public = b64encode(key.public_key().public_bytes_raw())
    if manifest.get("public_key") not in (None, public.decode()):
        raise ValueError("Signing key differs from the source key")
    signature = key.sign(MAGIC + sha256(data).digest())
    comment = b" ".join((MAGIC, public, b64encode(signature)))
    signed = data[:-2] + len(comment).to_bytes(2, "little") + comment
    metadata = dict(manifest, public_key=public.decode())
    metadata.pop("signature_download_url", None)
    verify(signed, metadata)
    return signed, metadata


def verify(data, manifest):
    """Reject missing, truncated, malformed or differently signed artifacts."""
    offset = len(data) - COMMENT_SIZE
    if (offset < 22 or data[offset-22:offset-18] != b"PK\x05\x06"
            or data[offset-2:offset] != COMMENT_SIZE.to_bytes(2, "little")):
        raise ValueError("Expected an intact MorpheSig1 bundle")
    magic, public, signature = data[offset:].split(b" ")
    if magic != MAGIC or public.decode("ascii") != manifest.get("public_key"):
        raise ValueError("Bundle signer differs from the source key")
    raw = b64decode(public, validate=True)
    sig = b64decode(signature, validate=True)
    if b64encode(raw) != public or b64encode(sig) != signature:
        raise ValueError("Invalid Base64 encoding")
    digest = sha256(memoryview(data)[:offset-2])
    digest.update(b"\0\0")
    try:
        Ed25519PublicKey.from_public_bytes(raw).verify(sig, MAGIC + digest.digest())
    except InvalidSignature:
        raise ValueError("Invalid MPP signature") from None
    check_bundle(data, manifest)
    return fingerprint(raw)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    modes = parser.add_subparsers(dest="action", required=True)
    modes.add_parser("keygen").add_argument("key", type=Path)
    for action in ("sign", "verify"):
        command = modes.add_parser(action)
        command.add_argument("bundle", type=Path)
        command.add_argument("--manifest", type=Path, required=True, help="Source JSON")
        command.add_argument("--pin", type=Path, help="Previously trusted JSON with public_key")
        if action == "sign":
            command.add_argument("--key", type=Path, required=True)
            command.add_argument("--out", type=Path, required=True, help="New or empty output directory")
    args = parser.parse_args()
    if args.action == "keygen":
        key = key_file(args.key, generate=True)
        print("Created signer", fingerprint(key.public_key().public_bytes_raw()))
        return

    manifest = json.loads(args.manifest.read_text())
    url = urlsplit(manifest["download_url"])
    if (url.scheme != "https" or not url.hostname or not url.path.endswith(f"/patches-{manifest['version']}.mpp")
            or not re.fullmatch(r"[a-zA-Z0-9._-]+", manifest["version"])):
        raise ValueError("Expected an HTTPS download URL for this release")
    if args.pin:
        pinned = json.loads(args.pin.read_text())["public_key"]
        if not pinned or manifest.get("public_key", pinned) != pinned:
            raise ValueError("Source key differs from the previous release")
        manifest["public_key"] = pinned

    data = args.bundle.read_bytes()
    if args.action == "verify":
        print("Verified signer", verify(data, manifest))
        return
    signed, metadata = sign(data, manifest, key_file(args.key))
    args.out.mkdir(parents=True, exist_ok=True)
    if any(args.out.iterdir()):
        raise ValueError("Use a new or empty output directory")
    name = f"patches-{manifest['version']}.mpp"
    with (args.out / name).open("xb") as stream:
        stream.write(signed)
    with (args.out / "SHA256SUMS").open("x") as stream:
        stream.write(f"{sha256(signed).hexdigest()}  {name}\n")
    with (args.out / "patches-bundle.json").open("x") as stream:
        stream.write(json.dumps(metadata, ensure_ascii=False, indent=2) + "\n")
    print("Signed and verified", name, "with signer", fingerprint(b64decode(metadata["public_key"])))


if __name__ == "__main__":
    try:
        main()
    except (OSError, KeyError, TypeError, ValueError, BadZipFile) as error:
        raise SystemExit(f"Signing tool error: {error}") from None
