"""Verify archive layout and exclusion of private/runtime files."""
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
import zipfile

ROOT = Path(__file__).resolve().parents[1]


class DistributionTests(unittest.TestCase):
    def test_archive_contains_runtime_and_docs_but_not_local_data(self):
        with tempfile.TemporaryDirectory() as temporary:
            work = Path(temporary)
            distribution = work / 'runtime'
            (distribution / 'bin').mkdir(parents=True)
            (distribution / 'lib').mkdir()
            for name in ('dbtimemonitor', 'dbtimemonitor.bat', 'databases.example.xml', 'databases.xml', 'waits-private.csv', 'private.log'):
                (distribution / 'bin' / name).write_text('test')
            (distribution / 'lib/waitmonitor.jar').write_bytes(b'test jar')
            (distribution / 'README.md').write_text('readme for users')
            launcher = distribution / 'bin/dbtimemonitor'
            launcher.chmod(0o755)
            subprocess.run([sys.executable, str(ROOT / 'build-support/package-distribution.py'),
                            '--distribution', str(distribution), '--output', str(work / 'out'),
                            '--date', '01122026', '--commit', 'test-commit'], check=True, capture_output=True)
            with zipfile.ZipFile(work / 'out/dbtimemonitor01122026.zip') as archive:
                names = set(archive.namelist())
                self.assertIn('dbtimemonitor/bin/databases.example.xml', names)
                self.assertEqual(b'readme for users', archive.read('dbtimemonitor/README.md'))
                self.assertIn('dbtimemonitor/docs/images/terminal-overview.png', names)
                for path in (ROOT / 'docs/guide').rglob('*'):
                    if path.suffix in ('.md', '.png'):
                        self.assertIn(f'dbtimemonitor/{path.relative_to(ROOT).as_posix()}', names)
                self.assertIn('dbtimemonitor/lib/waitmonitor.jar', names)
                self.assertIn('dbtimemonitor/BUILD-INFO.json', names)
                self.assertTrue(all(name.startswith('dbtimemonitor/') for name in names))
                self.assertFalse(any(name.endswith(('databases.xml', '.csv', '.log')) for name in names))
                self.assertTrue(archive.getinfo('dbtimemonitor/bin/dbtimemonitor').external_attr >> 16 & 0o111)


if __name__ == '__main__':
    unittest.main()
