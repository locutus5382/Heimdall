import unittest
from scripts.check_odin_version import verify_identity

BUILD = """
    applicationId = "com.locutus5382.heimdall"
    versionCode = 36
    versionName = "0.9.16-horizon-qa"
"""
PACKAGE = "package: name='com.locutus5382.heimdall' versionCode='36' versionName='0.9.16-horizon-qa'"


class OdinVersionTests(unittest.TestCase):
    def test_exact_identity(self):
        self.assertEqual(PACKAGE, verify_identity(BUILD, PACKAGE + "\nsdkVersion:'31'"))

    def test_stale_apk(self):
        for old, new in (("36", "35"), ("0.9.16", "0.9.15"), ("heimdall", "other")):
            with self.subTest(field=old), self.assertRaises(ValueError):
                verify_identity(BUILD, PACKAGE.replace(old, new))

    def test_missing_or_duplicate_badging(self):
        for badging in ("", PACKAGE + "\n" + PACKAGE, "package: name='com.locutus5382.heimdall'"):
            with self.subTest(badging=badging), self.assertRaises(ValueError):
                verify_identity(BUILD, badging)

    def test_ambiguous_build(self):
        with self.assertRaises(ValueError):
            verify_identity(BUILD + "\nversionCode = 35", PACKAGE)
