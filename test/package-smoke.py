#!/usr/bin/env python3
"""Build and exercise the release in temporary directories, without Oracle or a GUI."""
from pathlib import Path
import os
import re
import argparse
import subprocess
import tempfile
import zipfile
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser()
parser.add_argument("--libs", type=Path, default=ROOT / "lib")
parser.add_argument("--ant", default=str(ROOT / "ant/bin/ant"))
options = parser.parse_args()


def run(arguments, cwd):
    result = subprocess.run(arguments, cwd=cwd, text=True, stdout=subprocess.PIPE,
                            stderr=subprocess.STDOUT, timeout=120)
    if result.returncode:
        raise RuntimeError(result.stdout)
    return result.stdout


with tempfile.TemporaryDirectory(prefix="waitmonitor-package-") as workspace:
    work = Path(workspace)
    classes, jars, distribution = work / "classes", work / "jar", work / "distribution with spaces"
    classes.mkdir()
    jars.mkdir()
    (distribution / "lib").mkdir(parents=True)
    (distribution / "lib/left-over.jar").write_bytes(b"from an older deployment")
    run([options.ant, "deploy", f"-Doutput.dir={classes}",
         f"-Djar.dir={jars}", f"-Ddistribution={distribution}", f"-Dlibs={options.libs.resolve()}",
         f"-Dbuild.number.file={work / 'build.properties'}"], ROOT)
    jar = jars / "waitmonitor.jar"
    with zipfile.ZipFile(jar) as archive:
        manifest = archive.read("META-INF/MANIFEST.MF").decode().replace("\r\n ", "")
        assert "Main-Class: com.dom.waitmonitor.WaitMonitorMain" in manifest
        classpath = next(line.split(": ", 1)[1] for line in manifest.splitlines() if line.startswith("Class-Path: "))
        assert "ojdbc8.jar" in classpath.split() and "jaxb-runtime.jar" not in classpath
        assert "Multi-Release: true" in manifest
        for dependency in classpath.split():
            assert (jars / dependency).is_file(), dependency
        names = archive.namelist()
        assert len(names) == len(set(names)), "Duplicate entries in waitmonitor.jar"
        assert not any(name.startswith("oracle/") for name in names), "Oracle libraries must remain separate JARs"
        for bundled in ("com/formdev/flatlaf/FlatLaf.class", "org/apache/commons/cli/Options.class",
                        "META-INF/services/javax.xml.bind.JAXBContext",
                        "META-INF/services/dev.tamboui.terminal.BackendProvider",
                        "META-INF/licences/commons-codec/META-INF/NOTICE.txt"):
            assert bundled in names, bundled
        schema = ET.fromstring(archive.read("schema/WaitMonitor.xsd"))
        ns = {"x": "http://www.w3.org/2001/XMLSchema"}
        display_name = schema.find(".//x:element[@name='DisplayName']", ns)
        assert display_name is not None and display_name.get("minOccurs", "1") == "1"
    deployed = {path.name for path in (distribution / "lib").glob("*.jar")}
    assert deployed == {"waitmonitor.jar", *classpath.split()}, deployed
    readme = (distribution / "README.md").read_text(encoding="utf-8")
    links = [link.split("#")[0] for link in re.findall(r"\]\(([^)]+)\)", readme) if not link.startswith("https://")]
    assert links and all((distribution / link).is_file() for link in links), links
    for library in options.libs.glob("*.jar"):
        if library.name in deployed:
            continue
        # Anything not deployed beside the application has to be inside it.
        with zipfile.ZipFile(library) as archive:
            missing = {name for name in archive.namelist() if name.endswith(".class")} - set(names)
        assert not missing, (library.name, sorted(missing)[:3])
    for candidate in [jar, distribution / "lib/waitmonitor.jar"]:
        output = run(["java", "-Djava.awt.headless=true", "-jar", str(candidate), "-h"], work)
        assert "usage: parameters:" in output
    terminal = subprocess.run(["java", "-Djava.awt.headless=true", "-jar", str(jar), "--terminal"],
                              cwd=work, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=10)
    assert terminal.returncode != 0 and "interactive terminal" in terminal.stdout
    assert "HeadlessException" not in terminal.stdout
    # Check JVM dependency/service loading using only the release JAR's manifest classpath.
    probe = work / "PackageProbe.java"
    probe.write_text('''public class PackageProbe {
        public static void main(String[] args) throws Exception {
            com.dom.waitmonitor.jaxb.WaitMonitor config = new com.dom.waitmonitor.WaitMonitorFactory().getCPUMonitorFactory(new java.io.File(args[0]));
            if (!"Example Database".equals(config.getMonitoredDatabase().get(0).getDisplayName())) throw new AssertionError();
            Class.forName("oracle.jdbc.OracleConnection");
            Class.forName("com.dom.util.OracleUtilities");
            Class.forName("com.jgoodies.forms.layout.FormLayout");
            javax.xml.bind.JAXBContext.newInstance(com.dom.waitmonitor.jaxb.WaitMonitor.class);
            String old = "enc(" + com.dom.waitmonitor.WaitMonitorFactory.encrypt("dummy") + ")";
            if (!"dummy".equals(com.dom.waitmonitor.WaitMonitorFactory.decryptPassword(old))) throw new AssertionError();
        }
    }''')
    run(["javac", "-cp", str(jar), str(probe)], work)
    import shutil
    configuration = work / "databases.xml"
    shutil.copyfile(distribution / "bin/databases.example.xml", configuration)
    run(["java", "-cp", str(jar) + os.pathsep + str(work), "PackageProbe", str(configuration)], work)
    if os.name != "nt":
        output = run([str(distribution / "bin/dbtimemonitor"), "-u", "monitor", "-p", "dummy",
                      "-cs", "//unused/service", "-d", "My Database --not-an-option", "-h"], work)
        assert "usage: parameters:" in output
        # A driver with another name has to be picked up by the launcher.
        (distribution / "lib/ojdbc8.jar").rename(distribution / "lib/ojdbc-other.jar")
        output = run(["env", "JDK_JAVA_OPTIONS=-XshowSettings:properties", str(distribution / "bin/dbtimemonitor"), "-h"], work)
        assert "ojdbc-other.jar" in output and "usage: parameters:" in output
        run(["java", "-cp", str(distribution / "lib/*") + os.pathsep + str(work), "PackageProbe", str(configuration)], work)
    print("PASS: package manifest, bundled and separate libraries, driver swap, resources, legacy passwords, help and launcher argument quoting")
