#!/usr/bin/env python3
"""Package only deployed runtime files and public documentation, never local config."""
import argparse
from datetime import datetime, timezone
from pathlib import Path
import json
import zipfile

ROOT = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--distribution', type=Path, required=True)
parser.add_argument('--output', type=Path, required=True)
parser.add_argument('--date', default=datetime.now(timezone.utc).strftime('%d%m%Y'))
parser.add_argument('--commit', required=True)
args = parser.parse_args()
datetime.strptime(args.date, '%d%m%Y')
files = [(args.distribution / 'bin' / name, Path('bin') / name)
         for name in ('dbtimemonitor', 'dbtimemonitor.bat', 'databases.example.xml')]
files += [(path, Path('lib') / path.name) for path in sorted((args.distribution / 'lib').glob('*.jar'))]
files += [(args.distribution / 'README.md', Path('README.md'))]
files += [(path, path.relative_to(ROOT)) for path in sorted((ROOT / 'docs/images').glob('*.png'))]
files += [(path, path.relative_to(ROOT)) for pattern in ('*.md', 'images/*.png')
          for path in sorted((ROOT / 'docs/guide').glob(pattern))]
if not (args.distribution / 'lib/waitmonitor.jar').is_file():
    raise SystemExit('Missing deployed waitmonitor.jar; run ant deploy first')
for source, _ in files:
    if source.is_symlink() or not source.is_file():
        raise SystemExit(f'Missing or symlinked package input: {source}')
args.output.mkdir(parents=True, exist_ok=True)
archive = args.output / f'dbtimemonitor{args.date}.zip'
with zipfile.ZipFile(archive, 'w', compression=zipfile.ZIP_DEFLATED) as output:
    for source, destination in files:
        output.write(source, Path('dbtimemonitor') / destination)
    output.writestr('dbtimemonitor/BUILD-INFO.json', json.dumps({
        'commit': args.commit,
        'built_at_utc': datetime.now(timezone.utc).isoformat(), 'java_release': 17,
    }, indent=2) + '\n')
print(archive)
