import unittest

import version


class VersionTest(unittest.TestCase):
    def next(self, previous, *messages):
        return version.bump(previous, [change for change in map(version.parse, messages) if change])

    def test_starts_at_the_first_version(self):
        self.assertEqual((0, 1, 0), self.next(None, "fix: a"))

    def test_ignores_commits_that_do_not_change_the_product(self):
        self.assertIsNone(self.next((0, 1, 0), "test: a", "chore(ci): b", "docs: c", "Merge branch 'main'"))
        self.assertIsNone(self.next(None, "build: a"))

    def test_raises_the_patch_for_fixes(self):
        self.assertEqual((0, 1, 1), self.next((0, 1, 0), "fix(link): a", "perf: b", "test: c"))

    def test_raises_the_minor_version_for_features(self):
        self.assertEqual((0, 2, 0), self.next((0, 1, 4), "fix: a", "feat(lower): b"))

    def test_stays_below_one_for_breaking_changes(self):
        self.assertEqual((0, 2, 0), self.next((0, 1, 4), "fix!: a"))
        self.assertEqual((2, 0, 0), self.next((1, 1, 4), "fix: a\n\nBREAKING CHANGE: b"))

    def test_marks_snapshots(self):
        self.assertEqual("0.2.0-SNAPSHOT", version.label((0, 2, 0), True))
        self.assertEqual("0.2.0", version.label((0, 2, 0), False))

    def test_groups_the_notes(self):
        changes = [version.parse(message) for message in ("feat(gc): a", "fix: b")]
        self.assertEqual("## Features\n\n- **gc:** a\n\n## Fixes\n\n- b\n", version.notes((0, 1, 0), changes))


unittest.main()
