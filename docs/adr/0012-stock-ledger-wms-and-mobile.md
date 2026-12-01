# ADR 0012 — Stocks, entrepôt (WMS), terminal mobile et étiquettes

- Statut : accepté (phase 4)

## Décisions
1. **Grand livre de stock.** Toute variation de stock est un mouvement immuable (`inventory.movement`,
   règles PostgreSQL interdisant UPDATE/DELETE ; correction par mouvement inverse) qui met à jour le solde
   double unité article × lot × emplacement (`stock_balance` : pièces, poids réel, quantité réservée) et le
   coût moyen pondéré (CUMP) de l'article par société (`item_cost`). La base de valorisation est le poids réel
   pour les articles à poids variable, la quantité principale sinon. Le compte de stock est celui de la
   réception (déterminé par les achats) ou le paramètre `inventory.default-stock-account`.
2. **Cohérence stock = comptabilité.** Chaque mouvement valorisé est comptabilisé dans la même transaction
   que le document source : réception (achats, `PURCHASE_RECEIPT`), rejet qualité (contre-passation des achats,
   retour au coût de réception), écarts d'inventaire, rebuts et pertes en transit (`INVENTORY_ADJUSTMENT`),
   consommation (`STOCK_CONSUMPTION`), expédition (`GOODS_ISSUE`, compte paramétré
   `warehouse.goods-issue-account`), reprise du stock initial (`INVENTORY_OPENING` contre
   `inventory.opening-counter-account`), frais d'approche (`LANDED_COST` → revalorisation du CUMP). Le
   contrôle de clôture `INV_STOCK_EQUALS_LEDGER` (SPI `ClosingCheck`) compare, par compte de stock, la valeur
   CUMP et le solde comptable (tolérance paramétrée, bloquant paramétrable). Les ventes (phase 5) ne
   recomptabilisent pas le coût des marchandises : elles consomment l'événement `WarehouseEvents.Shipped`.
3. **Écouteurs synchrones.** `inventory` écoute `GoodsReceived`, `ReceiptQualityDecided` et
   `LandedCostsAllocated` dans la transaction de l'émetteur (et non après commit) : une réception sans
   emplacement valide est refusée plutôt que de laisser un écart stock/comptabilité.
4. **Statut qualité des lots (Q2R PCI 2/3).** Le statut (`AVAILABLE`, `QUARANTINE`, `BLOCKED`, `NC`) est
   réservé à la qualité (`inventory:lot:*`), jamais à la logistique. Un lot bloqué sort de toutes les
   allocations. La libération exige deux validations qualité distinctes (`Q2R_RELEASE_DOUBLE_VALIDATION`) et
   l'agent qui a isolé le lot n'en décide pas le sort (`Q2R_ISOLATION_DECISION`). Le rebut au-delà du seuil
   `INV_SCRAP_THRESHOLD` est réservé à la Direction (`inventory:scrap:admin`).
5. **FEFO.** L'allocation se fait sur les lots disponibles hors zones quarantaine/NC et emplacements bloqués,
   par date de péremption croissante, avec une durée de vie résiduelle minimale paramétrée. Une sortie hors
   réservation d'un lot alors qu'un lot plus ancien est disponible est refusée (`INV_FEFO_OVERRIDE`) ; au
   prélèvement WMS, le lot scanné doit être le lot alloué (`WMS_WRONG_LOT`).
6. **Inventaires.** Les quantités théoriques sont figées à l'ouverture ; en comptage à l'aveugle elles sont
   masquées à qui n'a pas le droit de valider. La validation est faite par un autre utilisateur que
   l'organisateur et les compteurs (`INV_ADJUSTMENT`) et, au-delà du seuil `INV_ADJUSTMENT_VALUE`, par la
   Direction. Un inventaire tournant peut laisser des lignes non comptées (non ajustées) sauf paramètre
   `inventory.count.cycle-requires-all-lines` ; l'inventaire annuel exige toutes les lignes.
7. **Terminal mobile = PWA.** Pas d'application native : la route `/warehouse/mobile` de la PWA Angular
   (cibles tactiles larges, lecteur code-barres en émulation clavier ou caméra via l'API Barcode Detection
   quand le navigateur la propose). Les opérations (comptages, confirmations de rangement) sont mises en file
   locale avec une référence client unique et synchronisées au retour du réseau ; l'API les applique de façon
   idempotente (`client_ref`).
8. **Étiquettes GS1-128.** SSCC = chiffre d'extension + préfixe entreprise GS1 (paramètres
   `warehouse.sscc-extension`, `warehouse.gs1-company-prefix`) + séquence + clé modulo 10. Chaîne
   d'éléments : (00) SSCC, (17) péremption, (3103) poids net, (240) code article, (10) lot ; FNC1 en tête et
   après les champs variables. Sorties ZPL II (imprimantes thermiques) et PDF générés sans dépendance
   (encodeur Code 128 et écrivain PDF internes). Le GTIN (01/02) sera ajouté quand l'article portera un GTIN.
