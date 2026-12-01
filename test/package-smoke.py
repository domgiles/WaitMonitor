#!/usr/bin/env python3
"""Build and exercise the release in temporary directories, without Oracle or a GUI."""
from pathlib import Path
import os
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
    run([options.ant, "deploy", f"-Doutput.dir={classes}",
         f"-Djar.dir={jars}", f"-Ddistribution={distribution}", f"-Dlibs={options.libs.resolve()}",
         f"-Dbuild.number.file={work / 'build.properties'}"], ROOT)
    jar = jars / "waitmonitor.jar"
    with zipfile.ZipFile(jar) as archive:
        manifest = archive.read("META-INF/MANIFEST.MF").decode().replace("\r\n ", "")
        assert "Main-Class: com.dom.waitmonitor.WaitMonitorMain" in manifest
        classpath = next(line.split(": ", 1)[1] for line in manifest.splitlines() if line.startswith("Class-Path: "))
        assert "ojdbc8.jar" in classpath and "jaxb-runtime.jar" in classpath
        for dependency in classpath.split():
            assert (jars / dependency).is_file(), dependency
        assert "oracle/jdbc/OracleConnection.class" not in archive.namelist(), "Dependencies must remain separate JARs"
        schema = ET.fromstring(archive.read("schema/WaitMonitor.xsd"))
        ns = {"x": "http://www.w3.org/2001/XMLSchema"}
        display_name = schema.find(".//x:element[@name='DisplayName']", ns)
        assert display_name is not None and display_name.get("minOccurs", "1") == "1"
        assert archive.read("images/databasetimesplash.png")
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
    print("PASS: package manifest, dependencies, resources, legacy passwords, help and launcher argument quoting")
