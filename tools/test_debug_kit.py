import os
os.environ.setdefault("ANDROID_HOME", "/unused")
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest.mock import patch

import debug_kit as kit


class KitChecks(unittest.TestCase):
    def stage(self, signer="a", reader="2"):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            with zipfile.ZipFile(root / "host.apk", "w") as z:
                z.writestr("assets/owned-work.sha256", "1\n2\n")
            for name in ("single.apk", "reader.apk"):
                (root / name).touch()
            rows = [("a", "0"), ("a", "1"), (signer, reader)]
            with patch.object(kit, "source", root), patch.object(kit, "kit", root / "kit"), \
                    patch.object(kit, "inspect", side_effect=rows):
                kit.main()

    def test_signer(self):
        with self.assertRaisesRegex(ValueError, "mixed signatures"):
            self.stage(signer="b")

    def test_pin(self):
        with self.assertRaisesRegex(ValueError, "identity mismatch"):
            self.stage(reader="3")

    def test_corruption(self):
        with tempfile.TemporaryDirectory() as tmp:
            apk = Path(tmp) / "reader.apk"
            apk.write_bytes(b"broken")
            with patch("subprocess.check_output", return_value="package: name='dev.modkit.reader' versionCode='1'"):
                with self.assertRaisesRegex(ValueError, "one signer"):
                    kit.inspect(apk, "dev.modkit.reader", 1)


if __name__ == "__main__":
    unittest.main()
