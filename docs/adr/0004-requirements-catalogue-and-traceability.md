# ADR 0004 — Catalogue d'exigences extrait du PDF et traçabilité « partielle / complète »

- Statut : accepté (phase 0)

## Contexte
Le fichier `exigences_inalca.csv` annoncé n'a pas été fourni avec le cahier des charges V2.2.

## Décision
- `scripts/extract_requirements.py` reconstruit le CSV depuis le PDF (tables §9, Annexes E et F,
  §14) : 573 exigences (FIN/TRS/ACH/VEN/STK/PRO/QUA/MAI/RH/BI/DSI + EXT-0001..0444), 42 scénarios
  SCE et 9 démonstrations D01-D09, avec domaine, objet, aspect et priorité MoSCoW.
- Un test se relie à une exigence par `@Requirement` (Java) ou par une étiquette `[ID]` dans le
  titre (Playwright/Vitest). L'attribut `partial = true` (ou `[~ID]`) signale une couverture
  partielle.
- `scripts/traceability.py` calcule PASS / PARTIAL / FAIL / NOT_RUN / NOT_COVERED à partir des
  rapports JUnit et Playwright. Le code réponse `STD` de la matrice de conformité n'est attribué
  qu'à une exigence PASS, c'est-à-dire couverte par au moins un test complet vert.

## Conséquences
La matrice ne surévalue jamais la couverture ; l'option `--check-must` sert de porte de sortie de
la phase 12 (100 % des MUST PASS).
