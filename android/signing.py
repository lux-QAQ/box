"""Local age backup and recovery for an Iris PKCS#12 and password file."""
from argparse import ArgumentParser
from hashlib import sha256
from pathlib import Path
from subprocess import check_output
from tempfile import TemporaryDirectory
import base64
import json
import os


def certificate(directory):
    der = check_output([
        "keytool", "-exportcert", "-storetype", "PKCS12", "-keystore", directory / "iris.p12",
        "-storepass:file", directory / "iris.pw", "-alias", "iris",
    ])
    print("Certificate SHA-256", sha256(der).hexdigest())


def main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("mode", choices=["backup", "restore"])
    parser.add_argument("directory", type=Path)
    parser.add_argument("key", type=Path, help="Single Ed25519 public key for backup, private key for restore")
    parser.add_argument("archive", type=Path)
    args = parser.parse_args()
    os.umask(0o077)
    directory = args.directory
    names = ("iris.p12", "iris.pw")
    if args.mode == "backup":
        public = args.key.read_text().strip()
        if not public.startswith("ssh-ed25519 ") or "\n" in public:
            parser.error("Provide one SSH Ed25519 public key")
        print(check_output(["ssh-keygen", "-lf", args.key], text=True).strip())
        certificate(directory)
        data = {k: base64.b64encode((directory / k).read_bytes()).decode() for k in names}
        encrypted = check_output(["age", "-r", public], input=json.dumps(data).encode())
        with args.archive.open("xb") as out:
            out.write(encrypted)
    else:
        if directory.exists() or directory.is_symlink():
            parser.error("Restore to a new directory")
        data = json.loads(check_output(["age", "-d", "-i", args.key, args.archive]))
        with TemporaryDirectory(dir=directory.parent) as work:
            stage = Path(work) / "signing"
            stage.mkdir()
            for name in names:
                (stage / name).write_bytes(base64.b64decode(data[name], validate=True))
            certificate(stage)
            stage.rename(directory)


if __name__ == "__main__":
    main()
