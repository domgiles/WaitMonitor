#!/usr/bin/env python3
"""Check deterministic generation and failure safety against isolated source copies."""
from pathlib import Path
import argparse
import shutil
import subprocess
import tempfile

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser()
parser.add_argument("--java-home", required=True)
options = parser.parse_args()
with tempfile.TemporaryDirectory(prefix="waitmonitor-jaxb-test-") as directory:
    work = Path(directory)
    sources = work / "jaxb"
    shutil.copytree(root / "src/com/dom/waitmonitor/jaxb", sources)
    command = ["python3", str(root / "build-support/jaxb.py"), "verify", "--schema",
               str(root / "resources/schema/WaitMonitor.xsd"), "--sources", str(sources),
               "--tools", str(root / ".build/jaxb-tools"), "--java-home", options.java_home]
    subprocess.run(command, check=True, timeout=60)
    modified = sources / "WaitMonitor.java"
    modified.write_text(modified.read_text() + "\n// deliberate drift\n")
    before = {p.name: p.read_bytes() for p in sources.iterdir()}
    result = subprocess.run(command, capture_output=True, timeout=60)
    assert result.returncode != 0 and b"JAXB sources differ" in result.stderr
    invalid = work / "broken.xsd"
    invalid.write_text("<not-valid-xml")
    failed = command.copy()
    failed[2] = "generate"
    failed[failed.index("--schema") + 1] = str(invalid)
    result = subprocess.run(failed, capture_output=True, timeout=60)
    assert result.returncode != 0
    assert before == {p.name: p.read_bytes() for p in sources.iterdir()}, "Failed generation changed the original sources"
    assert not list(work.glob(".jaxb-stage-*")), "Staging files were not removed"
    print("PASS: deterministic JAXB verification, drift detection and failed-generation source preservation")
