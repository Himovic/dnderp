#!/usr/bin/env python3
"""Generate the reference annexes of the manual (docs/manuel/annexes/*.md).

Sources:
  * a running DEV database (docker compose service `postgres`, or `--psql "psql <url>"`): roles, permissions,
    segregation-of-duties rules, control rules (PCI), parameters, posting schemes, KPIs, dashboards, tables;
  * the code: business error messages (i18n/*_messages_fr.properties) and the OpenAPI description
    (docs/api/dd-erp-openapi.json).

Usage (from the repository root, stack started):  python3 scripts/generate_manual_annexes.py
"""
import argparse
import csv
import io
import json
import pathlib
import re
import shlex
import subprocess
from collections import defaultdict

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / "docs" / "manuel" / "annexes"
TODAY = "2026-12-07"

FRONT = """---
title: {title}
version: 1.0
owner: Chef de projet D&D
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: {today}
---
# {title}

> Annexe générée par `scripts/generate_manual_annexes.py` à partir {source}. Ne pas modifier à la main :
> relancer le script après une évolution du paramétrage par défaut.

"""

HISTORY = """
## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | {today} | D&D Data&Development | Création (documentation détaillée) |
"""


def psql_runner(cmd):
    base = shlex.split(cmd) if cmd else ["docker", "compose", "exec", "-T", "postgres", "psql", "-U", "dd_erp",
                                         "-d", "dd_erp"]

    def query(sql):
        out = subprocess.run(base + ["-q", "-c", f"COPY ({sql}) TO STDOUT WITH CSV HEADER"], cwd=ROOT, check=True,
                             capture_output=True, text=True).stdout
        return list(csv.DictReader(io.StringIO(out)))

    return query


def cell(v):
    v = "" if v is None else str(v)
    return v.replace("|", "\\|").replace("\n", " ").strip()


def table(headers, rows):
    lines = ["| " + " | ".join(headers) + " |", "|" + "---|" * len(headers)]
    lines += ["| " + " | ".join(cell(c) for c in r) + " |" for r in rows]
    return "\n".join(lines) + "\n"


def write(name, title, source, body):
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / name).write_text(FRONT.format(title=title, today=TODAY, source=source) + body
                            + HISTORY.format(today=TODAY), encoding="utf-8")
    print("wrote", OUT / name)


def roles(q):
    realm = json.loads((ROOT / "deploy/keycloak/dd-erp-realm.json").read_text(encoding="utf-8"))
    users = defaultdict(list)
    for u in realm.get("users", []):
        for r in u.get("realmRoles", []):
            users[r].append(u["username"])
    rows = q("select r.code, r.label_fr, r.label_en, r.mfa_required, r.system_role, "
             "(select count(*) from platform.permission p where exists (select 1 from platform.role_permission rp "
             "where rp.role_id = r.id and p.code like replace(rp.pattern, '*', '%'))) as perms "
             "from platform.app_role r order by r.code")
    body = ("Catalogue des rôles (Annexe G du cahier des charges et rôles ajoutés par les ADR). Un rôle marqué MFA "
            "exige un second facteur (OTP) à la connexion et l'API refuse un jeton sans second facteur.\n\n")
    body += table(["Code", "Libellé FR", "Libellé EN", "MFA", "Rôle système", "Permissions", "Comptes de démo"],
                  [(f"`{r['code']}`", r["label_fr"], r["label_en"], "oui" if r["mfa_required"] == "t" else "",
                    "oui" if r["system_role"] == "t" else "", r["perms"],
                    ", ".join(f"`{u}`" for u in users.get(r["code"], []))) for r in rows])
    write("A1-roles.md", "Annexe A1 — Rôles et comptes de démonstration", "de la base DEV et du royaume Keycloak", body)


def permissions(q):
    rows = q("select p.module, p.code, p.description, "
             "coalesce((select string_agg(distinct r.code, ', ' order by r.code) from platform.role_permission rp "
             "join platform.app_role r on r.id = rp.role_id where p.code like replace(rp.pattern, '*', '%')), '') as roles "
             "from platform.permission p order by p.module, p.code")
    by = defaultdict(list)
    for r in rows:
        by[r["module"]].append(r)
    body = ("Permissions au format `module:ressource:action`, déclarées par chaque module (`PermissionCatalog`) et "
            f"accordées aux rôles par défaut. {len(rows)} permissions au total ; les affectations se modifient dans "
            "**Administration → Rôles** (l'ERP est maître des autorisations, ADR 0007).\n\n")
    body += table(["Module", "Permissions"], [(f"`{m}`", len(v)) for m, v in sorted(by.items())]) + "\n"
    for m, v in sorted(by.items()):
        body += f"## Module `{m}`\n\n" + table(["Permission", "Description", "Rôles par défaut"],
                                               [(f"`{r['code']}`", r["description"], r["roles"]) for r in v]) + "\n"
    write("A2-permissions.md", "Annexe A2 — Permissions par module", "de la base DEV", body)


def sod(q):
    rules = q("select code, process, description, permission_a, permission_b, severity, active from platform.sod_rule "
              "order by process, code")
    execs = q("select code, process, description, active from platform.sod_execution_rule order by process, code")
    body = ("La séparation des tâches s'applique à deux niveaux :\n\n"
            "1. **Incompatibilités d'affectation** : deux permissions qui ne peuvent pas être détenues par le même "
            "utilisateur. Une incompatibilité `BLOCKING` empêche l'affectation du rôle ; `WARNING` exige une "
            "dérogation motivée et datée.\n"
            "2. **Règles d'exécution** : sur un document donné, la personne qui prépare ne peut pas valider "
            "(`SegregationOfDuties.assertDistinct`). Le refus affiche le code de la règle.\n\n")
    body += f"## Incompatibilités d'affectation ({len(rules)})\n\n"
    body += table(["Code", "Processus", "Description", "Permission A", "Permission B", "Sévérité", "Active"],
                  [(f"`{r['code']}`", r["process"], r["description"], f"`{r['permission_a']}`",
                    f"`{r['permission_b']}`", r["severity"], "oui" if r["active"] == "t" else "non") for r in rules])
    body += f"\n## Règles d'exécution ({len(execs)})\n\n"
    body += table(["Code", "Processus", "Description", "Active"],
                  [(f"`{r['code']}`", r["process"], r["description"], "oui" if r["active"] == "t" else "non")
                   for r in execs])
    write("A3-separation-des-taches.md", "Annexe A3 — Séparation des tâches", "de la base DEV", body)


def controls(q):
    rows = q("select code, mode, threshold, description from platform.control_rule where company_id is null "
             "order by code")
    prefixes = defaultdict(int)
    for r in rows:
        prefixes[r["code"].split("_")[0]] += 1
    body = ("Règles de contrôle interne (PCI) créées au démarrage par les modules (`ConfigurationCatalog`), jamais "
            "écrasées ensuite. Chaque règle a un mode : `BLOCK` (l'opération est refusée avec le code de la règle), "
            "`WARN` (l'opération passe et un avertissement est journalisé) ou `OFF`. Le seuil éventuel est comparé "
            "par `ControlRules.enforce` / `enforceMax`. Une société peut surcharger mode et seuil par l'API "
            "(`PUT /api/v1/platform/control-rules/{id}`, `POST /api/v1/platform/control-rules/{code}/company-override`, "
            "permission `platform:parameter:admin`) ou par un package de transport de configuration ; chaque changement "
            "est audité. Liste exportable depuis **Administration → Console**.\n\n")
    body += table(["Préfixe", "Règles"], sorted(prefixes.items())) + "\n"
    body += table(["Code", "Mode par défaut", "Seuil", "Description"],
                  [(f"`{r['code']}`", r["mode"], r["threshold"].rstrip("0").rstrip(".") if r["threshold"] else "",
                    r["description"]) for r in rows])
    write("A4-regles-de-controle.md", "Annexe A4 — Règles de contrôle interne (PCI)", "de la base DEV", body)


def parameters(q):
    rows = q("select param_key, value_type, param_value, valid_from, description from platform.parameter "
             "where company_id is null order by param_key")
    body = ("Paramètres par défaut (clé, type, valeur, date d'effet). Un paramètre est daté : une nouvelle valeur "
            "prend effet à sa date sans effacer l'historique. Il peut être surchargé par société par l'API "
            "(`PUT /api/v1/platform/parameters/{key}`) ou par un package de transport de configuration ; chaque "
            "changement est audité. Le code lit toujours la valeur via `Parameters`.\n\n")
    body += table(["Clé", "Type", "Valeur par défaut", "Effet", "Description"],
                  [(f"`{r['param_key']}`", r["value_type"], r["param_value"], r["valid_from"], r["description"])
                   for r in rows])
    write("A5-parametres.md", "Annexe A5 — Paramètres", "de la base DEV", body)


def postings(q):
    rows = q("select event_type, journal_code, description, rules from finance.posting_scheme where company_id is null "
             "order by event_type")
    body = ("Schémas de comptabilisation : chaque événement métier (`Ledger.post(PostingRequest)`) est traduit en "
            "écriture par un schéma paramétré — aucun compte n'est écrit en dur dans le code. Une ligne indique le "
            "sens, le montant utilisé (`net`, `vat`, `gross`, `amount`…), le compte fixe ou la variable de compte "
            "fournie par l'événement (`accountVar`), et les options (tiers, échéance, analytique).\n\n")
    out = []
    for r in rows:
        lines = []
        for l in json.loads(r["rules"] or "[]"):
            acc = l.get("account") or ("var:" + l.get("accountVar", "?"))
            opts = [k for k in ("partner", "dueDate", "analytic") if l.get(k)]
            lines.append(f"{'D' if l.get('side') == 'DEBIT' else 'C'} {acc} ({l.get('amount')}"
                         + (", " + ", ".join(opts) if opts else "") + ")")
        out.append((f"`{r['event_type']}`", r["journal_code"], r["description"], "<br>".join(lines)))
    body += table(["Événement", "Journal", "Description", "Lignes (D/C compte (montant, options))"], out)
    write("A6-schemas-comptables.md", "Annexe A6 — Schémas de comptabilisation", "de la base DEV", body)


def kpis(q):
    rows = q("select distinct on (code) code, domain, unit, higher_is_better, warn_threshold, alert_threshold, "
             "confidential, owner_role, label_fr, dimensions from bi.kpi order by code")
    dash = q("select code, label_fr, permission, position from bi.dashboard order by position")
    body = ("Indicateurs publiés par les modules (`KpiProvider`) et copiés une fois par société dans les "
            "paramètres BI, puis administrés dans **Pilotage → Paramètres** (seuils, cible, propriétaire). Les "
            "modifications de seuil sont validées par un second utilisateur.\n\n## Tableaux de bord\n\n")
    body += table(["Code", "Libellé", "Permission"], [(f"`{d['code']}`", d["label_fr"], f"`{d['permission']}`")
                                                       for d in dash])
    body += f"\n## Indicateurs ({len(rows)})\n\n"
    body += table(["Code", "Domaine", "Libellé", "Unité", "Sens", "Vigilance", "Alerte", "Dimensions",
                   "Confidentiel"],
                  [(f"`{r['code']}`", r["domain"], r["label_fr"], r["unit"],
                    "↑" if r["higher_is_better"] == "t" else "↓", r["warn_threshold"], r["alert_threshold"],
                    r["dimensions"], "oui" if r["confidential"] == "t" else "") for r in rows])
    write("A7-indicateurs.md", "Annexe A7 — Tableaux de bord et indicateurs", "de la base DEV", body)


def data_dictionary(q):
    rows = q("select c.table_schema, c.table_name, string_agg(c.column_name || ' ' || "
             "case when c.data_type = 'character varying' then 'varchar' when c.data_type like 'timestamp%' "
             "then 'timestamptz' else c.data_type end, ', ' order by c.ordinal_position) as cols "
             "from information_schema.columns c join information_schema.tables t on t.table_schema = c.table_schema "
             "and t.table_name = c.table_name and t.table_type = 'BASE TABLE' "
             "where c.table_schema not in ('pg_catalog', 'information_schema', 'public') "
             "and c.table_name <> 'flyway_schema_history' group by 1, 2 order by 1, 2")
    by = defaultdict(list)
    for r in rows:
        by[r["table_schema"]].append(r)
    body = ("Une base PostgreSQL, **un schéma par module** (ADR 0002). Chaque schéma a sa propre table d'historique "
            "Flyway (`flyway_schema_history`, omise ici). Les colonnes techniques `created_at`, `created_by`, "
            "`updated_at`, `updated_by`, `version` (verrouillage optimiste) sont présentes sur les entités "
            f"auditées. {len(rows)} tables au total.\n\n")
    body += table(["Schéma", "Tables"], [(f"`{s}`", len(v)) for s, v in sorted(by.items())]) + "\n"
    for s, v in sorted(by.items()):
        body += f"## Schéma `{s}`\n\n" + table(["Table", "Colonnes"], [(f"`{r['table_name']}`", r["cols"])
                                                                      for r in v]) + "\n"
    write("A8-dictionnaire-de-donnees.md", "Annexe A8 — Dictionnaire de données", "du catalogue PostgreSQL DEV", body)


def api():
    spec = json.loads((ROOT / "docs/api/dd-erp-openapi.json").read_text(encoding="utf-8"))
    by = defaultdict(list)
    for path, ops in spec["paths"].items():
        m = re.match(r"/api/v1/([^/]+)", path)
        module = m.group(1) if m else path.split("/")[1]
        for method, op in ops.items():
            if method in ("get", "post", "put", "patch", "delete"):
                by[module].append((method.upper(), path, op.get("summary") or op.get("operationId", "")))
    total = sum(len(v) for v in by.values())
    body = (f"{len(spec['paths'])} chemins et {total} opérations décrits en OpenAPI {spec['openapi']} "
            "(`docs/api/dd-erp-openapi.json`, servi en direct par `/v3/api-docs` et l'interface Swagger "
            "`/swagger-ui.html`). Toutes les opérations (sauf `/api/v1/platform/public/info`) exigent "
            "un jeton OIDC (audience `dd-erp-api`) ou une clé d'API (`X-Api-Key`) ; les listes sont paginées (`page`, `size`, `sort`).\n\n")
    body += table(["Module", "Opérations"], [(f"`{m}`", len(v)) for m, v in sorted(by.items())]) + "\n"
    for m, v in sorted(by.items()):
        body += f"## `{m}`\n\n" + table(["Méthode", "Chemin", "Résumé"],
                                       [(f, f"`{p}`", s) for f, p, s in sorted(v, key=lambda x: (x[1], x[0]))]) + "\n"
    write("A9-api.md", "Annexe A9 — Catalogue des API REST", "de la description OpenAPI", body)


def errors():
    rows = []
    for f in sorted(ROOT.glob("backend/*/src/main/resources/i18n/*_messages_fr.properties")):
        module = f.parent.parent.parent.parent.parent.name
        for line in f.read_text(encoding="utf-8").splitlines():
            if line.startswith("error."):
                k, _, v = line.partition("=")
                rows.append((module, k[len("error."):].strip(), v.strip()))
    by = defaultdict(list)
    for m, k, v in rows:
        by[m].append((f"`{k}`", v))
    body = ("Codes d'erreur métier renvoyés par l'API dans la propriété `code` des réponses RFC 9457 (problem details) "
            "et affichés traduits par l'application. Un code préfixé `PCI_` ou une règle de contrôle (annexe A4) "
            f"signale un contrôle interne bloquant ; `SOD_` une séparation des tâches. {len(rows)} codes.\n\n")
    for m, v in sorted(by.items()):
        body += f"## Module `{m}`\n\n" + table(["Code", "Message (FR)"], v) + "\n"
    write("A10-codes-erreur.md", "Annexe A10 — Codes d'erreur métier", "des fichiers de messages", body)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--psql", help="psql command (default: docker compose exec postgres psql)")
    a = ap.parse_args()
    q = psql_runner(a.psql)
    roles(q)
    permissions(q)
    sod(q)
    controls(q)
    parameters(q)
    postings(q)
    kpis(q)
    data_dictionary(q)
    api()
    errors()


if __name__ == "__main__":
    main()
