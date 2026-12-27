import unittest
from beta_boundary import ROOT, check_classes, signature_only


class Boundary(unittest.TestCase):
    def test_signature_only(self):
        for value in ("signature", "2", "0x00000002"):
            self.assertTrue(signature_only(value))
        for value in (None, "0", "1", "3", "normal", "0x12", "signature|privileged"):
            self.assertFalse(signature_only(value))

    def test_definitions(self):
        required = [ROOT + name + ";" for name in (
            "MainActivity", "space/Variant", "space/OwnedSession", "ui/screens/WorkEntryKt")]
        self.assertEqual(len(check_classes(required)), 4)
        for extra in ["Ldev/modkit/practice/Practice;", "Lorg/jf/dexlib2/DexFile;",
                      "Lcom/android/apksig/ApkSigner;", ROOT + "runtime/Probe;",
                      ROOT + "patch/Lab;", ROOT + "ui/screens/DeveloperProfilesScreenKt;",
                      ROOT + "space/SpaceCatalog;", ROOT + "Unused;"]:
            with self.subTest(extra=extra), self.assertRaises(ValueError):
                check_classes(required + [extra])
        with self.assertRaises(ValueError):
            check_classes(required[1:])


if __name__ == "__main__":
    unittest.main()
