#!/usr/bin/env python3
"""Generate the requirements traceability matrix.

Inputs
  docs/requirements/exigences_inalca.csv     requirement catalogue (573 requirements + SCE + D scenarios)
  backend/**/src/test/**/*.java              @Requirement("ID") / @Requirement({"ID", ...}) annotations
  frontend/src/**/*.spec.ts, e2e/tests/*.ts  "[ID]" or "[ID, ID]" tags in test titles
  backend/**/target/surefire-reports/*.xml   JUnit results (optional)
  e2e/test-results/junit.xml                 Playwright results (optional)

Outputs
  docs/traceability.md    ID -> module -> tests -> status
  docs/traceability.csv   compliance matrix export ("code réponse" = STD only when a linked test is green)

Usage: python3 scripts/traceability.py [--check-must]
  --check-must  exit 1 if a MUST requirement has no passing test (phase 12 acceptance gate).
"""
import csv
import glob
import os
import re
import sys
import xml.etree.ElementTree as ET
from collections import defaultdict

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ID_RE = r"(?:FIN|TRS|ACH|VEN|STK|PRO|QUA|MAI|RH|BI|DSI)-\d{3}|EXT-\d{4}|SCE-\d{3}|D0\d"

# Requirement domain -> backend module(s) responsible for it.
MODULES = {
    "Finance": "finance, budget, assets, tax, consolidation",
    "Trésorerie": "treasury",
    "Achats": "purchasing, importtransit, supplierportal",
    "Commercial": "sales, crm, pos, logistics, customerportal",
    "Stock": "inventory, warehouse",
    "Entrepôt": "warehouse",
    "Production": "production, planning, livestock",
    "Qualité": "quality, coldchain",
    "Maintenance": "maintenance",
    "RH": "hr, payroll, expenses",
    "BI": "bi",
    "DSI": "platform, integration",
    "Démonstration": "e2e",
}


def rel(path):
    return os.path.relpath(path, ROOT)


def load_requirements():
    with open(os.path.join(ROOT, "docs/requirements/exigences_inalca.csv"), encoding="utf-8") as f:
        return list(csv.DictReader(f))


def java_links():
    """Map requirement ID -> set of test identifiers 'Class#method' (or 'Class' for class-level)."""
    links = defaultdict(set)
    ann = re.compile(r'@Requirement\(\s*(?:value\s*=\s*)?(\{[^}]*\}|"[^"]*")\s*(?:,\s*partial\s*=\s*(true|false))?\s*\)')
    for path in glob.glob(os.path.join(ROOT, "backend/**/src/test/java/**/*.java"), recursive=True):
        src = open(path, encoding="utf-8").read()
        cls = os.path.splitext(os.path.basename(path))[0]
        pkg = re.search(r"^package\s+([\w.]+);", src, re.M)
        fqcn = f"{pkg.group(1)}.{cls}" if pkg else cls
        for m in ann.finditer(src):
            ids = re.findall(ID_RE, m.group(1))
            tail = src[m.end():m.end() + 600]
            method = re.search(r"\bvoid\s+(\w+)\s*\(", tail)
            klass = re.search(r"\bclass\s+(\w+)", tail)
            if klass and (not method or klass.start() < method.start()):
                target = fqcn
            else:
                target = f"{fqcn}#{method.group(1)}" if method else fqcn
            partial = m.group(2) == "true"
            for i in ids:
                links[i].add(("junit", target, rel(path), partial))
        # Also accept IDs written in test method names, e.g. void fin_001_balancedEntry()
        for m in re.finditer(r"void\s+(\w+)\s*\(", src):
            for i in re.findall(r"(?:FIN|TRS|ACH|VEN|STK|PRO|QUA|MAI|RH|BI|DSI)_\d{3}|EXT_\d{4}|SCE_\d{3}",
                                m.group(1).upper()):
                links[i.replace("_", "-")].add(("junit", f"{fqcn}#{m.group(1)}", rel(path), False))
    return links


def ts_links():
    links = defaultdict(set)
    files = glob.glob(os.path.join(ROOT, "e2e/tests/**/*.ts"), recursive=True) + glob.glob(
        os.path.join(ROOT, "frontend/src/**/*.spec.ts"), recursive=True)
    title = re.compile(r"\b(?:test|it)\(\s*(['\"`])(.*?)\1", re.S)
    for path in files:
        src = open(path, encoding="utf-8").read()
        kind = "playwright" if "/e2e/" in path else "vitest"
        for m in title.finditer(src):
            for tag in re.findall(r"\[([^\]]+)\]", m.group(2)):
                for part in tag.split(","):
                    part = part.strip()
                    for i in re.findall(ID_RE, part):
                        links[i].add((kind, m.group(2), rel(path), part.startswith("~")))
    return links


def junit_results():
    """Return {('junit', 'fqcn#method'): bool} and {('playwright', title): bool}."""
    results = {}
    reports = glob.glob(os.path.join(ROOT, "backend/**/target/surefire-reports/TEST-*.xml"), recursive=True)
    for path in reports:
        for case in ET.parse(path).getroot().iter("testcase"):
            ok = case.find("failure") is None and case.find("error") is None and case.find("skipped") is None
            key = f"{case.get('classname')}#{case.get('name')}"
            results[("junit", key)] = ok
            cls_key = ("junit", case.get("classname"))
            results[cls_key] = results.get(cls_key, True) and ok
    pw = os.path.join(ROOT, "e2e/test-results/junit.xml")
    if os.path.exists(pw):
        for case in ET.parse(pw).getroot().iter("testcase"):
            ok = case.find("failure") is None and case.find("error") is None and case.find("skipped") is None
            name = case.get("name", "")
            results[("playwright", name.split(" › ")[-1])] = ok
            results[("playwright", name)] = ok
    vt = os.path.join(ROOT, "frontend/test-results/junit.xml")
    if os.path.exists(vt):
        for case in ET.parse(vt).getroot().iter("testcase"):
            ok = case.find("failure") is None and case.find("error") is None
            results[("vitest", case.get("name", ""))] = ok
    return results


def status_of(tests, results):
    if not tests:
        return "NOT_COVERED"
    seen = []
    complete_green = False
    for kind, name, _, partial in tests:
        before = len(seen)
        key = (kind, name)
        if key in results:
            seen.append(results[key])
        elif kind == "playwright":
            match = [v for (k, n), v in results.items() if k == kind and n.endswith(name)]
            if match:
                seen.append(all(match))
        if not partial and len(seen) > before and seen[-1]:
            complete_green = True
    if not seen:
        return "NOT_RUN"
    if not all(seen):
        return "FAIL"
    return "PASS" if complete_green else "PARTIAL"


def main():
    reqs = load_requirements()
    links = defaultdict(set)
    for source in (java_links(), ts_links()):
        for k, v in source.items():
            links[k] |= v
    results = junit_results()

    rows = []
    for r in reqs:
        tests = sorted(links.get(r["id"], set()))
        rows.append({**r, "module": MODULES.get(r["domain"], r["domain"]), "tests": tests,
                     "status": status_of(tests, results)})

    counts = defaultdict(lambda: defaultdict(int))
    for row in rows:
        counts[row["kind"]][row["status"]] += 1
        if row["kind"] == "REQUIREMENT":
            counts["MUST" if row["priority"] == "MUST" else "OTHER"][row["status"]] += 1

    out = ["# Matrice de traçabilité des exigences", "",
           "_Fichier généré par `python3 scripts/traceability.py` — ne pas modifier à la main._", "",
           "Statuts : **PASS** (exigence couverte par au moins un test complet, tous les tests liés verts) · "
           "**PARTIAL** (tests liés verts mais couvrant une partie seulement) · **FAIL** · **NOT_RUN** "
           "(tests liés, pas de résultat local) · **NOT_COVERED** (aucun test lié).", "",
           "## Synthèse", "", "| Périmètre | PASS | PARTIAL | FAIL | NOT_RUN | NOT_COVERED | Total |",
           "| --- | ---: | ---: | ---: | ---: | ---: | ---: |"]
    for label, key in (("Exigences (toutes)", "REQUIREMENT"), ("dont MUST", "MUST"),
                       ("Scénarios SCE", "SCENARIO"), ("Démonstrations D01-D09", "DEMO")):
        c = counts[key]
        total = sum(c.values())
        out.append(f"| {label} | {c['PASS']} | {c['PARTIAL']} | {c['FAIL']} | {c['NOT_RUN']} | {c['NOT_COVERED']} | {total} |")
    out += ["", "## Détail", "", "| ID | Priorité | Domaine | Module(s) | Exigence | Tests | Statut |",
            "| --- | --- | --- | --- | --- | --- | --- |"]
    for row in rows:
        tests = "<br>".join(f"`{name.split('.')[-1] if kind == 'junit' else name}`" + (" (partiel)" if partial else "")
                            for kind, name, _, partial in row["tests"])
        text = row["requirement"].replace("|", "\\|")
        out.append(f"| {row['id']} | {row['priority']} | {row['domain']} | {row['module']} | {text} | "
                   f"{tests or '—'} | {row['status']} |")
    with open(os.path.join(ROOT, "docs/traceability.md"), "w", encoding="utf-8") as f:
        f.write("\n".join(out) + "\n")

    with open(os.path.join(ROOT, "docs/traceability.csv"), "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f)
        w.writerow(["id", "kind", "priority", "domain", "module", "requirement", "tests", "status", "code_reponse"])
        for row in rows:
            w.writerow([row["id"], row["kind"], row["priority"], row["domain"], row["module"],
                        row["requirement"], " ; ".join(n for _, n, _, _ in row["tests"]), row["status"],
                        "STD" if row["status"] == "PASS" else ""])

    must = counts["MUST"]
    print(f"requirements: {dict(counts['REQUIREMENT'])} | MUST: {dict(must)}")
    if "--check-must" in sys.argv and any(must[s] for s in ("FAIL", "PARTIAL", "NOT_RUN", "NOT_COVERED")):
        print("MUST requirements without a passing test", file=sys.stderr)
        sys.exit(1)


if __name__ == "__main__":
    main()
