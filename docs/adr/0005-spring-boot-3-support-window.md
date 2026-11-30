# ADR 0005 — Fenêtre de support de Spring Boot 3.5 / Spring Framework 6.2

- Statut : **à décider** par le comité projet (risque accepté temporairement en phase 0)

## Contexte
La stack imposée est Spring Boot 3.x. Au 30/11/2026, Spring Boot 3.5 et Spring Framework 6.2 ne
reçoivent plus de correctifs open source. Le scan Trivy de la phase 0 a relevé :
- Tomcat 10.1.55, Jackson 2.21.4, pgjdbc 42.7.11 : vulnérabilités HIGH/CRITICAL **corrigées**
  par surcharge des versions gérées (`tomcat.version` 10.1.59, `jackson-bom.version` 2.21.7,
  `postgresql.version` 42.7.12 dans `backend/pom.xml`).
- Spring Framework 6.2.19 : CVE-2026-47884 (RCE via `XsltView`) et CVE-2026-47890 (corruption de
  flux SSE avec rendu de vues), correctif uniquement en 7.0.9 (Spring Boot 4).

## Analyse
D&D ERP n'expose que des API REST JSON : aucune vue serveur, aucun `XsltView`, aucun SSE basé sur
des vues. Les deux CVE ne sont pas atteignables ; elles sont inscrites dans `.trivyignore` avec
renvoi vers cet ADR, et une règle ArchUnit pourra interdire `XsltView`.

## Options
1. Rester en Spring Boot 3.5 avec support commercial (VMware Tanzu Spring) — conforme au cahier.
2. Migrer vers Spring Boot 4 / Spring Framework 7 / Spring Modulith 2 dès la phase 1 (coût faible
   tant que le code est réduit) — écart à la stack imposée, à valider par le client.
3. Rester en 3.5 sans support (non recommandé pour une mise en production).

## Recommandation
Option 2 avant la phase 1, sous réserve d'accord du client ; sinon option 1 pour la production.
