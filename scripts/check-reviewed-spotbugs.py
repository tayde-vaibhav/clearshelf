#!/usr/bin/env python3
"""Fail closed on any unreviewed or stale SpotBugs/FindSecBugs diagnostic."""
import collections
import hashlib
import json
import pathlib
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parent.parent
BACKEND = ROOT / "backend/springreactdemo"
POLICY = BACKEND / "reviewed-spotbugs-findings.json"
FIELDS = ("type", "priority", "classname", "method", "signature", "source", "start", "end")

def require(condition, message):
    if not condition:
        raise RuntimeError(message)

def verify_sources(policy):
    expected = policy["source_sha256"]
    for rel, digest in expected.items():
        p = ROOT / rel
        require(p.is_file() and not p.is_symlink() and p.resolve().is_relative_to(ROOT),
                "Missing or unsafe reviewed path: " + rel)
        require(hashlib.sha256(p.read_bytes()).hexdigest() == digest,
                "Reviewed source changed: " + rel)
    for rel in ("backend/springreactdemo/src/main/java",
                "backend/springreactdemo/src/main/resources",
                "backend/springreactdemo/src/test/java"):
        actual = {p.relative_to(ROOT).as_posix() for p in (ROOT / rel).rglob("*") if p.is_file() or p.is_symlink()}
        known = {k for k in expected if k.startswith(rel + "/")}
        require(actual == known, "Reviewed source inventory changed: " + rel)

def validate_report(report, policy):
    root = ET.fromstring(report)
    require(root.tag == "BugCollection" and root.get("version") == policy["analyzer_version"],
            "Unexpected analyzer report or version")
    errors = root.find("Errors")
    require(errors is not None and errors.get("errors") == "0" and
            errors.get("missingClasses") == "0" and len(errors) == 0,
            "Analyzer errors or missing classes")
    findings = []
    for bug in root.findall("BugInstance"):
        c, m, s = bug.find("Class"), bug.find("Method"), bug.find("SourceLine")
        require(all(x is not None for x in (c,m,s)), "Incomplete finding identity")
        findings.append((bug.attrib["type"], bug.attrib["priority"], c.attrib["classname"],
                         m.attrib["name"], m.attrib["signature"], s.attrib["sourcepath"],
                         s.attrib["start"], s.attrib["end"]))
    expected = [tuple(x[k] for k in FIELDS) for x in policy["findings"]]
    require(all(x.get("reason", "").strip() for x in policy["findings"]), "Missing review rationale")
    summary = root.find("FindBugsSummary")
    require(summary is not None and int(summary.attrib["total_bugs"]) == len(findings),
            "Report count mismatch")
    actual_counter, expected_counter = collections.Counter(findings), collections.Counter(expected)
    require(len(expected_counter) == len(expected), "Duplicate reviewed finding identity")
    require(actual_counter == expected_counter,
            f"New/unreviewed: {list((actual_counter-expected_counter).elements())}; "
            f"Missing/stale: {list((expected_counter-actual_counter).elements())}")
    return len(findings)

def validate_maven_result(rc, text, count, policy):
    require(rc == 1, f"Unexpected raw Maven exit: {rc}")
    plugin = "com.github.spotbugs:spotbugs-maven-plugin:" + policy["maven_plugin_version"]
    expected_failure = (f"[ERROR] Failed to execute goal {plugin}:check (default-cli) "
                        f"on project springreactdemo: failed with {count} bugs and 0 errors -> [Help 1]")
    errors = [line.rstrip() for line in text.splitlines() if line.startswith("[ERROR]")]
    require(errors.count(expected_failure) == 1, "Raw Maven failure does not match reviewed findings")
    require(errors.count("[ERROR] BUILD FAILURE") == 1, "Missing or duplicate Maven failure summary")
    for label, value in (("Error size is", 0), ("Total bugs:", count)):
        line = f"[INFO] {label} {value}"
        require(text.splitlines().count(line) == 1, "Missing or duplicate analyzer summary: " + label)
    diagnostic_count = 0
    for line in errors:
        if re.match(r"^\[ERROR\] (Low|Medium|High): ", line):
            diagnostic_count += 1
            continue
        require(line in (expected_failure, "[ERROR] BUILD FAILURE", "[ERROR]",
                         "[ERROR] To see the full stack trace of the errors, re-run Maven with the -e switch.",
                         "[ERROR] Re-run Maven using the -X switch to enable full debug logging.",
                         "[ERROR] For more information about the errors and possible solutions, "
                         "please read the following articles:",
                         "[ERROR] [Help 1] http://cwiki.apache.org/confluence/display/MAVEN/MojoExecutionException",
                         "[ERROR] [Help 1] https://cwiki.apache.org/confluence/display/MAVEN/MojoExecutionException"),
                "Unexpected Maven error: " + line)
    require(diagnostic_count == count, "Raw Maven diagnostic count mismatch")


def main():
    policy = json.loads(POLICY.read_text())
    require(policy["schema"] == 1, "Unknown policy schema")
    verify_sources(policy)
    report = BACKEND / "target/spotbugsXml.xml"
    report.unlink(missing_ok=True)
    command = ["bash", "./mvnw", "--batch-mode", "--no-transfer-progress",
               "-Pstatic-analysis", "clean", "compile", "spotbugs:check"]
    process = subprocess.Popen(command, cwd=BACKEND, stdout=subprocess.PIPE,
                               stderr=subprocess.STDOUT, text=True, errors="replace")
    lines = []
    for line in process.stdout:
        print(line, end="", flush=True)
        lines.append(line)
    rc = process.wait()
    text = re.sub(r"\x1b\[[0-?]*[ -/]*[@-~]", "", "".join(lines))
    require(report.is_file() and not report.is_symlink(), "Fresh raw XML report missing")
    count = validate_report(report.read_bytes(), policy)
    validate_maven_result(rc, text, count, policy)
    verify_sources(policy)
    print(f"REVIEWED STATIC ANALYSIS PASS: {count} exact reviewed findings, zero new/stale findings, zero analyzer errors.")
    print("Raw SpotBugs check remains nonzero; reviewed policy acceptance is distinct from zero raw findings.")

if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print("REVIEWED STATIC ANALYSIS BLOCKED: " + str(exc), file=sys.stderr)
        sys.exit(1)
