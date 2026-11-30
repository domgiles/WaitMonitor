#!/usr/bin/env python3
"""Generate and compile bindings in isolation before verifying or replacing sources."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

parser = argparse.ArgumentParser()
parser.add_argument("mode", choices=["generate", "verify"])
parser.add_argument("--schema", required=True, type=Path)
parser.add_argument("--sources", required=True, type=Path)
parser.add_argument("--tools", required=True, type=Path)
parser.add_argument("--java-home", required=True, type=Path)
args = parser.parse_args()
if not (args.tools / "jaxb-xjc.jar").is_file():
    parser.error("XJC tools are missing. Run ./ant/bin/ant download-jaxb first.")
if args.java_home.name == "jre" and not (args.java_home / "bin/javac").is_file():
    args.java_home = args.java_home.parent
java = args.java_home / "bin" / ("java.exe" if os.name == "nt" else "java")
javac = args.java_home / "bin" / ("javac.exe" if os.name == "nt" else "javac")
if not java.is_file() or not javac.is_file():
    parser.error("A full JDK is required for schema generation and compilation.")
args.sources.parent.mkdir(parents=True, exist_ok=True)
with tempfile.TemporaryDirectory(prefix=".jaxb-stage-", dir=args.sources.parent) as directory:
    stage = Path(directory)
    generated, classes = stage / "generated", stage / "classes"
    generated.mkdir()
    classes.mkdir()
    tools = str(args.tools.resolve() / "*")
    subprocess.run([str(java), "-cp", tools, "com.sun.tools.xjc.Driver", "-no-header", "-encoding", "UTF-8",
                    "-d", str(generated), "-p", "com.dom.waitmonitor.jaxb", str(args.schema.resolve())], check=True, timeout=60)
    package = generated / "com/dom/waitmonitor/jaxb"
    files = sorted(package.glob("*.java"))
    if not files:
        raise SystemExit("XJC produced no source files; checked-in sources were not changed.")
    for file in files:
        text = file.read_text(encoding="utf-8")
        with file.open("w", encoding="utf-8", newline="\n") as output:
            output.write(text)
    subprocess.run([str(javac), "-encoding", "UTF-8", "-cp", tools, "-d", str(classes)]
                   + [str(file) for file in files], check=True, timeout=60)
    if args.mode == "verify":
        expected = {file.name: file.read_text(encoding="utf-8") for file in files}
        actual = {file.name: file.read_text(encoding="utf-8") for file in args.sources.glob("*.java")}
        if expected != actual:
            changed = sorted(name for name in expected.keys() | actual.keys() if expected.get(name) != actual.get(name))
            raise SystemExit("JAXB sources differ: " + ", ".join(changed) + ". Run generate-jaxb and review the changes.")
        print("JAXB sources match the schema and pinned XJC output.")
    else:
        # Directory moves stay on the source filesystem. Restore the old package if promotion fails.
        backup = stage / "previous"
        existed = args.sources.exists()
        if existed:
            args.sources.rename(backup)
        try:
            package.rename(args.sources)
        except BaseException:
            if existed:
                backup.rename(args.sources)
            raise
        print("Generated JAXB sources replaced after successful generation and compilation.")
