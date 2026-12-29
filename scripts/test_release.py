import unittest

from release import Build, changelog, order, resolve


class ReleaseTest(unittest.TestCase):
    alpha = Build("0.1.0-alpha.1", 2)
    main = "refs/heads/main"

    def test_ordinary_push_and_bootstrap_have_no_side_effects(self):
        self.assertFalse(resolve(self.alpha, self.alpha, self.main))
        self.assertFalse(resolve(self.alpha, None, self.main))

    def test_publication_requires_both_values(self):
        newer = Build("0.1.0-alpha.2", 3)
        self.assertTrue(resolve(newer, self.alpha, self.main))
        for invalid in (Build(newer.name, 2), Build(self.alpha.name, 3), Build("0.0.9", 4)):
            with self.assertRaises(ValueError):
                resolve(invalid, self.alpha, self.main)

    def test_tag_and_retry(self):
        self.assertTrue(resolve(self.alpha, None, "refs/tags/v0.1.0-alpha.1"))
        self.assertTrue(resolve(self.alpha, None, self.main, manual=True))
        for ref in ("refs/heads/dev", "refs/tags/v0.1.0"):
            with self.assertRaises(ValueError):
                resolve(self.alpha, None, ref)

    def test_numeric_prereleases(self):
        ordered = ["0.1.0-alpha.1", "0.1.0-alpha.10", "0.1.0-beta.1", "0.1.0-rc.1", "0.1.0", "0.1.1-alpha.1"]
        self.assertEqual(ordered, sorted(reversed(ordered), key=order))
        for invalid in ["0.1.0-alpha", "00.1.0", "0.1.0-rc.02", "1.2.3+test", "x"]:
            with self.assertRaises(ValueError):
                order(invalid)

    def test_exact_changelog_section(self):
        text = "# Changes\n## [1.2.3] - 2026-12-29\n\n- A\n- B\n\n## [1.2.2]\n- Old\n"
        self.assertEqual("- A\n- B", changelog(text, "1.2.3"))
        for invalid in (text + text, "## [1.2.3]\n", "## [1.2.30]\n- C\n"):
            with self.assertRaises(ValueError):
                changelog(invalid, "1.2.3")

    def test_read_gradle(self):
        self.assertEqual(self.alpha, Build.parse('    versionCode = 2\n    versionName = "0.1.0-alpha.1"\n'))
