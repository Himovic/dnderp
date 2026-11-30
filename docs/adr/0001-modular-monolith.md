# ADR 0001 — Monolithe modulaire Spring Modulith, un module Maven par domaine

- Statut : accepté (phase 0)

## Contexte
Le cahier des charges impose Java 21 / Spring Boot 3 / Spring Modulith, un module par domaine et
l'interdiction d'accéder aux tables d'un autre module. Plus de 30 domaines sont prévus.

## Décision
- Un module Maven par domaine (`backend/<module>`), package racine `dz.dnd.erp.<module>`.
  Spring Modulith détecte chaque package de premier niveau comme module applicatif.
- `platform` est le noyau partagé (`sharedModules = "platform"`), exposant uniquement les named
  interfaces `api` et `persistence`. Le reste (`..internal..`) est privé.
- Les modules d'un domaine sont créés **dans la phase qui les livre** (pas de modules vides).
- Communication inter-modules : API Java publiée ou événements de domaine via le registre de
  publication d'événements Spring Modulith (outbox transactionnelle), relayés vers RabbitMQ pour
  les interfaces externes (phase 11).
- `ModularityTest` (Modulith `verify()`) et `ArchitectureRulesTest` (ArchUnit) bloquent la CI.

## Conséquences
Déploiement unique et transactions locales simples ; extraction ultérieure d'un module en service
reste possible car les frontières sont vérifiées.
