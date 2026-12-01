# Matrice de traçabilité des exigences

_Fichier généré par `python3 scripts/traceability.py` — ne pas modifier à la main._

Statuts : **PASS** (exigence couverte par au moins un test complet, tous les tests liés verts) · **PARTIAL** (tests liés verts mais couvrant une partie seulement) · **FAIL** · **NOT_RUN** (tests liés, pas de résultat local) · **NOT_COVERED** (aucun test lié).

## Synthèse

| Périmètre | PASS | PARTIAL | FAIL | NOT_RUN | NOT_COVERED | Total |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Exigences (toutes) | 387 | 24 | 0 | 0 | 162 | 573 |
| dont MUST | 272 | 18 | 0 | 0 | 111 | 401 |
| Scénarios SCE | 32 | 0 | 0 | 1 | 9 | 42 |
| Démonstrations D01-D09 | 5 | 1 | 0 | 2 | 1 | 9 |

## Détail

| ID | Priorité | Domaine | Module(s) | Exigence | Tests | Statut |
| --- | --- | --- | --- | --- | --- | --- |
| FIN-001 | MUST | Finance | finance, budget, assets, tax, consolidation | Le système doit gérer la comptabilité générale avec journaux, périodes et contrôles de cohérence. | `LedgerIT#manualEntryIsBalancedNumberedAndValidatedByAnotherAccountant` | PASS |
| FIN-002 | MUST | Finance | finance, budget, assets, tax, consolidation | Le système doit gérer plusieurs axes analytiques et permettre l’affectation automatique ou manuelle. | `LedgerIT#analyticIsMandatoryOnClassSixAndDistributedByKeys` | PASS |
| FIN-003 | MUST | Finance | finance, budget, assets, tax, consolidation | Le système doit gérer les comptes clients et fournisseurs avec échéanciers. | `LedgerIT#postingSchemeLetteringAgedBalanceAndReversal` | PASS |
| FIN-004 | MUST | Finance | finance, budget, assets, tax, consolidation | Le système doit permettre les lettrages et le suivi des soldes. | `LedgerIT#postingSchemeLetteringAgedBalanceAndReversal` | PASS |
| FIN-005 | MUST | Finance | finance, budget, assets, tax, consolidation | Le système doit gérer les clôtures périodiques avec contrôles et droits adaptés. | `LedgerIT#statementsBalanceAndMonthlyClosingBlocksOnDraftsThenLocksThePeriod` (partiel) | PARTIAL |
| FIN-006 | SHOULD | Finance | finance, budget, assets, tax, consolidation | Le système doit produire les états et balances nécessaires au pilotage. | `ConsolidationIT#intercompanyIsEliminatedAndBalancesAreConvertedToEuro` (partiel)<br>`ConsolidationIT#reciprocalMismatchIsReported` (partiel)<br>`LedgerIT#statementsBalanceAndMonthlyClosingBlocksOnDraftsThenLocksThePeriod` | PASS |
| FIN-007 | MUST | Finance | finance, budget, assets, tax, consolidation | Le système doit conserver l’historique des écritures et modifications. | `LedgerIT#postingSchemeLetteringAgedBalanceAndReversal` (partiel)<br>`AuditChainIT#everyEntryIsChainedAndTheChainVerifies` (partiel) | PARTIAL |
| FIN-008 | SHOULD | Finance | finance, budget, assets, tax, consolidation | Le système doit gérer les pièces justificatives associées aux opérations. | `LedgerIT#journalRequiringSupportingDocumentsAboveAThreshold`<br>`DocumentIT#attachVersionSearchAndIntegrity` (partiel)<br>`DocumentIT#documentsAreVersionedSearchableAndRetained` (partiel) | PASS |
| FIN-009 | COULD | Finance | finance, budget, assets, tax, consolidation | Le système doit permettre des workflows de validation financière. | `LedgerIT#manualEntryIsBalancedNumberedAndValidatedByAnotherAccountant` (partiel)<br>`WorkflowIT#smallAmountOnlyNeedsTheManager` (partiel)<br>`WorkflowIT#thresholdsAddTheDfcThenTheDg` (partiel) | PARTIAL |
| FIN-010 | MUST | Finance | finance, budget, assets, tax, consolidation | Le système doit gérer les imputations et contrôles budgétaires. | `BudgetIT#commitmentsAreControlledAgainstTheReferenceBudget`<br>`ProcureToPayIT#pci1ApprovalAboveDfcThresholdAndBudgetCommitmentIsBlocking` | PASS |
| FIN-011 | SHOULD | Finance | finance, budget, assets, tax, consolidation | Le système doit gérer les immobilisations et amortissements. | `AssetIT#assetIsCommissionedDepreciatedTransferredAndDisposed`<br>`DepreciationScheduleTest#decliningUsesTheCoefficientThenSwitchesToLinear` (partiel)<br>`DepreciationScheduleTest#linearIsProrataTemporisAndFullyDepreciates` (partiel) | PASS |
| FIN-012 | SHOULD | Finance | finance, budget, assets, tax, consolidation | Le système doit permettre l’analyse des écarts et des coûts. | — | NOT_COVERED |
| TRS-013 | MUST | Trésorerie | treasury | Gestion des comptes bancaires et mandats. | `PartnerIT#ribRequiresAValidKeyAndACallBackByAnotherUser` (partiel)<br>`TreasuryIT#supplierPaymentIsDoubleSignedExecutedLetteredAndReconciled`<br>`TreasuryIT#unverifiedOrRecentlyChangedRibIsRefused` | PASS |
| TRS-014 | MUST | Trésorerie | treasury | Import des relevés bancaires. | `TreasuryIT#supplierPaymentIsDoubleSignedExecutedLetteredAndReconciled` | PASS |
| TRS-015 | MUST | Trésorerie | treasury | Rapprochement bancaire. | `TreasuryIT#supplierPaymentIsDoubleSignedExecutedLetteredAndReconciled` | PASS |
| TRS-016 | SHOULD | Trésorerie | treasury | Prévisions de trésorerie. | `TreasuryIT#forecastCombinesDueDatesManualLinesAndActuals` | PASS |
| TRS-017 | MUST | Trésorerie | treasury | Suivi des règlements et échéances. | `TreasuryIT#supplierPaymentIsDoubleSignedExecutedLetteredAndReconciled`<br>`TreasuryIT#unverifiedOrRecentlyChangedRibIsRefused` | PASS |
| TRS-018 | SHOULD | Trésorerie | treasury | Workflows de paiement. | `TreasuryIT#supplierPaymentIsDoubleSignedExecutedLetteredAndReconciled`<br>`[D07] [SCE-008] [~TRS-018] invoice, double-signed payment, statement import, reconciliation and reporting` (partiel) | PASS |
| TRS-019 | MUST | Trésorerie | treasury | Traçabilité des validations bancaires. | `TreasuryIT#supplierPaymentIsDoubleSignedExecutedLetteredAndReconciled` | PASS |
| ACH-020 | SHOULD | Achats | purchasing, importtransit, supplierportal | Demandes d’achat et workflow. | `WorkflowIT#smallAmountOnlyNeedsTheManager` (partiel)<br>`WorkflowIT#thresholdsAddTheDfcThenTheDg` (partiel)<br>`ProcureToPayIT#requisitionApprovedOrderedReceivedInTwoDeliveriesInvoicedAndPosted` | PASS |
| ACH-021 | COULD | Achats | purchasing, importtransit, supplierportal | Consultations et comparatif fournisseurs. | `ProcureToPayIT#pci2ConsultationNeedsThreeQuotesAboveThresholdAndADecision` | PASS |
| ACH-022 | MUST | Achats | purchasing, importtransit, supplierportal | Commandes d’achat. | `ImportFileIT#importFileIsDomiciledDocumentedClearedAndItsLandedCostsCapitalised` (partiel)<br>`ProcureToPayIT#requisitionApprovedOrderedReceivedInTwoDeliveriesInvoicedAndPosted` | PASS |
| ACH-023 | SHOULD | Achats | purchasing, importtransit, supplierportal | Gestion des contrats et conditions. | `SupplierManagementIT#contractValidatedByAnotherUserDrivesTheOrderPriceAboveTheConsultationThreshold` | PASS |
| ACH-024 | SHOULD | Achats | purchasing, importtransit, supplierportal | Réceptions quantitatives et qualitatives. | `ImportFileIT#importFileIsDomiciledDocumentedClearedAndItsLandedCostsCapitalised` (partiel)<br>`StockLedgerIT#qualityRejectionReturnsTheGoodsAndKeepsStockEqualToTheLedger`<br>`ProcureToPayIT#qualityControlledReceiptStaysInQuarantineUntilAQualityDecision`<br>`ProcureToPayIT#requisitionApprovedOrderedReceivedInTwoDeliveriesInvoicedAndPosted` | PASS |
| ACH-025 | MUST | Achats | purchasing, importtransit, supplierportal | Gestion des reliquats. | `ProcureToPayIT#requisitionApprovedOrderedReceivedInTwoDeliveriesInvoicedAndPosted` | PASS |
| ACH-026 | MUST | Achats | purchasing, importtransit, supplierportal | Contrôle commande- réception- facture. | `ProcureToPayIT#pci5PriceDeviationAboveThresholdBlocksTheBapUntilAcceptedOrCredited`<br>`ProcureToPayIT#requisitionApprovedOrderedReceivedInTwoDeliveriesInvoicedAndPosted` | PASS |
| ACH-027 | MUST | Achats | purchasing, importtransit, supplierportal | Évaluation fournisseurs. | `SupplierManagementIT#supplierIsEvaluatedFromDeliveriesQualityAndInvoicesWithPriceHistoryAndAlerts` | PASS |
| ACH-028 | SHOULD | Achats | purchasing, importtransit, supplierportal | Historique des prix. | `SupplierManagementIT#supplierIsEvaluatedFromDeliveriesQualityAndInvoicesWithPriceHistoryAndAlerts` | PASS |
| ACH-029 | MUST | Achats | purchasing, importtransit, supplierportal | Alertes d’échéances. | `SupplierManagementIT#supplierIsEvaluatedFromDeliveriesQualityAndInvoicesWithPriceHistoryAndAlerts` | PASS |
| VEN-030 | SHOULD | Commercial | sales, crm, pos, logistics, customerportal | Commandes clients. | `CustomerPortalIT#customerOrdersThroughTheSameControlsAndSeesOnlyItsOwnDocuments` (partiel)<br>`PosIT#shopSaleIssuesFefoFromTheShopAndTheZIsValidatedByAnotherUserWithItsVariance` (partiel)<br>`OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected`<br>`[~VEN-030] [~VEN-038] the customer orders from the portal at its prices and sees only its own documents` (partiel) | PASS |
| VEN-031 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Gestion des tarifs. | `DemoSeedIT#salesDemoHasAnActivePriceListAGridARegisterAFleetAndAPortalAccount` (partiel)<br>`OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected` | PASS |
| VEN-032 | SHOULD | Commercial | sales, crm, pos, logistics, customerportal | Remises et promotions. | `DemoSeedIT#salesDemoHasAnActivePriceListAGridARegisterAFleetAndAPortalAccount` (partiel)<br>`OrderToCashIT#priceIsTheListPriceAndADiscountAboveTheGridNeedsSalesManagement` | PASS |
| VEN-033 | COULD | Commercial | sales, crm, pos, logistics, customerportal | Disponibilité et allocation stock. | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected`<br>`WarehouseIT#pickListIsAllocatedFefoPickedByScanControlledByAnotherUserAndShippedWithItsCostPosted` | PASS |
| VEN-034 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Préparation et livraison. | `LogisticsIT#tripDeliversWithProofAndAColdChainBreakBlocksClosingUntilQualityAcknowledges`<br>`OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected`<br>`WarehouseIT#pickListIsAllocatedFefoPickedByScanControlledByAnotherUserAndShippedWithItsCostPosted` | PASS |
| VEN-035 | SHOULD | Commercial | sales, crm, pos, logistics, customerportal | Facturation. | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected` | PASS |
| VEN-036 | SHOULD | Commercial | sales, crm, pos, logistics, customerportal | Avoirs. | `OrderToCashIT#creditNoteIsJustifiedValidatedByAnotherUserAndPosted` | PASS |
| VEN-037 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Encaissements. | `PosIT#shopSaleIssuesFefoFromTheShopAndTheZIsValidatedByAnotherUserWithItsVariance` (partiel)<br>`PosIT#theCashierCannotValidateTheirOwnSession` (partiel)<br>`OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected`<br>`[~VEN-037] [~STK-055] shop sale on a weighed item, closing count and Z validated by the shop manager` (partiel) | PASS |
| VEN-038 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Historique client. | `CustomerPortalIT#customerOrdersThroughTheSameControlsAndSeesOnlyItsOwnDocuments` (partiel)<br>`OrderToCashIT#agedBalanceAndDunningOfOverdueInvoices` (partiel)<br>`[~VEN-030] [~VEN-038] the customer orders from the portal at its prices and sees only its own documents` (partiel) | PARTIAL |
| VEN-039 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Blocage selon règles de crédit. | `OrderToCashIT#orderAboveTheCreditLimitIsBlockedAndOnlyCreditManagementReleasesIt` | PASS |
| VEN-040 | SHOULD | Commercial | sales, crm, pos, logistics, customerportal | Gestion des reliquats. | `OrderToCashIT#shortageCreatesABackorderAllocatedWhenStockArrives` | PASS |
| STK-050 | MUST | Stock | inventory, warehouse | Multi-sites et multi-entrepôts. | `DemoSeedIT#demoCompanyWithFourteenColdRoomsShopsItemsAndPartners` (partiel)<br>`StockLedgerIT#purchaseReceiptCreatesQuarantinedDualUnitLotReleasedByQualityAndValuedLikeTheLedger`<br>`LogisticsIT#coldStoresQuarantineAndAddressedLocations`<br>`OrganizationIT#algerianCalendarSkipsFridaySaturdayAndHolidays` (partiel) | PASS |
| STK-051 | MUST | Stock | inventory, warehouse | Gestion des emplacements. | `DemoSeedIT#demoCompanyWithFourteenColdRoomsShopsItemsAndPartners` (partiel)<br>`StockLedgerIT#purchaseReceiptCreatesQuarantinedDualUnitLotReleasedByQualityAndValuedLikeTheLedger`<br>`LogisticsIT#coldStoresQuarantineAndAddressedLocations`<br>`WarehouseIT#receivedLotGetsAPutawayTaskToACompatibleColdRoomConfirmedByScanAndALabel` | PASS |
| STK-052 | SHOULD | Stock | inventory, warehouse | Gestion des lots. | `StockLedgerIT#purchaseReceiptCreatesQuarantinedDualUnitLotReleasedByQualityAndValuedLikeTheLedger`<br>`LivestockIT#animalsArePurchasedInspectedSlaughteredIntoATraceableCarcassLotOrSoldAlive` (partiel) | PASS |
| STK-053 | MUST | Stock | inventory, warehouse | Gestion DLC/DDM. | `StockLedgerIT#purchaseReceiptCreatesQuarantinedDualUnitLotReleasedByQualityAndValuedLikeTheLedger` | PASS |
| STK-054 | SHOULD | Stock | inventory, warehouse | Traçabilité des mouvements. | `LotQualityIT#lotTraceShowsOriginMovementsAndDownstreamDocumentsAndScrapAboveThresholdIsReservedToDirection`<br>`StockLedgerIT#purchaseReceiptCreatesQuarantinedDualUnitLotReleasedByQualityAndValuedLikeTheLedger` | PASS |
| STK-055 | MUST | Stock | inventory, warehouse | Réservations. | `ColdChainIT#confirmedExcursionBlocksTheStoredLotsOpensANonConformityAndIsAcknowledgedByQuality` (partiel)<br>`StockLedgerIT#allocationFollowsFefoAndIssuingALaterLotWithoutReservationIsRefused`<br>`PosIT#shopSaleIssuesFefoFromTheShopAndTheZIsValidatedByAnotherUserWithItsVariance` (partiel)<br>`[~VEN-037] [~STK-055] shop sale on a weighed item, closing count and Z validated by the shop manager` (partiel) | PASS |
| STK-056 | SHOULD | Stock | inventory, warehouse | Transferts. | `TransferCountIT#interSiteTransferIsShippedFefoReceivedAndATransitLossIsPostedWithItsReason` | PASS |
| STK-057 | COULD | Stock | inventory, warehouse | Inventaires tournants. | `TransferCountIT#blindCycleCountIsValidatedByAnotherUserAndTheDifferenceIsPosted` | PASS |
| STK-058 | MUST | Stock | inventory, warehouse | Inventaire annuel. | `TransferCountIT#annualCountSynchronisedFromMobileIsIdempotentAndLargeDifferencesNeedTheDirection` | PASS |
| STK-059 | SHOULD | Stock | inventory, warehouse | Ajustements avec validation. | `TransferCountIT#blindCycleCountIsValidatedByAnotherUserAndTheDifferenceIsPosted`<br>`[SCE-014] [~SCE-022] [~STK-059] blind cycle count validated by the controller with the difference posted` (partiel) | PASS |
| STK-060 | SHOULD | Stock | inventory, warehouse | Valorisation des stocks. | `StockLedgerIT#openingStockImportIsPostedAndIdempotent` (partiel)<br>`StockLedgerIT#purchaseReceiptCreatesQuarantinedDualUnitLotReleasedByQualityAndValuedLikeTheLedger` (partiel) | PARTIAL |
| STK-061 | MUST | Stock | inventory, warehouse | Stocks bloqués / qualité en double unité de mesure. | `StockLedgerIT#purchaseReceiptCreatesQuarantinedDualUnitLotReleasedByQualityAndValuedLikeTheLedger`<br>`StockLedgerIT#qualityRejectionReturnsTheGoodsAndKeepsStockEqualToTheLedger`<br>`DualQuantityIT#catchWeightItemsRequireARealWeightWithinTolerance` (partiel) | PASS |
| STK-062 | MUST | Stock | inventory, warehouse | Alertes de péremption. | `LotQualityIT#lotsCloseToExpiryAreListedAndExpiredLotsAreNotAllocatable` | PASS |
| STK-063 | MUST | Stock | inventory, warehouse | Analyse des écarts. | `TransferCountIT#blindCycleCountIsValidatedByAnotherUserAndTheDifferenceIsPosted` | PASS |
| PRO-084 | SHOULD | Production | production, planning, livestock | Nomenclatures. | `DemoSeedIT#productionDemoHasAValidatedCuttingBomWithItsRoutingAndAPen` (partiel)<br>`PlanningIT#multiLevelExplosionNetsEachLevelWithItsOwnIndependentDemandAndRefusesCycles`<br>`ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| PRO-085 | MUST | Production | production, planning, livestock | Gammes. | `DemoSeedIT#productionDemoHasAValidatedCuttingBomWithItsRoutingAndAPen` (partiel)<br>`ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| PRO-086 | MUST | Production | production, planning, livestock | Ordres de fabrication. | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| PRO-087 | MUST | Production | production, planning, livestock | Planification des besoins. | `PlanningIT#mrpProposesMakeOrdersCapacityOverloadNeedsAMotivatedOverrideAndSchedulingIsFinite`<br>`PlanningIT#multiLevelExplosionNetsEachLevelWithItsOwnIndependentDemandAndRefusesCycles`<br>`[~PRO-087] forecast by sales, MRP run and validation by the planner` (partiel) | PASS |
| PRO-088 | SHOULD | Production | production, planning, livestock | Réservation matières. | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| PRO-089 | MUST | Production | production, planning, livestock | Consommations réelles. | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance`<br>`ProductionOrderIT#weightsComeFromACalibratedScaleReadingUsedOnceAndTypedWeightsCanBeRefused` (partiel) | PASS |
| PRO-090 | SHOULD | Production | production, planning, livestock | Déclarations de production. | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance`<br>`ProductionOrderIT#weightsComeFromACalibratedScaleReadingUsedOnceAndTypedWeightsCanBeRefused` (partiel) | PASS |
| PRO-091 | MUST | Production | production, planning, livestock | Rendements. | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| PRO-092 | SHOULD | Production | production, planning, livestock | Pertes et rebuts. | `LotQualityIT#lotTraceShowsOriginMovementsAndDownstreamDocumentsAndScrapAboveThresholdIsReservedToDirection`<br>`ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| PRO-093 | COULD | Production | production, planning, livestock | Traçabilité lot amont/aval. | `LivestockIT#animalsArePurchasedInspectedSlaughteredIntoATraceableCarcassLotOrSoldAlive` (partiel)<br>`ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance`<br>`[~PRO-093] [~SCE-025] tagged animals bought, inspected fit and slaughtered into a traceable carcass lot` (partiel) | PASS |
| PRO-094 | MUST | Production | production, planning, livestock | Contrôle qualité en production. | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| PRO-095 | SHOULD | Production | production, planning, livestock | Coûts de production. | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| PRO-096 | SHOULD | Production | production, planning, livestock | Stocks en cours en double unité de mesure. | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| PRO-097 | MUST | Production | production, planning, livestock | Ordres de sous- traitance si applicable. | `ProductionOrderIT#subcontractingOrderIssuesComponentsToAValidatedSupplierAndCapitalisesTheServiceInTheOutputs` | PASS |
| QUA-098 | MUST | Qualité | quality, coldchain | Plans de contrôle réception. | — | NOT_COVERED |
| QUA-099 | MUST | Qualité | quality, coldchain | Plans de contrôle production. | — | NOT_COVERED |
| QUA-100 | SHOULD | Qualité | quality, coldchain | Contrôle expédition. | — | NOT_COVERED |
| QUA-101 | MUST | Qualité | quality, coldchain | Critères par produit / lot. | `LotQualityIT#nonConformingLotIsIsolatedInTheNcZone`<br>`ProductionOrderIT#weightsComeFromACalibratedScaleReadingUsedOnceAndTypedWeightsCanBeRefused` (partiel)<br>`QualityIT#receiptInspectionFollowsThePlanWithCalibratedInstrumentsAndGatesTheRelease` | PASS |
| QUA-102 | SHOULD | Qualité | quality, coldchain | Blocage et libération des stocks. | `QualityIT#receiptInspectionFollowsThePlanWithCalibratedInstrumentsAndGatesTheRelease` | PASS |
| QUA-103 | MUST | Qualité | quality, coldchain | Gestion des non- conformités. | `QualityIT#nonConformityIsolatesTheLotItsFateIsDecidedByAnotherUserAndTheCapaIsCheckedForEffectiveness`<br>`QualityIT#scrapIsValidatedByManagementControlThenByTheDirectionAboveTheThresholdAndPosted` | PASS |
| QUA-104 | SHOULD | Qualité | quality, coldchain | Actions correctives. | `QualityIT#nonConformityIsolatesTheLotItsFateIsDecidedByAnotherUserAndTheCapaIsCheckedForEffectiveness` | PASS |
| QUA-105 | COULD | Qualité | quality, coldchain | Actions préventives. | `QualityIT#nonConformityIsolatesTheLotItsFateIsDecidedByAnotherUserAndTheCapaIsCheckedForEffectiveness` | PASS |
| QUA-106 | MUST | Qualité | quality, coldchain | Audits. | `QualityIT#auditFindingsGetCorrectiveActionsAndTheAuditClosesWithEvidenceOnly` | PASS |
| QUA-107 | SHOULD | Qualité | quality, coldchain | Traçabilité des décisions qualité. | `QualityIT#receiptInspectionFollowsThePlanWithCalibratedInstrumentsAndGatesTheRelease` | PASS |
| QUA-108 | SHOULD | Qualité | quality, coldchain | HACCP / points de contrôle selon périmètre. | `ColdChainIT#confirmedExcursionBlocksTheStoredLotsOpensANonConformityAndIsAcknowledgedByQuality` (partiel)<br>`ColdChainIT#shortExcursionClosesByItselfAndAutoBlockCanBeTurnedOffPerCompany` (partiel)<br>`QualityIT#haccpDeviationOpensANonConformityAndRecordsAreVerifiedByQuality`<br>`[~QUA-108] HACCP deviation recorded with its corrective action opens an NC; cold room reading shown live` (partiel) | PASS |
| QUA-109 | MUST | Qualité | quality, coldchain | Historique et preuves documentaires. | `QualityIT#nonConformityIsolatesTheLotItsFateIsDecidedByAnotherUserAndTheCapaIsCheckedForEffectiveness` | PASS |
| MAI-110 | MUST | Maintenance | maintenance | Référentiel des équipements. | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| MAI-111 | MUST | Maintenance | maintenance | Arborescence technique. | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| MAI-112 | SHOULD | Maintenance | maintenance | Compteurs et relevés. | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| MAI-113 | MUST | Maintenance | maintenance | Maintenance préventive. | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| MAI-114 | SHOULD | Maintenance | maintenance | Maintenance corrective. | `MaintenanceIT#correctiveRequestBecomesAWorkOrderWithContractorServicesAndFeedsMttrAndMtbf` | PASS |
| MAI-115 | MUST | Maintenance | maintenance | Ordres de travail. | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| MAI-116 | SHOULD | Maintenance | maintenance | Priorités et criticité. | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| MAI-117 | COULD | Maintenance | maintenance | Planification des techniciens. | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| MAI-118 | MUST | Maintenance | maintenance | Pièces de rechange. | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| MAI-119 | SHOULD | Maintenance | maintenance | Historique interventions. | `MaintenanceIT#correctiveRequestBecomesAWorkOrderWithContractorServicesAndFeedsMttrAndMtbf` | PASS |
| MAI-120 | SHOULD | Maintenance | maintenance | Coûts par équipement. | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| MAI-121 | MUST | Maintenance | maintenance | Indicateurs MTBF / MTTR. | `MaintenanceIT#correctiveRequestBecomesAWorkOrderWithContractorServicesAndFeedsMttrAndMtbf` | PASS |
| MAI-122 | MUST | Maintenance | maintenance | Gestion des contrats prestataires. | — | NOT_COVERED |
| MAI-123 | MUST | Maintenance | maintenance | Gestion des arrêts. | — | NOT_COVERED |
| RH-124 | SHOULD | RH | hr, payroll, expenses | Dossier salarié. | — | NOT_COVERED |
| RH-125 | MUST | RH | hr, payroll, expenses | Structure organisationnelle. | `OrganizationIT#algerianCalendarSkipsFridaySaturdayAndHolidays` (partiel) | PARTIAL |
| RH-126 | SHOULD | RH | hr, payroll, expenses | Postes et compétences. | — | NOT_COVERED |
| RH-127 | MUST | RH | hr, payroll, expenses | Congés. | — | NOT_COVERED |
| RH-128 | SHOULD | RH | hr, payroll, expenses | Absences. | — | NOT_COVERED |
| RH-129 | COULD | RH | hr, payroll, expenses | Formations. | — | NOT_COVERED |
| RH-130 | MUST | RH | hr, payroll, expenses | Suivi des habilitations. | — | NOT_COVERED |
| RH-131 | SHOULD | RH | hr, payroll, expenses | Évaluations. | — | NOT_COVERED |
| RH-132 | SHOULD | RH | hr, payroll, expenses | Carrière. | — | NOT_COVERED |
| RH-133 | MUST | RH | hr, payroll, expenses | Documents RH. | — | NOT_COVERED |
| RH-134 | MUST | RH | hr, payroll, expenses | Workflows RH. | — | NOT_COVERED |
| RH-135 | MUST | RH | hr, payroll, expenses | Reporting RH. | — | NOT_COVERED |
| RH-136 | SHOULD | RH | hr, payroll, expenses | Interfaces paie si applicable. | — | NOT_COVERED |
| BI-137 | MUST | BI | bi | Tableaux de bord direction générale. | — | NOT_COVERED |
| BI-138 | SHOULD | BI | bi | Dashboard finance. | — | NOT_COVERED |
| BI-139 | MUST | BI | bi | Dashboard commercial. | — | NOT_COVERED |
| BI-140 | SHOULD | BI | bi | Dashboard production. | — | NOT_COVERED |
| BI-141 | COULD | BI | bi | Dashboard entrepôt. | — | NOT_COVERED |
| BI-142 | MUST | BI | bi | Dashboard maintenance. | — | NOT_COVERED |
| BI-143 | SHOULD | BI | bi | Dashboard RH. | — | NOT_COVERED |
| BI-144 | SHOULD | BI | bi | Filtres et drill- down. | — | NOT_COVERED |
| BI-145 | MUST | BI | bi | Exports contrôlés. | — | NOT_COVERED |
| BI-146 | MUST | BI | bi | Alertes KPI. | — | NOT_COVERED |
| BI-147 | MUST | BI | bi | Historisation. | — | NOT_COVERED |
| BI-148 | SHOULD | BI | bi | Connecteur BI / API. | — | NOT_COVERED |
| DSI-159 | MUST | DSI | platform, integration | Administration des utilisateurs. | `KeycloakSsoIT#demoUserLogsInThroughKeycloakAndApiMapsAnnexGRole` (partiel)<br>`IamIT#expiredUsersAndAssignmentsGrantNothing`<br>`PlatformWebIT#meReturnsTokenIdentityAndRoles` (partiel) | PASS |
| DSI-160 | SHOULD | DSI | platform, integration | Gestion des rôles. | `KeycloakSsoIT#demoUserLogsInThroughKeycloakAndApiMapsAnnexGRole` (partiel)<br>`IamIT#assignmentsAreLimitedToTheirPerimeter` (partiel)<br>`IamIT#blockingConflictNeedsOverrideApprovedByAnotherSecurityAdmin`<br>`IamIT#rbacGrantsOnlyTheRolePermissions`<br>`IamIT#sodBlocksIncompatibleRoleAtAssignment`<br>`IamIT#ssoRolesInConflictAreNotImportedAtFirstLogin`<br>`KeycloakRoleConverterTest#mapsRealmAndClientRolesToAuthorities` (partiel) | PASS |
| DSI-161 | MUST | DSI | platform, integration | Journalisation. | `AuditChainIT#auditLogIsAppendOnly`<br>`AuditChainIT#everyEntryIsChainedAndTheChainVerifies`<br>`AuditChainIT#tamperingByADatabaseAdministratorIsDetected` | PASS |
| DSI-162 | SHOULD | DSI | platform, integration | Gestion des environnements DEV/TEST/PROD. | `TransportIT#signedPackageShowsADiffAndRefusesTampering` (partiel) | PARTIAL |
| DSI-163 | MUST | DSI | platform, integration | Paramétrage. | `ConfigurationIT#controlRulesBlockWarnOrPassAccordingToTheirMode`<br>`ConfigurationIT#parametersAreDatedAndCompanySpecific`<br>`[~DSI-163] Arabic switches the whole interface to right-to-left` (partiel) | PASS |
| DSI-164 | SHOULD | DSI | platform, integration | Gestion des interfaces. | — | NOT_COVERED |
| DSI-165 | COULD | DSI | platform, integration | Monitoring. | — | NOT_COVERED |
| DSI-166 | MUST | DSI | platform, integration | Exports d’administration. | — | NOT_COVERED |
| DSI-167 | SHOULD | DSI | platform, integration | Gestion des incidents. | `HelpdeskIT#ticketsFollowSlaEscalationAndStatistics` | PASS |
| DSI-168 | SHOULD | DSI | platform, integration | Documentation technique. | `ErpApplicationIT#exportsOpenApiDocument` (partiel) | PARTIAL |
| D01 | MUST | Démonstration | e2e | Procure-to-Pay — Créer une DA, approuver, commander, réceptionner, contrôler facture et comptabiliser. | `[D01] [SCE-001] [SCE-003] [SCE-004] requisition, approval, order, partial receipts, invoice exception and BAP` | NOT_RUN |
| D02 | MUST | Démonstration | e2e | Order-to-Cash — Créer une commande, allouer, préparer, livrer, facturer et suivre l’encaissement. | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected`<br>`[D02] [SCE-005] [SCE-006] [SCE-009] [SCE-011] order with discount approval, FEFO preparation, trip with proof of delivery, invoice, credit note and lettered receipt` | PASS |
| D03 | MUST | Démonstration | e2e | Traçabilité — Partir d’un lot et retrouver origine, mouvements, clients et documents associés. | `LotQualityIT#lotTraceShowsOriginMovementsAndDownstreamDocumentsAndScrapAboveThresholdIsReservedToDirection`<br>`LivestockIT#animalsArePurchasedInspectedSlaughteredIntoATraceableCarcassLotOrSoldAlive` (partiel)<br>`[D03] [SCE-015] [SCE-016] [SCE-018] [SCE-019] [SCE-020] [~SCE-017] opening stock, blocked lot, expiry, FEFO picking by scan, blind control, shipment and lot trace` | PASS |
| D04 | MUST | Démonstration | e2e | Production — Créer OF, consommer matières, déclarer production, rendement, rebut et lot fini. | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance`<br>`[D04] [SCE-023] [SCE-024] [SCE-026] cutting order launched, consumed by lot, declared with scrap, in quarantine and closed with its yield` | PASS |
| D05 | MUST | Démonstration | e2e | Qualité — Bloquer un lot, réaliser contrôle, créer NC, CAPA et libérer le stock. | `QualityIT#nonConformityIsolatesTheLotItsFateIsDecidedByAnotherUserAndTheCapaIsCheckedForEffectiveness`<br>`[D05] [SCE-028] [~SCE-027] lot blocked, controlled, NC with rework and CAPA, recontrolled and released by double validation` | PASS |
| D06 | MUST | Démonstration | e2e | Maintenance — Créer OT préventif, réserver pièce, intervenir, clôturer et analyser coût. | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing`<br>`[D06] [SCE-030] [SCE-032] counter-based preventive work order, part reserved and issued by the store, permit, acceptance, closing and costs` | PASS |
| D07 | MUST | Démonstration | e2e | Finance — Facture, règlement, rapprochement, analytique et reporting. | `TreasuryIT#supplierPaymentIsDoubleSignedExecutedLetteredAndReconciled` (partiel)<br>`[D07] [SCE-008] [~TRS-018] invoice, double-signed payment, statement import, reconciliation and reporting` | PARTIAL |
| D08 | MUST | Démonstration | e2e | Dashboard — Présenter KPI DG et KPI métier avec drill- down. | — | NOT_COVERED |
| D09 | MUST | Démonstration | e2e | Administration — Créer rôle, appliquer droits, auditer une modification et produire le journal. | `[~D09] [~EXT-0404] a blocking SoD conflict is shown and assignment is disabled` (partiel) | NOT_RUN |
| EXT-0001 | MUST | Finance | finance, budget, assets, tax, consolidation | Gestion périodes — Création et paramétrage | `LedgerIT#statementsBalanceAndMonthlyClosingBlocksOnDraftsThenLocksThePeriod` | PASS |
| EXT-0002 | MUST | Finance | finance, budget, assets, tax, consolidation | Gestion périodes — Contrôle et validation | `LedgerIT#statementsBalanceAndMonthlyClosingBlocksOnDraftsThenLocksThePeriod` | PASS |
| EXT-0003 | MUST | Finance | finance, budget, assets, tax, consolidation | Gestion périodes — Historique et traçabilité | — | NOT_COVERED |
| EXT-0004 | SHOULD | Finance | finance, budget, assets, tax, consolidation | Journaux — Création et paramétrage | `LedgerIT#manualEntryIsBalancedNumberedAndValidatedByAnotherAccountant` | PASS |
| EXT-0005 | MUST | Finance | finance, budget, assets, tax, consolidation | Journaux — Contrôle et validation | `LedgerIT#manualEntryIsBalancedNumberedAndValidatedByAnotherAccountant` | PASS |
| EXT-0006 | MUST | Finance | finance, budget, assets, tax, consolidation | Journaux — Historique et traçabilité | — | NOT_COVERED |
| EXT-0007 | MUST | Finance | finance, budget, assets, tax, consolidation | Numérotation — Création et paramétrage | `LedgerIT#manualEntryIsBalancedNumberedAndValidatedByAnotherAccountant`<br>`NumberingIT#formatIsParameterisable` (partiel) | PASS |
| EXT-0008 | SHOULD | Finance | finance, budget, assets, tax, consolidation | Numérotation — Contrôle et validation | `LedgerIT#manualEntryIsBalancedNumberedAndValidatedByAnotherAccountant`<br>`NumberingIT#concurrentAllocationsAreGaplessAndRollbackReleasesTheNumber` (partiel)<br>`NumberingIT#formatIsParameterisable` (partiel) | PASS |
| EXT-0009 | MUST | Finance | finance, budget, assets, tax, consolidation | Numérotation — Historique et traçabilité | — | NOT_COVERED |
| EXT-0010 | MUST | Finance | finance, budget, assets, tax, consolidation | Écritures récurrentes — Création et paramétrage | `LedgerIT#recurringEntriesAreGeneratedAsDraftsAndReversalsAreLinked` | PASS |
| EXT-0011 | MUST | Finance | finance, budget, assets, tax, consolidation | Écritures récurrentes — Contrôle et validation | `LedgerIT#recurringEntriesAreGeneratedAsDraftsAndReversalsAreLinked` | PASS |
| EXT-0012 | SHOULD | Finance | finance, budget, assets, tax, consolidation | Écritures récurrentes — Historique et traçabilité | `LedgerIT#recurringEntriesAreGeneratedAsDraftsAndReversalsAreLinked` | PASS |
| EXT-0013 | MUST | Finance | finance, budget, assets, tax, consolidation | Écritures d’extourne — Création et paramétrage | `LedgerIT#recurringEntriesAreGeneratedAsDraftsAndReversalsAreLinked` | PASS |
| EXT-0014 | MUST | Finance | finance, budget, assets, tax, consolidation | Écritures d’extourne — Contrôle et validation | `LedgerIT#recurringEntriesAreGeneratedAsDraftsAndReversalsAreLinked` | PASS |
| EXT-0015 | MUST | Finance | finance, budget, assets, tax, consolidation | Écritures d’extourne — Historique et traçabilité | `LedgerIT#recurringEntriesAreGeneratedAsDraftsAndReversalsAreLinked` | PASS |
| EXT-0016 | SHOULD | Finance | finance, budget, assets, tax, consolidation | Lettrage — Création et paramétrage | `LedgerIT#postingSchemeLetteringAgedBalanceAndReversal` | PASS |
| EXT-0017 | MUST | Finance | finance, budget, assets, tax, consolidation | Lettrage — Contrôle et validation | `LedgerIT#postingSchemeLetteringAgedBalanceAndReversal` | PASS |
| EXT-0018 | MUST | Finance | finance, budget, assets, tax, consolidation | Lettrage — Historique et traçabilité | — | NOT_COVERED |
| EXT-0019 | MUST | Finance | finance, budget, assets, tax, consolidation | Balance âgée — Création et paramétrage | `LedgerIT#postingSchemeLetteringAgedBalanceAndReversal` | PASS |
| EXT-0020 | SHOULD | Finance | finance, budget, assets, tax, consolidation | Balance âgée — Contrôle et validation | — | NOT_COVERED |
| EXT-0021 | MUST | Finance | finance, budget, assets, tax, consolidation | Balance âgée — Historique et traçabilité | — | NOT_COVERED |
| EXT-0022 | MUST | Finance | finance, budget, assets, tax, consolidation | Échéancier — Création et paramétrage | `LedgerIT#postingSchemeLetteringAgedBalanceAndReversal` | PASS |
| EXT-0023 | MUST | Finance | finance, budget, assets, tax, consolidation | Échéancier — Contrôle et validation | — | NOT_COVERED |
| EXT-0024 | SHOULD | Finance | finance, budget, assets, tax, consolidation | Échéancier — Historique et traçabilité | — | NOT_COVERED |
| EXT-0025 | MUST | Finance | finance, budget, assets, tax, consolidation | TVA — Création et paramétrage | `TaxIT#ratesAndBracketsAreDatedParametersWithHistory` | PASS |
| EXT-0026 | MUST | Finance | finance, budget, assets, tax, consolidation | TVA — Contrôle et validation | `TaxIT#g50IsPreparedFromTheLedgerAndVatIsSettled` | PASS |
| EXT-0027 | MUST | Finance | finance, budget, assets, tax, consolidation | TVA — Historique et traçabilité | `TaxIT#ratesAndBracketsAreDatedParametersWithHistory` | PASS |
| EXT-0028 | SHOULD | Finance | finance, budget, assets, tax, consolidation | Analytique — Création et paramétrage | `LedgerIT#analyticIsMandatoryOnClassSixAndDistributedByKeys` | PASS |
| EXT-0029 | MUST | Finance | finance, budget, assets, tax, consolidation | Analytique — Contrôle et validation | `LedgerIT#analyticIsMandatoryOnClassSixAndDistributedByKeys` | PASS |
| EXT-0030 | MUST | Finance | finance, budget, assets, tax, consolidation | Analytique — Historique et traçabilité | — | NOT_COVERED |
| EXT-0031 | MUST | Finance | finance, budget, assets, tax, consolidation | Budgets — Création et paramétrage | `BudgetIT#commitmentsAreControlledAgainstTheReferenceBudget`<br>`BudgetIT#revisionReplacesTheReferenceAndWarnModeLetsCommitmentsThrough` (partiel) | PASS |
| EXT-0032 | SHOULD | Finance | finance, budget, assets, tax, consolidation | Budgets — Contrôle et validation | `BudgetIT#commitmentsAreControlledAgainstTheReferenceBudget`<br>`BudgetIT#revisionReplacesTheReferenceAndWarnModeLetsCommitmentsThrough` (partiel) | PASS |
| EXT-0033 | MUST | Finance | finance, budget, assets, tax, consolidation | Budgets — Historique et traçabilité | `BudgetIT#commitmentsAreControlledAgainstTheReferenceBudget` | PASS |
| EXT-0034 | MUST | Finance | finance, budget, assets, tax, consolidation | Immobilisations — Création et paramétrage | `AssetIT#assetIsCommissionedDepreciatedTransferredAndDisposed`<br>`DepreciationScheduleTest#decliningUsesTheCoefficientThenSwitchesToLinear` (partiel)<br>`DepreciationScheduleTest#linearIsProrataTemporisAndFullyDepreciates` (partiel) | PASS |
| EXT-0035 | MUST | Finance | finance, budget, assets, tax, consolidation | Immobilisations — Contrôle et validation | `AssetIT#assetIsCommissionedDepreciatedTransferredAndDisposed`<br>`AssetIT#physicalInventoryListsMissingAndMovedAssets` (partiel) | PASS |
| EXT-0036 | SHOULD | Finance | finance, budget, assets, tax, consolidation | Immobilisations — Historique et traçabilité | `AssetIT#assetIsCommissionedDepreciatedTransferredAndDisposed` | PASS |
| EXT-0037 | MUST | Finance | finance, budget, assets, tax, consolidation | Clôture — Création et paramétrage | `LedgerIT#statementsBalanceAndMonthlyClosingBlocksOnDraftsThenLocksThePeriod` (partiel) | PARTIAL |
| EXT-0038 | MUST | Finance | finance, budget, assets, tax, consolidation | Clôture — Contrôle et validation | `LedgerIT#statementsBalanceAndMonthlyClosingBlocksOnDraftsThenLocksThePeriod` (partiel) | PARTIAL |
| EXT-0039 | MUST | Finance | finance, budget, assets, tax, consolidation | Clôture — Historique et traçabilité | `LedgerIT#statementsBalanceAndMonthlyClosingBlocksOnDraftsThenLocksThePeriod` (partiel) | PARTIAL |
| EXT-0040 | SHOULD | Finance | finance, budget, assets, tax, consolidation | Audit — Création et paramétrage | — | NOT_COVERED |
| EXT-0041 | MUST | Finance | finance, budget, assets, tax, consolidation | Audit — Contrôle et validation | — | NOT_COVERED |
| EXT-0042 | MUST | Finance | finance, budget, assets, tax, consolidation | Audit — Historique et traçabilité | `AuditChainIT#everyEntryIsChainedAndTheChainVerifies` (partiel) | PARTIAL |
| EXT-0043 | MUST | Finance | finance, budget, assets, tax, consolidation | Pièces jointes — Création et paramétrage | `LedgerIT#journalRequiringSupportingDocumentsAboveAThreshold`<br>`DocumentIT#attachVersionSearchAndIntegrity` (partiel)<br>`DocumentIT#documentsAreVersionedSearchableAndRetained` (partiel) | PASS |
| EXT-0044 | SHOULD | Finance | finance, budget, assets, tax, consolidation | Pièces jointes — Contrôle et validation | `LedgerIT#journalRequiringSupportingDocumentsAboveAThreshold`<br>`DocumentIT#attachVersionSearchAndIntegrity` (partiel)<br>`DocumentIT#documentsAreVersionedSearchableAndRetained` (partiel)<br>`DocumentIT#legalRetentionPreventsDeletion` (partiel) | PASS |
| EXT-0045 | MUST | Finance | finance, budget, assets, tax, consolidation | Pièces jointes — Historique et traçabilité | `DocumentIT#attachVersionSearchAndIntegrity` (partiel)<br>`DocumentIT#documentsAreVersionedSearchableAndRetained` (partiel) | PARTIAL |
| EXT-0046 | MUST | Achats | purchasing, importtransit, supplierportal | Demande — Création et paramétrage | `ProcureToPayIT#requisitionApprovedOrderedReceivedInTwoDeliveriesInvoicedAndPosted` | PASS |
| EXT-0047 | MUST | Achats | purchasing, importtransit, supplierportal | Demande — Contrôle et validation | `ProcureToPayIT#pci0RequisitionNeedsCostCentreJustificationAndSpecifications` | PASS |
| EXT-0048 | SHOULD | Achats | purchasing, importtransit, supplierportal | Demande — Historique et traçabilité | `ProcureToPayIT#requisitionAndOrderHistoryIsInTheChainedAuditLog` | PASS |
| EXT-0049 | MUST | Achats | purchasing, importtransit, supplierportal | Approbation — Création et paramétrage | `WorkflowIT#smallAmountOnlyNeedsTheManager` (partiel)<br>`WorkflowIT#thresholdsAddTheDfcThenTheDg` (partiel)<br>`ProcureToPayIT#pci1ApprovalAboveDfcThresholdAndBudgetCommitmentIsBlocking`<br>`ProcureToPayIT#requisitionApprovedOrderedReceivedInTwoDeliveriesInvoicedAndPosted` | PASS |
| EXT-0050 | MUST | Achats | purchasing, importtransit, supplierportal | Approbation — Contrôle et validation | `WorkflowIT#datedDelegationAllowsTheDelegateToApprove` (partiel)<br>`WorkflowIT#overdueTasksAreEscalated` (partiel)<br>`WorkflowIT#parallelStepsMustAllApprove` (partiel)<br>`WorkflowIT#rejectionNeedsAReasonAndEndsTheCircuit` (partiel)<br>`WorkflowIT#requesterCannotApproveTheirOwnRequestEvenWithTheRole` (partiel)<br>`WorkflowIT#smallAmountOnlyNeedsTheManager` (partiel)<br>`WorkflowIT#thresholdsAddTheDfcThenTheDg` (partiel)<br>`WorkflowIT#userWithoutTheRoleCannotApprove` (partiel)<br>`ProcureToPayIT#pci1ApprovalAboveDfcThresholdAndBudgetCommitmentIsBlocking`<br>`ProcureToPayIT#requisitionApprovedOrderedReceivedInTwoDeliveriesInvoicedAndPosted` | PASS |
| EXT-0051 | MUST | Achats | purchasing, importtransit, supplierportal | Approbation — Historique et traçabilité | `WorkflowIT#datedDelegationAllowsTheDelegateToApprove` (partiel)<br>`WorkflowIT#overdueTasksAreEscalated` (partiel)<br>`WorkflowIT#parallelStepsMustAllApprove` (partiel)<br>`WorkflowIT#rejectionNeedsAReasonAndEndsTheCircuit` (partiel)<br>`WorkflowIT#userWithoutTheRoleCannotApprove` (partiel)<br>`ProcureToPayIT#requisitionApprovedOrderedReceivedInTwoDeliveriesInvoicedAndPosted` | PASS |
| EXT-0052 | SHOULD | Achats | purchasing, importtransit, supplierportal | Consultation — Création et paramétrage | `ProcureToPayIT#pci2ConsultationNeedsThreeQuotesAboveThresholdAndADecision` | PASS |
| EXT-0053 | MUST | Achats | purchasing, importtransit, supplierportal | Consultation — Contrôle et validation | `ProcureToPayIT#pci2ConsultationNeedsThreeQuotesAboveThresholdAndADecision` | PASS |
| EXT-0054 | MUST | Achats | purchasing, importtransit, supplierportal | Consultation — Historique et traçabilité | `ProcureToPayIT#pci2ConsultationNeedsThreeQuotesAboveThresholdAndADecision` | PASS |
| EXT-0055 | MUST | Achats | purchasing, importtransit, supplierportal | Comparaison — Création et paramétrage | `ProcureToPayIT#pci2ConsultationNeedsThreeQuotesAboveThresholdAndADecision` | PASS |
| EXT-0056 | SHOULD | Achats | purchasing, importtransit, supplierportal | Comparaison — Contrôle et validation | `ProcureToPayIT#pci2ConsultationNeedsThreeQuotesAboveThresholdAndADecision` | PASS |
| EXT-0057 | MUST | Achats | purchasing, importtransit, supplierportal | Comparaison — Historique et traçabilité | `ProcureToPayIT#pci2ConsultationNeedsThreeQuotesAboveThresholdAndADecision` | PASS |
| EXT-0058 | MUST | Achats | purchasing, importtransit, supplierportal | Commande — Création et paramétrage | `ProcureToPayIT#pci3NoOrderWithoutApprovedRequisition`<br>`ProcureToPayIT#requisitionApprovedOrderedReceivedInTwoDeliveriesInvoicedAndPosted` | PASS |
| EXT-0059 | MUST | Achats | purchasing, importtransit, supplierportal | Commande — Contrôle et validation | `ProcureToPayIT#pci3NoOrderWithoutApprovedRequisition`<br>`ProcureToPayIT#requisitionApprovedOrderedReceivedInTwoDeliveriesInvoicedAndPosted` | PASS |
| EXT-0060 | SHOULD | Achats | purchasing, importtransit, supplierportal | Commande — Historique et traçabilité | `ProcureToPayIT#requisitionAndOrderHistoryIsInTheChainedAuditLog` | PASS |
| EXT-0061 | MUST | Achats | purchasing, importtransit, supplierportal | Contrat — Création et paramétrage | `SupplierManagementIT#contractValidatedByAnotherUserDrivesTheOrderPriceAboveTheConsultationThreshold` | PASS |
| EXT-0062 | MUST | Achats | purchasing, importtransit, supplierportal | Contrat — Contrôle et validation | `SupplierManagementIT#contractValidatedByAnotherUserDrivesTheOrderPriceAboveTheConsultationThreshold` | PASS |
| EXT-0063 | MUST | Achats | purchasing, importtransit, supplierportal | Contrat — Historique et traçabilité | `SupplierManagementIT#contractValidatedByAnotherUserDrivesTheOrderPriceAboveTheConsultationThreshold` | PASS |
| EXT-0064 | SHOULD | Achats | purchasing, importtransit, supplierportal | Réception — Création et paramétrage | `ProcureToPayIT#requisitionApprovedOrderedReceivedInTwoDeliveriesInvoicedAndPosted` | PASS |
| EXT-0065 | MUST | Achats | purchasing, importtransit, supplierportal | Réception — Contrôle et validation | `ProcureToPayIT#requisitionApprovedOrderedReceivedInTwoDeliveriesInvoicedAndPosted` | PASS |
| EXT-0066 | MUST | Achats | purchasing, importtransit, supplierportal | Réception — Historique et traçabilité | `ProcureToPayIT#requisitionApprovedOrderedReceivedInTwoDeliveriesInvoicedAndPosted` | PASS |
| EXT-0067 | MUST | Achats | purchasing, importtransit, supplierportal | Réception partielle — Création et paramétrage | `ProcureToPayIT#requisitionApprovedOrderedReceivedInTwoDeliveriesInvoicedAndPosted` | PASS |
| EXT-0068 | SHOULD | Achats | purchasing, importtransit, supplierportal | Réception partielle — Contrôle et validation | `ProcureToPayIT#requisitionApprovedOrderedReceivedInTwoDeliveriesInvoicedAndPosted` | PASS |
| EXT-0069 | MUST | Achats | purchasing, importtransit, supplierportal | Réception partielle — Historique et traçabilité | `ProcureToPayIT#requisitionApprovedOrderedReceivedInTwoDeliveriesInvoicedAndPosted` | PASS |
| EXT-0070 | MUST | Achats | purchasing, importtransit, supplierportal | Réception qualité — Création et paramétrage | `ProcureToPayIT#qualityControlledReceiptStaysInQuarantineUntilAQualityDecision` | PASS |
| EXT-0071 | MUST | Achats | purchasing, importtransit, supplierportal | Réception qualité — Contrôle et validation | `ProcureToPayIT#qualityControlledReceiptStaysInQuarantineUntilAQualityDecision` | PASS |
| EXT-0072 | SHOULD | Achats | purchasing, importtransit, supplierportal | Réception qualité — Historique et traçabilité | `ProcureToPayIT#qualityControlledReceiptStaysInQuarantineUntilAQualityDecision` | PASS |
| EXT-0073 | MUST | Achats | purchasing, importtransit, supplierportal | Facture — Création et paramétrage | `ProcureToPayIT#requisitionApprovedOrderedReceivedInTwoDeliveriesInvoicedAndPosted` | PASS |
| EXT-0074 | MUST | Achats | purchasing, importtransit, supplierportal | Facture — Contrôle et validation | `ProcureToPayIT#requisitionApprovedOrderedReceivedInTwoDeliveriesInvoicedAndPosted` | PASS |
| EXT-0075 | MUST | Achats | purchasing, importtransit, supplierportal | Facture — Historique et traçabilité | `ProcureToPayIT#requisitionApprovedOrderedReceivedInTwoDeliveriesInvoicedAndPosted` | PASS |
| EXT-0076 | SHOULD | Achats | purchasing, importtransit, supplierportal | Rapprochement — Création et paramétrage | `ProcureToPayIT#pci5PriceDeviationAboveThresholdBlocksTheBapUntilAcceptedOrCredited` | PASS |
| EXT-0077 | MUST | Achats | purchasing, importtransit, supplierportal | Rapprochement — Contrôle et validation | `ProcureToPayIT#pci5ExceptionAcceptedByAnotherUserWithAReason`<br>`ProcureToPayIT#pci5PriceDeviationAboveThresholdBlocksTheBapUntilAcceptedOrCredited` | PASS |
| EXT-0078 | MUST | Achats | purchasing, importtransit, supplierportal | Rapprochement — Historique et traçabilité | `ProcureToPayIT#pci5PriceDeviationAboveThresholdBlocksTheBapUntilAcceptedOrCredited` | PASS |
| EXT-0079 | MUST | Achats | purchasing, importtransit, supplierportal | Avoir — Création et paramétrage | `ProcureToPayIT#pci5PriceDeviationAboveThresholdBlocksTheBapUntilAcceptedOrCredited` | PASS |
| EXT-0080 | SHOULD | Achats | purchasing, importtransit, supplierportal | Avoir — Contrôle et validation | `ProcureToPayIT#pci5PriceDeviationAboveThresholdBlocksTheBapUntilAcceptedOrCredited` | PASS |
| EXT-0081 | MUST | Achats | purchasing, importtransit, supplierportal | Avoir — Historique et traçabilité | `ProcureToPayIT#pci5PriceDeviationAboveThresholdBlocksTheBapUntilAcceptedOrCredited` | PASS |
| EXT-0082 | MUST | Achats | purchasing, importtransit, supplierportal | Évaluation fournisseur — Création et paramétrage | `SupplierManagementIT#supplierIsEvaluatedFromDeliveriesQualityAndInvoicesWithPriceHistoryAndAlerts` | PASS |
| EXT-0083 | MUST | Achats | purchasing, importtransit, supplierportal | Évaluation fournisseur — Contrôle et validation | `SupplierManagementIT#supplierIsEvaluatedFromDeliveriesQualityAndInvoicesWithPriceHistoryAndAlerts` | PASS |
| EXT-0084 | SHOULD | Achats | purchasing, importtransit, supplierportal | Évaluation fournisseur — Historique et traçabilité | `SupplierManagementIT#supplierIsEvaluatedFromDeliveriesQualityAndInvoicesWithPriceHistoryAndAlerts` | PASS |
| EXT-0085 | MUST | Achats | purchasing, importtransit, supplierportal | Prix historiques — Création et paramétrage | `SupplierManagementIT#supplierIsEvaluatedFromDeliveriesQualityAndInvoicesWithPriceHistoryAndAlerts` | PASS |
| EXT-0086 | MUST | Achats | purchasing, importtransit, supplierportal | Prix historiques — Contrôle et validation | `SupplierManagementIT#supplierIsEvaluatedFromDeliveriesQualityAndInvoicesWithPriceHistoryAndAlerts` | PASS |
| EXT-0087 | MUST | Achats | purchasing, importtransit, supplierportal | Prix historiques — Historique et traçabilité | `SupplierManagementIT#supplierIsEvaluatedFromDeliveriesQualityAndInvoicesWithPriceHistoryAndAlerts` | PASS |
| EXT-0088 | SHOULD | Achats | purchasing, importtransit, supplierportal | Alertes — Création et paramétrage | `SupplierManagementIT#supplierIsEvaluatedFromDeliveriesQualityAndInvoicesWithPriceHistoryAndAlerts` | PASS |
| EXT-0089 | MUST | Achats | purchasing, importtransit, supplierportal | Alertes — Contrôle et validation | `SupplierManagementIT#supplierIsEvaluatedFromDeliveriesQualityAndInvoicesWithPriceHistoryAndAlerts` | PASS |
| EXT-0090 | MUST | Achats | purchasing, importtransit, supplierportal | Alertes — Historique et traçabilité | `SupplierManagementIT#supplierIsEvaluatedFromDeliveriesQualityAndInvoicesWithPriceHistoryAndAlerts` | PASS |
| EXT-0091 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Client — Création et paramétrage | `CrmIT#opportunityIsQualifiedWorkedAndConvertedIntoACustomerValidatedByTheDataOwner`<br>`PartnerIT#legalIdentifiersAreMandatoryCheckedAndUnique` | PASS |
| EXT-0092 | SHOULD | Commercial | sales, crm, pos, logistics, customerportal | Client — Contrôle et validation | `CrmIT#opportunityIsQualifiedWorkedAndConvertedIntoACustomerValidatedByTheDataOwner`<br>`PartnerIT#legalIdentifiersAreMandatoryCheckedAndUnique`<br>`PartnerIT#partnerValidationIsDoneByAnotherUser` | PASS |
| EXT-0093 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Client — Historique et traçabilité | `CrmIT#opportunityIsQualifiedWorkedAndConvertedIntoACustomerValidatedByTheDataOwner`<br>`PartnerIT#ribRequiresAValidKeyAndACallBackByAnotherUser` (partiel) | PASS |
| EXT-0094 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Adresse — Création et paramétrage | `PartnerIT#legalIdentifiersAreMandatoryCheckedAndUnique` | PASS |
| EXT-0095 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Adresse — Contrôle et validation | — | NOT_COVERED |
| EXT-0096 | SHOULD | Commercial | sales, crm, pos, logistics, customerportal | Adresse — Historique et traçabilité | — | NOT_COVERED |
| EXT-0097 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Tarif — Création et paramétrage | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected` | PASS |
| EXT-0098 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Tarif — Contrôle et validation | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected` | PASS |
| EXT-0099 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Tarif — Historique et traçabilité | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected` | PASS |
| EXT-0100 | SHOULD | Commercial | sales, crm, pos, logistics, customerportal | Remise — Création et paramétrage | `OrderToCashIT#priceIsTheListPriceAndADiscountAboveTheGridNeedsSalesManagement` | PASS |
| EXT-0101 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Remise — Contrôle et validation | `OrderToCashIT#priceIsTheListPriceAndADiscountAboveTheGridNeedsSalesManagement` | PASS |
| EXT-0102 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Remise — Historique et traçabilité | `OrderToCashIT#priceIsTheListPriceAndADiscountAboveTheGridNeedsSalesManagement` | PASS |
| EXT-0103 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Promotion — Création et paramétrage | `OrderToCashIT#priceIsTheListPriceAndADiscountAboveTheGridNeedsSalesManagement` | PASS |
| EXT-0104 | SHOULD | Commercial | sales, crm, pos, logistics, customerportal | Promotion — Contrôle et validation | `OrderToCashIT#priceIsTheListPriceAndADiscountAboveTheGridNeedsSalesManagement` | PASS |
| EXT-0105 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Promotion — Historique et traçabilité | `OrderToCashIT#priceIsTheListPriceAndADiscountAboveTheGridNeedsSalesManagement` | PASS |
| EXT-0106 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Commande — Création et paramétrage | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected` | PASS |
| EXT-0107 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Commande — Contrôle et validation | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected` | PASS |
| EXT-0108 | SHOULD | Commercial | sales, crm, pos, logistics, customerportal | Commande — Historique et traçabilité | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected` | PASS |
| EXT-0109 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Réservation — Création et paramétrage | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected` | PASS |
| EXT-0110 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Réservation — Contrôle et validation | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected` | PASS |
| EXT-0111 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Réservation — Historique et traçabilité | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected` | PASS |
| EXT-0112 | SHOULD | Commercial | sales, crm, pos, logistics, customerportal | Crédit — Création et paramétrage | `OrderToCashIT#orderAboveTheCreditLimitIsBlockedAndOnlyCreditManagementReleasesIt` | PASS |
| EXT-0113 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Crédit — Contrôle et validation | `OrderToCashIT#orderAboveTheCreditLimitIsBlockedAndOnlyCreditManagementReleasesIt` | PASS |
| EXT-0114 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Crédit — Historique et traçabilité | `OrderToCashIT#orderAboveTheCreditLimitIsBlockedAndOnlyCreditManagementReleasesIt` | PASS |
| EXT-0115 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Reliquat — Création et paramétrage | `OrderToCashIT#shortageCreatesABackorderAllocatedWhenStockArrives` | PASS |
| EXT-0116 | SHOULD | Commercial | sales, crm, pos, logistics, customerportal | Reliquat — Contrôle et validation | `OrderToCashIT#shortageCreatesABackorderAllocatedWhenStockArrives` | PASS |
| EXT-0117 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Reliquat — Historique et traçabilité | `OrderToCashIT#shortageCreatesABackorderAllocatedWhenStockArrives` | PASS |
| EXT-0118 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Préparation — Création et paramétrage | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected` | PASS |
| EXT-0119 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Préparation — Contrôle et validation | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected` | PASS |
| EXT-0120 | SHOULD | Commercial | sales, crm, pos, logistics, customerportal | Préparation — Historique et traçabilité | — | NOT_COVERED |
| EXT-0121 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Livraison — Création et paramétrage | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected` | PASS |
| EXT-0122 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Livraison — Contrôle et validation | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected` | PASS |
| EXT-0123 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Livraison — Historique et traçabilité | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected` | PASS |
| EXT-0124 | SHOULD | Commercial | sales, crm, pos, logistics, customerportal | Facture — Création et paramétrage | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected` | PASS |
| EXT-0125 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Facture — Contrôle et validation | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected` | PASS |
| EXT-0126 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Facture — Historique et traçabilité | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected` | PASS |
| EXT-0127 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Avoir — Création et paramétrage | `OrderToCashIT#creditNoteIsJustifiedValidatedByAnotherUserAndPosted` | PASS |
| EXT-0128 | SHOULD | Commercial | sales, crm, pos, logistics, customerportal | Avoir — Contrôle et validation | `OrderToCashIT#creditNoteIsJustifiedValidatedByAnotherUserAndPosted` | PASS |
| EXT-0129 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Avoir — Historique et traçabilité | `OrderToCashIT#creditNoteIsJustifiedValidatedByAnotherUserAndPosted` | PASS |
| EXT-0130 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Encaissement — Création et paramétrage | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected` | PASS |
| EXT-0131 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Encaissement — Contrôle et validation | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected` | PASS |
| EXT-0132 | SHOULD | Commercial | sales, crm, pos, logistics, customerportal | Encaissement — Historique et traçabilité | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected` | PASS |
| EXT-0133 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Analyse — Création et paramétrage | `OrderToCashIT#agedBalanceAndDunningOfOverdueInvoices` (partiel) | PARTIAL |
| EXT-0134 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Analyse — Contrôle et validation | `OrderToCashIT#agedBalanceAndDunningOfOverdueInvoices` (partiel) | PARTIAL |
| EXT-0135 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Analyse — Historique et traçabilité | `OrderToCashIT#agedBalanceAndDunningOfOverdueInvoices` (partiel) | PARTIAL |
| EXT-0136 | SHOULD | Stock | inventory, warehouse | Article — Création et paramétrage | `ItemIT#duplicatesAreDetectedAndGtinCheckDigitsVerified` (partiel)<br>`ItemIT#familiesFormAnUnlimitedTreeAndSearchIncludesDescendants` (partiel)<br>`ItemIT#itemIsUnusableUntilValidatedByTheDataOwnerWhoMustNotBeTheCreator`<br>`MasterdataImportIT#itemMigrationFileWithRejectionsIsIdempotent` (partiel)<br>`[~EXT-0136] [~EXT-0137] [~EXT-0139] item created by a buyer is validated by its data owner` (partiel) | PASS |
| EXT-0137 | MUST | Stock | inventory, warehouse | Article — Contrôle et validation | `ItemIT#duplicatesAreDetectedAndGtinCheckDigitsVerified` (partiel)<br>`ItemIT#itemIsUnusableUntilValidatedByTheDataOwnerWhoMustNotBeTheCreator`<br>`[~EXT-0136] [~EXT-0137] [~EXT-0139] item created by a buyer is validated by its data owner` (partiel) | PASS |
| EXT-0138 | MUST | Stock | inventory, warehouse | Article — Historique et traçabilité | `ItemIT#itemIsUnusableUntilValidatedByTheDataOwnerWhoMustNotBeTheCreator` | PASS |
| EXT-0139 | MUST | Stock | inventory, warehouse | Unité — Création et paramétrage | `DualQuantityIT#catchWeightItemsRequireARealWeightWithinTolerance`<br>`DualQuantityIT#fixedWeightItemsDeriveTheWeightAndUnitsConvert`<br>`[~EXT-0136] [~EXT-0137] [~EXT-0139] item created by a buyer is validated by its data owner` (partiel) | PASS |
| EXT-0140 | SHOULD | Stock | inventory, warehouse | Unité — Contrôle et validation | `DualQuantityIT#catchWeightItemsRequireARealWeightWithinTolerance` | PASS |
| EXT-0141 | MUST | Stock | inventory, warehouse | Unité — Historique et traçabilité | `DualQuantityIT#fixedWeightItemsDeriveTheWeightAndUnitsConvert` | PASS |
| EXT-0142 | MUST | Stock | inventory, warehouse | Lot — Création et paramétrage | `StockLedgerIT#purchaseReceiptCreatesQuarantinedDualUnitLotReleasedByQualityAndValuedLikeTheLedger` | PASS |
| EXT-0143 | MUST | Stock | inventory, warehouse | Lot — Contrôle et validation | — | NOT_COVERED |
| EXT-0144 | SHOULD | Stock | inventory, warehouse | Lot — Historique et traçabilité | — | NOT_COVERED |
| EXT-0145 | MUST | Stock | inventory, warehouse | DLC — Création et paramétrage | `StockLedgerIT#purchaseReceiptCreatesQuarantinedDualUnitLotReleasedByQualityAndValuedLikeTheLedger` | PASS |
| EXT-0146 | MUST | Stock | inventory, warehouse | DLC — Contrôle et validation | `LotQualityIT#lotsCloseToExpiryAreListedAndExpiredLotsAreNotAllocatable` | PASS |
| EXT-0147 | MUST | Stock | inventory, warehouse | DLC — Historique et traçabilité | `LotQualityIT#lotsCloseToExpiryAreListedAndExpiredLotsAreNotAllocatable` | PASS |
| EXT-0148 | SHOULD | Stock | inventory, warehouse | Emplacement — Création et paramétrage | `StockLedgerIT#purchaseReceiptCreatesQuarantinedDualUnitLotReleasedByQualityAndValuedLikeTheLedger`<br>`LogisticsIT#coldStoresQuarantineAndAddressedLocations` | PASS |
| EXT-0149 | MUST | Stock | inventory, warehouse | Emplacement — Contrôle et validation | `LogisticsIT#coldStoresQuarantineAndAddressedLocations`<br>`WarehouseIT#receivedLotGetsAPutawayTaskToACompatibleColdRoomConfirmedByScanAndALabel` | PASS |
| EXT-0150 | MUST | Stock | inventory, warehouse | Emplacement — Historique et traçabilité | `WarehouseIT#receivedLotGetsAPutawayTaskToACompatibleColdRoomConfirmedByScanAndALabel` | PASS |
| EXT-0151 | MUST | Stock | inventory, warehouse | Statut — Création et paramétrage | `LotQualityIT#nonConformingLotIsIsolatedInTheNcZone` (partiel)<br>`StockLedgerIT#purchaseReceiptCreatesQuarantinedDualUnitLotReleasedByQualityAndValuedLikeTheLedger` | PASS |
| EXT-0152 | SHOULD | Stock | inventory, warehouse | Statut — Contrôle et validation | `LotQualityIT#blockedLotLeavesItsAllocationsAndReleaseNeedsTwoDistinctQualityValidators` | PASS |
| EXT-0153 | MUST | Stock | inventory, warehouse | Statut — Historique et traçabilité | `LotQualityIT#blockedLotLeavesItsAllocationsAndReleaseNeedsTwoDistinctQualityValidators` | PASS |
| EXT-0154 | MUST | Stock | inventory, warehouse | Blocage — Création et paramétrage | `LotQualityIT#blockedLotLeavesItsAllocationsAndReleaseNeedsTwoDistinctQualityValidators` | PASS |
| EXT-0155 | MUST | Stock | inventory, warehouse | Blocage — Contrôle et validation | `LotQualityIT#blockedLotLeavesItsAllocationsAndReleaseNeedsTwoDistinctQualityValidators` | PASS |
| EXT-0156 | SHOULD | Stock | inventory, warehouse | Blocage — Historique et traçabilité | `LotQualityIT#blockedLotLeavesItsAllocationsAndReleaseNeedsTwoDistinctQualityValidators` | PASS |
| EXT-0157 | MUST | Stock | inventory, warehouse | Réservation — Création et paramétrage | `StockLedgerIT#allocationFollowsFefoAndIssuingALaterLotWithoutReservationIsRefused` | PASS |
| EXT-0158 | MUST | Stock | inventory, warehouse | Réservation — Contrôle et validation | `StockLedgerIT#allocationFollowsFefoAndIssuingALaterLotWithoutReservationIsRefused` | PASS |
| EXT-0159 | MUST | Stock | inventory, warehouse | Réservation — Historique et traçabilité | `StockLedgerIT#allocationFollowsFefoAndIssuingALaterLotWithoutReservationIsRefused` | PASS |
| EXT-0160 | SHOULD | Stock | inventory, warehouse | Transfert — Création et paramétrage | `TransferCountIT#interSiteTransferIsShippedFefoReceivedAndATransitLossIsPostedWithItsReason` | PASS |
| EXT-0161 | MUST | Stock | inventory, warehouse | Transfert — Contrôle et validation | `TransferCountIT#interSiteTransferIsShippedFefoReceivedAndATransitLossIsPostedWithItsReason` | PASS |
| EXT-0162 | MUST | Stock | inventory, warehouse | Transfert — Historique et traçabilité | `TransferCountIT#interSiteTransferIsShippedFefoReceivedAndATransitLossIsPostedWithItsReason` | PASS |
| EXT-0163 | MUST | Stock | inventory, warehouse | Inventaire — Création et paramétrage | `TransferCountIT#blindCycleCountIsValidatedByAnotherUserAndTheDifferenceIsPosted` | PASS |
| EXT-0164 | SHOULD | Stock | inventory, warehouse | Inventaire — Contrôle et validation | `TransferCountIT#blindCycleCountIsValidatedByAnotherUserAndTheDifferenceIsPosted` | PASS |
| EXT-0165 | MUST | Stock | inventory, warehouse | Inventaire — Historique et traçabilité | `TransferCountIT#blindCycleCountIsValidatedByAnotherUserAndTheDifferenceIsPosted` | PASS |
| EXT-0166 | MUST | Stock | inventory, warehouse | Ajustement — Création et paramétrage | `TransferCountIT#blindCycleCountIsValidatedByAnotherUserAndTheDifferenceIsPosted` | PASS |
| EXT-0167 | MUST | Stock | inventory, warehouse | Ajustement — Contrôle et validation | `TransferCountIT#blindCycleCountIsValidatedByAnotherUserAndTheDifferenceIsPosted` | PASS |
| EXT-0168 | SHOULD | Stock | inventory, warehouse | Ajustement — Historique et traçabilité | `TransferCountIT#blindCycleCountIsValidatedByAnotherUserAndTheDifferenceIsPosted` | PASS |
| EXT-0169 | MUST | Stock | inventory, warehouse | Valorisation — Création et paramétrage | `StockLedgerIT#openingStockImportIsPostedAndIdempotent` (partiel) | PARTIAL |
| EXT-0170 | MUST | Stock | inventory, warehouse | Valorisation — Contrôle et validation | `StockLedgerIT#openingStockImportIsPostedAndIdempotent` (partiel) | PARTIAL |
| EXT-0171 | MUST | Stock | inventory, warehouse | Valorisation — Historique et traçabilité | — | NOT_COVERED |
| EXT-0172 | SHOULD | Stock | inventory, warehouse | Péremption — Création et paramétrage | `LotQualityIT#lotsCloseToExpiryAreListedAndExpiredLotsAreNotAllocatable` | PASS |
| EXT-0173 | MUST | Stock | inventory, warehouse | Péremption — Contrôle et validation | `LotQualityIT#lotsCloseToExpiryAreListedAndExpiredLotsAreNotAllocatable` | PASS |
| EXT-0174 | MUST | Stock | inventory, warehouse | Péremption — Historique et traçabilité | — | NOT_COVERED |
| EXT-0175 | MUST | Stock | inventory, warehouse | Traçabilité — Création et paramétrage | `LotQualityIT#lotTraceShowsOriginMovementsAndDownstreamDocumentsAndScrapAboveThresholdIsReservedToDirection` | PASS |
| EXT-0176 | SHOULD | Stock | inventory, warehouse | Traçabilité — Contrôle et validation | `LotQualityIT#lotTraceShowsOriginMovementsAndDownstreamDocumentsAndScrapAboveThresholdIsReservedToDirection` | PASS |
| EXT-0177 | MUST | Stock | inventory, warehouse | Traçabilité — Historique et traçabilité | `LotQualityIT#lotTraceShowsOriginMovementsAndDownstreamDocumentsAndScrapAboveThresholdIsReservedToDirection` | PASS |
| EXT-0178 | MUST | Stock | inventory, warehouse | Historique — Création et paramétrage | `StockLedgerIT#purchaseReceiptCreatesQuarantinedDualUnitLotReleasedByQualityAndValuedLikeTheLedger` | PASS |
| EXT-0179 | MUST | Stock | inventory, warehouse | Historique — Contrôle et validation | `StockLedgerIT#purchaseReceiptCreatesQuarantinedDualUnitLotReleasedByQualityAndValuedLikeTheLedger` | PASS |
| EXT-0180 | SHOULD | Stock | inventory, warehouse | Historique — Historique et traçabilité | — | NOT_COVERED |
| EXT-0181 | MUST | Production | production, planning, livestock | Nomenclature — Création et paramétrage | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0182 | MUST | Production | production, planning, livestock | Nomenclature — Contrôle et validation | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0183 | SHOULD | Production | production, planning, livestock | Nomenclature — Historique et traçabilité | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0184 | MUST | Production | production, planning, livestock | Gamme — Création et paramétrage | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0185 | MUST | Production | production, planning, livestock | Gamme — Contrôle et validation | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0186 | MUST | Production | production, planning, livestock | Gamme — Historique et traçabilité | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0187 | SHOULD | Production | production, planning, livestock | OF — Création et paramétrage | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0188 | MUST | Production | production, planning, livestock | OF — Contrôle et validation | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0189 | MUST | Production | production, planning, livestock | OF — Historique et traçabilité | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0190 | MUST | Production | production, planning, livestock | Planification — Création et paramétrage | `PlanningIT#mrpProposesMakeOrdersCapacityOverloadNeedsAMotivatedOverrideAndSchedulingIsFinite` | PASS |
| EXT-0191 | SHOULD | Production | production, planning, livestock | Planification — Contrôle et validation | `PlanningIT#mrpProposesMakeOrdersCapacityOverloadNeedsAMotivatedOverrideAndSchedulingIsFinite` | PASS |
| EXT-0192 | MUST | Production | production, planning, livestock | Planification — Historique et traçabilité | `PlanningIT#mrpProposesMakeOrdersCapacityOverloadNeedsAMotivatedOverrideAndSchedulingIsFinite` | PASS |
| EXT-0193 | MUST | Production | production, planning, livestock | Réservation — Création et paramétrage | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0194 | MUST | Production | production, planning, livestock | Réservation — Contrôle et validation | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0195 | SHOULD | Production | production, planning, livestock | Réservation — Historique et traçabilité | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0196 | MUST | Production | production, planning, livestock | Consommation — Création et paramétrage | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0197 | MUST | Production | production, planning, livestock | Consommation — Contrôle et validation | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0198 | MUST | Production | production, planning, livestock | Consommation — Historique et traçabilité | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0199 | SHOULD | Production | production, planning, livestock | Déclaration — Création et paramétrage | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0200 | MUST | Production | production, planning, livestock | Déclaration — Contrôle et validation | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0201 | MUST | Production | production, planning, livestock | Déclaration — Historique et traçabilité | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0202 | MUST | Production | production, planning, livestock | Rendement — Création et paramétrage | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0203 | SHOULD | Production | production, planning, livestock | Rendement — Contrôle et validation | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0204 | MUST | Production | production, planning, livestock | Rendement — Historique et traçabilité | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0205 | MUST | Production | production, planning, livestock | Rebut — Création et paramétrage | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0206 | MUST | Production | production, planning, livestock | Rebut — Contrôle et validation | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0207 | SHOULD | Production | production, planning, livestock | Rebut — Historique et traçabilité | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0208 | MUST | Production | production, planning, livestock | Sous-produit — Création et paramétrage | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0209 | MUST | Production | production, planning, livestock | Sous-produit — Contrôle et validation | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0210 | MUST | Production | production, planning, livestock | Sous-produit — Historique et traçabilité | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0211 | SHOULD | Production | production, planning, livestock | Traçabilité — Création et paramétrage | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0212 | MUST | Production | production, planning, livestock | Traçabilité — Contrôle et validation | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0213 | MUST | Production | production, planning, livestock | Traçabilité — Historique et traçabilité | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0214 | MUST | Production | production, planning, livestock | Coût — Création et paramétrage | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0215 | SHOULD | Production | production, planning, livestock | Coût — Contrôle et validation | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0216 | MUST | Production | production, planning, livestock | Coût — Historique et traçabilité | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0217 | MUST | Production | production, planning, livestock | Encours — Création et paramétrage | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0218 | MUST | Production | production, planning, livestock | Encours — Contrôle et validation | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0219 | SHOULD | Production | production, planning, livestock | Encours — Historique et traçabilité | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0220 | MUST | Production | production, planning, livestock | Qualité — Création et paramétrage | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0221 | MUST | Production | production, planning, livestock | Qualité — Contrôle et validation | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0222 | MUST | Production | production, planning, livestock | Qualité — Historique et traçabilité | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0223 | SHOULD | Production | production, planning, livestock | Clôture OF — Création et paramétrage | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0224 | MUST | Production | production, planning, livestock | Clôture OF — Contrôle et validation | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0225 | MUST | Production | production, planning, livestock | Clôture OF — Historique et traçabilité | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance` | PASS |
| EXT-0226 | MUST | Qualité | quality, coldchain | Plan contrôle — Création et paramétrage | `QualityIT#receiptInspectionFollowsThePlanWithCalibratedInstrumentsAndGatesTheRelease` | PASS |
| EXT-0227 | SHOULD | Qualité | quality, coldchain | Plan contrôle — Contrôle et validation | `QualityIT#receiptInspectionFollowsThePlanWithCalibratedInstrumentsAndGatesTheRelease` | PASS |
| EXT-0228 | MUST | Qualité | quality, coldchain | Plan contrôle — Historique et traçabilité | `QualityIT#receiptInspectionFollowsThePlanWithCalibratedInstrumentsAndGatesTheRelease` | PASS |
| EXT-0229 | MUST | Qualité | quality, coldchain | Échantillonnage — Création et paramétrage | `QualityIT#receiptInspectionFollowsThePlanWithCalibratedInstrumentsAndGatesTheRelease` | PASS |
| EXT-0230 | MUST | Qualité | quality, coldchain | Échantillonnage — Contrôle et validation | `QualityIT#receiptInspectionFollowsThePlanWithCalibratedInstrumentsAndGatesTheRelease` | PASS |
| EXT-0231 | SHOULD | Qualité | quality, coldchain | Échantillonnage — Historique et traçabilité | `QualityIT#receiptInspectionFollowsThePlanWithCalibratedInstrumentsAndGatesTheRelease` | PASS |
| EXT-0232 | MUST | Qualité | quality, coldchain | Résultat — Création et paramétrage | `QualityIT#receiptInspectionFollowsThePlanWithCalibratedInstrumentsAndGatesTheRelease` | PASS |
| EXT-0233 | MUST | Qualité | quality, coldchain | Résultat — Contrôle et validation | `QualityIT#receiptInspectionFollowsThePlanWithCalibratedInstrumentsAndGatesTheRelease` | PASS |
| EXT-0234 | MUST | Qualité | quality, coldchain | Résultat — Historique et traçabilité | `QualityIT#receiptInspectionFollowsThePlanWithCalibratedInstrumentsAndGatesTheRelease` | PASS |
| EXT-0235 | SHOULD | Qualité | quality, coldchain | Libération — Création et paramétrage | `QualityIT#receiptInspectionFollowsThePlanWithCalibratedInstrumentsAndGatesTheRelease` | PASS |
| EXT-0236 | MUST | Qualité | quality, coldchain | Libération — Contrôle et validation | `QualityIT#receiptInspectionFollowsThePlanWithCalibratedInstrumentsAndGatesTheRelease` | PASS |
| EXT-0237 | MUST | Qualité | quality, coldchain | Libération — Historique et traçabilité | `QualityIT#receiptInspectionFollowsThePlanWithCalibratedInstrumentsAndGatesTheRelease` | PASS |
| EXT-0238 | MUST | Qualité | quality, coldchain | Blocage — Création et paramétrage | `QualityIT#nonConformityIsolatesTheLotItsFateIsDecidedByAnotherUserAndTheCapaIsCheckedForEffectiveness` | PASS |
| EXT-0239 | SHOULD | Qualité | quality, coldchain | Blocage — Contrôle et validation | `QualityIT#nonConformityIsolatesTheLotItsFateIsDecidedByAnotherUserAndTheCapaIsCheckedForEffectiveness` | PASS |
| EXT-0240 | MUST | Qualité | quality, coldchain | Blocage — Historique et traçabilité | `QualityIT#nonConformityIsolatesTheLotItsFateIsDecidedByAnotherUserAndTheCapaIsCheckedForEffectiveness` | PASS |
| EXT-0241 | MUST | Qualité | quality, coldchain | NC — Création et paramétrage | `QualityIT#nonConformityIsolatesTheLotItsFateIsDecidedByAnotherUserAndTheCapaIsCheckedForEffectiveness`<br>`QualityIT#scrapIsValidatedByManagementControlThenByTheDirectionAboveTheThresholdAndPosted` | PASS |
| EXT-0242 | MUST | Qualité | quality, coldchain | NC — Contrôle et validation | `QualityIT#nonConformityIsolatesTheLotItsFateIsDecidedByAnotherUserAndTheCapaIsCheckedForEffectiveness`<br>`QualityIT#scrapIsValidatedByManagementControlThenByTheDirectionAboveTheThresholdAndPosted` | PASS |
| EXT-0243 | SHOULD | Qualité | quality, coldchain | NC — Historique et traçabilité | `QualityIT#nonConformityIsolatesTheLotItsFateIsDecidedByAnotherUserAndTheCapaIsCheckedForEffectiveness` | PASS |
| EXT-0244 | MUST | Qualité | quality, coldchain | CAPA — Création et paramétrage | `QualityIT#nonConformityIsolatesTheLotItsFateIsDecidedByAnotherUserAndTheCapaIsCheckedForEffectiveness` | PASS |
| EXT-0245 | MUST | Qualité | quality, coldchain | CAPA — Contrôle et validation | `QualityIT#nonConformityIsolatesTheLotItsFateIsDecidedByAnotherUserAndTheCapaIsCheckedForEffectiveness` | PASS |
| EXT-0246 | MUST | Qualité | quality, coldchain | CAPA — Historique et traçabilité | `QualityIT#nonConformityIsolatesTheLotItsFateIsDecidedByAnotherUserAndTheCapaIsCheckedForEffectiveness` | PASS |
| EXT-0247 | SHOULD | Qualité | quality, coldchain | Audit — Création et paramétrage | `QualityIT#auditFindingsGetCorrectiveActionsAndTheAuditClosesWithEvidenceOnly` | PASS |
| EXT-0248 | MUST | Qualité | quality, coldchain | Audit — Contrôle et validation | `QualityIT#auditFindingsGetCorrectiveActionsAndTheAuditClosesWithEvidenceOnly` | PASS |
| EXT-0249 | MUST | Qualité | quality, coldchain | Audit — Historique et traçabilité | `QualityIT#auditFindingsGetCorrectiveActionsAndTheAuditClosesWithEvidenceOnly` | PASS |
| EXT-0250 | MUST | Qualité | quality, coldchain | Traçabilité — Création et paramétrage | `QualityIT#nonConformityIsolatesTheLotItsFateIsDecidedByAnotherUserAndTheCapaIsCheckedForEffectiveness` | PASS |
| EXT-0251 | SHOULD | Qualité | quality, coldchain | Traçabilité — Contrôle et validation | `QualityIT#nonConformityIsolatesTheLotItsFateIsDecidedByAnotherUserAndTheCapaIsCheckedForEffectiveness` | PASS |
| EXT-0252 | MUST | Qualité | quality, coldchain | Traçabilité — Historique et traçabilité | `QualityIT#nonConformityIsolatesTheLotItsFateIsDecidedByAnotherUserAndTheCapaIsCheckedForEffectiveness` | PASS |
| EXT-0253 | MUST | Qualité | quality, coldchain | HACCP — Création et paramétrage | `QualityIT#haccpDeviationOpensANonConformityAndRecordsAreVerifiedByQuality` | PASS |
| EXT-0254 | MUST | Qualité | quality, coldchain | HACCP — Contrôle et validation | `QualityIT#haccpDeviationOpensANonConformityAndRecordsAreVerifiedByQuality` | PASS |
| EXT-0255 | SHOULD | Qualité | quality, coldchain | HACCP — Historique et traçabilité | `QualityIT#haccpDeviationOpensANonConformityAndRecordsAreVerifiedByQuality` | PASS |
| EXT-0256 | MUST | Qualité | quality, coldchain | Documents — Création et paramétrage | `QualityIT#auditFindingsGetCorrectiveActionsAndTheAuditClosesWithEvidenceOnly` | PASS |
| EXT-0257 | MUST | Qualité | quality, coldchain | Documents — Contrôle et validation | `QualityIT#auditFindingsGetCorrectiveActionsAndTheAuditClosesWithEvidenceOnly` | PASS |
| EXT-0258 | MUST | Qualité | quality, coldchain | Documents — Historique et traçabilité | `QualityIT#auditFindingsGetCorrectiveActionsAndTheAuditClosesWithEvidenceOnly` | PASS |
| EXT-0259 | SHOULD | Qualité | quality, coldchain | Alertes — Création et paramétrage | `ColdChainIT#confirmedExcursionBlocksTheStoredLotsOpensANonConformityAndIsAcknowledgedByQuality` (partiel)<br>`QualityIT#haccpDeviationOpensANonConformityAndRecordsAreVerifiedByQuality` | PASS |
| EXT-0260 | MUST | Qualité | quality, coldchain | Alertes — Contrôle et validation | `ColdChainIT#confirmedExcursionBlocksTheStoredLotsOpensANonConformityAndIsAcknowledgedByQuality` (partiel)<br>`QualityIT#haccpDeviationOpensANonConformityAndRecordsAreVerifiedByQuality` | PASS |
| EXT-0261 | MUST | Qualité | quality, coldchain | Alertes — Historique et traçabilité | `ColdChainIT#confirmedExcursionBlocksTheStoredLotsOpensANonConformityAndIsAcknowledgedByQuality` (partiel)<br>`QualityIT#haccpDeviationOpensANonConformityAndRecordsAreVerifiedByQuality` | PASS |
| EXT-0262 | MUST | Qualité | quality, coldchain | Historique — Création et paramétrage | `QualityIT#haccpDeviationOpensANonConformityAndRecordsAreVerifiedByQuality` | PASS |
| EXT-0263 | SHOULD | Qualité | quality, coldchain | Historique — Contrôle et validation | `QualityIT#haccpDeviationOpensANonConformityAndRecordsAreVerifiedByQuality` | PASS |
| EXT-0264 | MUST | Qualité | quality, coldchain | Historique — Historique et traçabilité | `QualityIT#haccpDeviationOpensANonConformityAndRecordsAreVerifiedByQuality` | PASS |
| EXT-0265 | MUST | Qualité | quality, coldchain | KPI — Création et paramétrage | `QualityIT#haccpDeviationOpensANonConformityAndRecordsAreVerifiedByQuality` | PASS |
| EXT-0266 | MUST | Qualité | quality, coldchain | KPI — Contrôle et validation | `QualityIT#haccpDeviationOpensANonConformityAndRecordsAreVerifiedByQuality` | PASS |
| EXT-0267 | SHOULD | Qualité | quality, coldchain | KPI — Historique et traçabilité | `QualityIT#haccpDeviationOpensANonConformityAndRecordsAreVerifiedByQuality` | PASS |
| EXT-0268 | MUST | Maintenance | maintenance | Équipement — Création et paramétrage | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0269 | MUST | Maintenance | maintenance | Équipement — Contrôle et validation | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0270 | MUST | Maintenance | maintenance | Équipement — Historique et traçabilité | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0271 | SHOULD | Maintenance | maintenance | Arborescence — Création et paramétrage | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0272 | MUST | Maintenance | maintenance | Arborescence — Contrôle et validation | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0273 | MUST | Maintenance | maintenance | Arborescence — Historique et traçabilité | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0274 | MUST | Maintenance | maintenance | Criticité — Création et paramétrage | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0275 | SHOULD | Maintenance | maintenance | Criticité — Contrôle et validation | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0276 | MUST | Maintenance | maintenance | Criticité — Historique et traçabilité | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0277 | MUST | Maintenance | maintenance | Compteur — Création et paramétrage | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0278 | MUST | Maintenance | maintenance | Compteur — Contrôle et validation | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0279 | SHOULD | Maintenance | maintenance | Compteur — Historique et traçabilité | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0280 | MUST | Maintenance | maintenance | Préventif — Création et paramétrage | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0281 | MUST | Maintenance | maintenance | Préventif — Contrôle et validation | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0282 | MUST | Maintenance | maintenance | Préventif — Historique et traçabilité | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0283 | SHOULD | Maintenance | maintenance | Correctif — Création et paramétrage | `MaintenanceIT#correctiveRequestBecomesAWorkOrderWithContractorServicesAndFeedsMttrAndMtbf` | PASS |
| EXT-0284 | MUST | Maintenance | maintenance | Correctif — Contrôle et validation | `MaintenanceIT#correctiveRequestBecomesAWorkOrderWithContractorServicesAndFeedsMttrAndMtbf` | PASS |
| EXT-0285 | MUST | Maintenance | maintenance | Correctif — Historique et traçabilité | `MaintenanceIT#correctiveRequestBecomesAWorkOrderWithContractorServicesAndFeedsMttrAndMtbf` | PASS |
| EXT-0286 | MUST | Maintenance | maintenance | OT — Création et paramétrage | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0287 | SHOULD | Maintenance | maintenance | OT — Contrôle et validation | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0288 | MUST | Maintenance | maintenance | OT — Historique et traçabilité | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0289 | MUST | Maintenance | maintenance | Planning — Création et paramétrage | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0290 | MUST | Maintenance | maintenance | Planning — Contrôle et validation | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0291 | SHOULD | Maintenance | maintenance | Planning — Historique et traçabilité | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0292 | MUST | Maintenance | maintenance | Pièce — Création et paramétrage | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0293 | MUST | Maintenance | maintenance | Pièce — Contrôle et validation | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0294 | MUST | Maintenance | maintenance | Pièce — Historique et traçabilité | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0295 | SHOULD | Maintenance | maintenance | Prestataire — Création et paramétrage | `MaintenanceIT#correctiveRequestBecomesAWorkOrderWithContractorServicesAndFeedsMttrAndMtbf` | PASS |
| EXT-0296 | MUST | Maintenance | maintenance | Prestataire — Contrôle et validation | `MaintenanceIT#correctiveRequestBecomesAWorkOrderWithContractorServicesAndFeedsMttrAndMtbf` | PASS |
| EXT-0297 | MUST | Maintenance | maintenance | Prestataire — Historique et traçabilité | `MaintenanceIT#correctiveRequestBecomesAWorkOrderWithContractorServicesAndFeedsMttrAndMtbf` | PASS |
| EXT-0298 | MUST | Maintenance | maintenance | Coût — Création et paramétrage | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0299 | SHOULD | Maintenance | maintenance | Coût — Contrôle et validation | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0300 | MUST | Maintenance | maintenance | Coût — Historique et traçabilité | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing` | PASS |
| EXT-0301 | MUST | Maintenance | maintenance | MTBF — Création et paramétrage | `MaintenanceIT#correctiveRequestBecomesAWorkOrderWithContractorServicesAndFeedsMttrAndMtbf` | PASS |
| EXT-0302 | MUST | Maintenance | maintenance | MTBF — Contrôle et validation | `MaintenanceIT#correctiveRequestBecomesAWorkOrderWithContractorServicesAndFeedsMttrAndMtbf` | PASS |
| EXT-0303 | SHOULD | Maintenance | maintenance | MTBF — Historique et traçabilité | `MaintenanceIT#correctiveRequestBecomesAWorkOrderWithContractorServicesAndFeedsMttrAndMtbf` | PASS |
| EXT-0304 | MUST | Maintenance | maintenance | MTTR — Création et paramétrage | `MaintenanceIT#correctiveRequestBecomesAWorkOrderWithContractorServicesAndFeedsMttrAndMtbf` | PASS |
| EXT-0305 | MUST | Maintenance | maintenance | MTTR — Contrôle et validation | `MaintenanceIT#correctiveRequestBecomesAWorkOrderWithContractorServicesAndFeedsMttrAndMtbf` | PASS |
| EXT-0306 | MUST | Maintenance | maintenance | MTTR — Historique et traçabilité | `MaintenanceIT#correctiveRequestBecomesAWorkOrderWithContractorServicesAndFeedsMttrAndMtbf` | PASS |
| EXT-0307 | SHOULD | Maintenance | maintenance | Arrêt — Création et paramétrage | `MaintenanceIT#correctiveRequestBecomesAWorkOrderWithContractorServicesAndFeedsMttrAndMtbf` | PASS |
| EXT-0308 | MUST | Maintenance | maintenance | Arrêt — Contrôle et validation | `MaintenanceIT#correctiveRequestBecomesAWorkOrderWithContractorServicesAndFeedsMttrAndMtbf` | PASS |
| EXT-0309 | MUST | Maintenance | maintenance | Arrêt — Historique et traçabilité | `MaintenanceIT#correctiveRequestBecomesAWorkOrderWithContractorServicesAndFeedsMttrAndMtbf` | PASS |
| EXT-0310 | MUST | Maintenance | maintenance | Historique — Création et paramétrage | `MaintenanceIT#correctiveRequestBecomesAWorkOrderWithContractorServicesAndFeedsMttrAndMtbf` | PASS |
| EXT-0311 | SHOULD | Maintenance | maintenance | Historique — Contrôle et validation | `MaintenanceIT#correctiveRequestBecomesAWorkOrderWithContractorServicesAndFeedsMttrAndMtbf` | PASS |
| EXT-0312 | MUST | Maintenance | maintenance | Historique — Historique et traçabilité | `MaintenanceIT#correctiveRequestBecomesAWorkOrderWithContractorServicesAndFeedsMttrAndMtbf` | PASS |
| EXT-0313 | MUST | RH | hr, payroll, expenses | Salarié — Création et paramétrage | — | NOT_COVERED |
| EXT-0314 | MUST | RH | hr, payroll, expenses | Salarié — Contrôle et validation | — | NOT_COVERED |
| EXT-0315 | MUST | RH | hr, payroll, expenses | Salarié — Historique et traçabilité | — | NOT_COVERED |
| EXT-0316 | MUST | RH | hr, payroll, expenses | Poste — Création et paramétrage | — | NOT_COVERED |
| EXT-0317 | MUST | RH | hr, payroll, expenses | Poste — Contrôle et validation | — | NOT_COVERED |
| EXT-0318 | MUST | RH | hr, payroll, expenses | Poste — Historique et traçabilité | — | NOT_COVERED |
| EXT-0319 | SHOULD | RH | hr, payroll, expenses | Organisation — Création et paramétrage | — | NOT_COVERED |
| EXT-0320 | MUST | RH | hr, payroll, expenses | Organisation — Contrôle et validation | — | NOT_COVERED |
| EXT-0321 | MUST | RH | hr, payroll, expenses | Organisation — Historique et traçabilité | — | NOT_COVERED |
| EXT-0322 | MUST | RH | hr, payroll, expenses | Contrat — Création et paramétrage | — | NOT_COVERED |
| EXT-0323 | SHOULD | RH | hr, payroll, expenses | Contrat — Contrôle et validation | — | NOT_COVERED |
| EXT-0324 | MUST | RH | hr, payroll, expenses | Contrat — Historique et traçabilité | — | NOT_COVERED |
| EXT-0325 | MUST | RH | hr, payroll, expenses | Congé — Création et paramétrage | — | NOT_COVERED |
| EXT-0326 | MUST | RH | hr, payroll, expenses | Congé — Contrôle et validation | — | NOT_COVERED |
| EXT-0327 | SHOULD | RH | hr, payroll, expenses | Congé — Historique et traçabilité | — | NOT_COVERED |
| EXT-0328 | MUST | RH | hr, payroll, expenses | Absence — Création et paramétrage | — | NOT_COVERED |
| EXT-0329 | MUST | RH | hr, payroll, expenses | Absence — Contrôle et validation | — | NOT_COVERED |
| EXT-0330 | MUST | RH | hr, payroll, expenses | Absence — Historique et traçabilité | — | NOT_COVERED |
| EXT-0331 | SHOULD | RH | hr, payroll, expenses | Formation — Création et paramétrage | — | NOT_COVERED |
| EXT-0332 | MUST | RH | hr, payroll, expenses | Formation — Contrôle et validation | — | NOT_COVERED |
| EXT-0333 | MUST | RH | hr, payroll, expenses | Formation — Historique et traçabilité | — | NOT_COVERED |
| EXT-0334 | MUST | RH | hr, payroll, expenses | Compétence — Création et paramétrage | — | NOT_COVERED |
| EXT-0335 | SHOULD | RH | hr, payroll, expenses | Compétence — Contrôle et validation | — | NOT_COVERED |
| EXT-0336 | MUST | RH | hr, payroll, expenses | Compétence — Historique et traçabilité | — | NOT_COVERED |
| EXT-0337 | MUST | RH | hr, payroll, expenses | Habilitation — Création et paramétrage | — | NOT_COVERED |
| EXT-0338 | MUST | RH | hr, payroll, expenses | Habilitation — Contrôle et validation | — | NOT_COVERED |
| EXT-0339 | SHOULD | RH | hr, payroll, expenses | Habilitation — Historique et traçabilité | — | NOT_COVERED |
| EXT-0340 | MUST | RH | hr, payroll, expenses | Évaluation — Création et paramétrage | — | NOT_COVERED |
| EXT-0341 | MUST | RH | hr, payroll, expenses | Évaluation — Contrôle et validation | — | NOT_COVERED |
| EXT-0342 | MUST | RH | hr, payroll, expenses | Évaluation — Historique et traçabilité | — | NOT_COVERED |
| EXT-0343 | SHOULD | RH | hr, payroll, expenses | Carrière — Création et paramétrage | — | NOT_COVERED |
| EXT-0344 | MUST | RH | hr, payroll, expenses | Carrière — Contrôle et validation | — | NOT_COVERED |
| EXT-0345 | MUST | RH | hr, payroll, expenses | Carrière — Historique et traçabilité | — | NOT_COVERED |
| EXT-0346 | MUST | RH | hr, payroll, expenses | Document — Création et paramétrage | — | NOT_COVERED |
| EXT-0347 | SHOULD | RH | hr, payroll, expenses | Document — Contrôle et validation | — | NOT_COVERED |
| EXT-0348 | MUST | RH | hr, payroll, expenses | Document — Historique et traçabilité | — | NOT_COVERED |
| EXT-0349 | MUST | RH | hr, payroll, expenses | Workflow — Création et paramétrage | — | NOT_COVERED |
| EXT-0350 | MUST | RH | hr, payroll, expenses | Workflow — Contrôle et validation | — | NOT_COVERED |
| EXT-0351 | SHOULD | RH | hr, payroll, expenses | Workflow — Historique et traçabilité | — | NOT_COVERED |
| EXT-0352 | MUST | RH | hr, payroll, expenses | Reporting — Création et paramétrage | — | NOT_COVERED |
| EXT-0353 | MUST | RH | hr, payroll, expenses | Reporting — Contrôle et validation | — | NOT_COVERED |
| EXT-0354 | MUST | RH | hr, payroll, expenses | Reporting — Historique et traçabilité | — | NOT_COVERED |
| EXT-0355 | SHOULD | BI | bi | DG — Création et paramétrage | — | NOT_COVERED |
| EXT-0356 | MUST | BI | bi | DG — Contrôle et validation | — | NOT_COVERED |
| EXT-0357 | MUST | BI | bi | DG — Historique et traçabilité | — | NOT_COVERED |
| EXT-0358 | MUST | BI | bi | Finance — Création et paramétrage | — | NOT_COVERED |
| EXT-0359 | SHOULD | BI | bi | Finance — Contrôle et validation | — | NOT_COVERED |
| EXT-0360 | MUST | BI | bi | Finance — Historique et traçabilité | — | NOT_COVERED |
| EXT-0361 | MUST | BI | bi | Commercial — Création et paramétrage | — | NOT_COVERED |
| EXT-0362 | MUST | BI | bi | Commercial — Contrôle et validation | — | NOT_COVERED |
| EXT-0363 | SHOULD | BI | bi | Commercial — Historique et traçabilité | — | NOT_COVERED |
| EXT-0364 | MUST | BI | bi | Production — Création et paramétrage | — | NOT_COVERED |
| EXT-0365 | MUST | BI | bi | Production — Contrôle et validation | — | NOT_COVERED |
| EXT-0366 | MUST | BI | bi | Production — Historique et traçabilité | — | NOT_COVERED |
| EXT-0367 | SHOULD | BI | bi | WMS — Création et paramétrage | `WarehouseIT#pickListIsAllocatedFefoPickedByScanControlledByAnotherUserAndShippedWithItsCostPosted` | PASS |
| EXT-0368 | MUST | BI | bi | WMS — Contrôle et validation | — | NOT_COVERED |
| EXT-0369 | MUST | BI | bi | WMS — Historique et traçabilité | — | NOT_COVERED |
| EXT-0370 | MUST | BI | bi | Qualité — Création et paramétrage | — | NOT_COVERED |
| EXT-0371 | SHOULD | BI | bi | Qualité — Contrôle et validation | — | NOT_COVERED |
| EXT-0372 | MUST | BI | bi | Qualité — Historique et traçabilité | — | NOT_COVERED |
| EXT-0373 | MUST | BI | bi | Maintenance — Création et paramétrage | — | NOT_COVERED |
| EXT-0374 | MUST | BI | bi | Maintenance — Contrôle et validation | — | NOT_COVERED |
| EXT-0375 | SHOULD | BI | bi | Maintenance — Historique et traçabilité | — | NOT_COVERED |
| EXT-0376 | MUST | BI | bi | RH — Création et paramétrage | — | NOT_COVERED |
| EXT-0377 | MUST | BI | bi | RH — Contrôle et validation | — | NOT_COVERED |
| EXT-0378 | MUST | BI | bi | RH — Historique et traçabilité | — | NOT_COVERED |
| EXT-0379 | SHOULD | BI | bi | Drill-down — Création et paramétrage | — | NOT_COVERED |
| EXT-0380 | MUST | BI | bi | Drill-down — Contrôle et validation | — | NOT_COVERED |
| EXT-0381 | MUST | BI | bi | Drill-down — Historique et traçabilité | — | NOT_COVERED |
| EXT-0382 | MUST | BI | bi | Alertes — Création et paramétrage | — | NOT_COVERED |
| EXT-0383 | SHOULD | BI | bi | Alertes — Contrôle et validation | — | NOT_COVERED |
| EXT-0384 | MUST | BI | bi | Alertes — Historique et traçabilité | — | NOT_COVERED |
| EXT-0385 | MUST | BI | bi | Exports — Création et paramétrage | — | NOT_COVERED |
| EXT-0386 | MUST | BI | bi | Exports — Contrôle et validation | — | NOT_COVERED |
| EXT-0387 | SHOULD | BI | bi | Exports — Historique et traçabilité | — | NOT_COVERED |
| EXT-0388 | MUST | BI | bi | Historisation — Création et paramétrage | — | NOT_COVERED |
| EXT-0389 | MUST | BI | bi | Historisation — Contrôle et validation | — | NOT_COVERED |
| EXT-0390 | MUST | BI | bi | Historisation — Historique et traçabilité | — | NOT_COVERED |
| EXT-0391 | SHOULD | BI | bi | Sécurité — Création et paramétrage | — | NOT_COVERED |
| EXT-0392 | MUST | BI | bi | Sécurité — Contrôle et validation | — | NOT_COVERED |
| EXT-0393 | MUST | BI | bi | Sécurité — Historique et traçabilité | — | NOT_COVERED |
| EXT-0394 | MUST | BI | bi | Data model — Création et paramétrage | — | NOT_COVERED |
| EXT-0395 | SHOULD | BI | bi | Data model — Contrôle et validation | — | NOT_COVERED |
| EXT-0396 | MUST | BI | bi | Data model — Historique et traçabilité | — | NOT_COVERED |
| EXT-0397 | MUST | BI | bi | Performance — Création et paramétrage | — | NOT_COVERED |
| EXT-0398 | MUST | BI | bi | Performance — Contrôle et validation | — | NOT_COVERED |
| EXT-0399 | SHOULD | BI | bi | Performance — Historique et traçabilité | — | NOT_COVERED |
| EXT-0400 | MUST | DSI | platform, integration | Utilisateur — Création et paramétrage | `IamIT#expiredUsersAndAssignmentsGrantNothing` | PASS |
| EXT-0401 | MUST | DSI | platform, integration | Utilisateur — Contrôle et validation | `IamIT#expiredUsersAndAssignmentsGrantNothing` | PASS |
| EXT-0402 | MUST | DSI | platform, integration | Utilisateur — Historique et traçabilité | `IamIT#accessReviewCampaignRevokesAndProducesMinutes` | PASS |
| EXT-0403 | SHOULD | DSI | platform, integration | Rôle — Création et paramétrage | `IamIT#rbacGrantsOnlyTheRolePermissions` | PASS |
| EXT-0404 | MUST | DSI | platform, integration | Rôle — Contrôle et validation | `IamIT#assignmentsAreLimitedToTheirPerimeter` (partiel)<br>`IamIT#blockingConflictNeedsOverrideApprovedByAnotherSecurityAdmin`<br>`IamIT#everyDeliveredRoleIsFreeOfBlockingConflictsOnItsOwn`<br>`IamIT#executionSodRefusesSameActor`<br>`IamIT#rbacGrantsOnlyTheRolePermissions`<br>`IamIT#sodBlocksIncompatibleRoleAtAssignment`<br>`IamIT#ssoRolesInConflictAreNotImportedAtFirstLogin`<br>`WorkflowIT#requesterCannotApproveTheirOwnRequestEvenWithTheRole`<br>`[~D09] [~EXT-0404] a blocking SoD conflict is shown and assignment is disabled` (partiel) | PASS |
| EXT-0405 | MUST | DSI | platform, integration | Rôle — Historique et traçabilité | `IamIT#accessReviewCampaignRevokesAndProducesMinutes`<br>`IamIT#blockingConflictNeedsOverrideApprovedByAnotherSecurityAdmin` | PASS |
| EXT-0406 | MUST | DSI | platform, integration | SSO — Création et paramétrage | — | NOT_COVERED |
| EXT-0407 | SHOULD | DSI | platform, integration | SSO — Contrôle et validation | — | NOT_COVERED |
| EXT-0408 | MUST | DSI | platform, integration | SSO — Historique et traçabilité | — | NOT_COVERED |
| EXT-0409 | MUST | DSI | platform, integration | MFA — Création et paramétrage | — | NOT_COVERED |
| EXT-0410 | MUST | DSI | platform, integration | MFA — Contrôle et validation | — | NOT_COVERED |
| EXT-0411 | SHOULD | DSI | platform, integration | MFA — Historique et traçabilité | — | NOT_COVERED |
| EXT-0412 | MUST | DSI | platform, integration | Audit — Création et paramétrage | `AuditChainIT#everyEntryIsChainedAndTheChainVerifies` | PASS |
| EXT-0413 | MUST | DSI | platform, integration | Audit — Contrôle et validation | `AuditChainIT#auditLogIsAppendOnly`<br>`AuditChainIT#tamperingByADatabaseAdministratorIsDetected` | PASS |
| EXT-0414 | MUST | DSI | platform, integration | Audit — Historique et traçabilité | `AuditChainIT#everyEntryIsChainedAndTheChainVerifies`<br>`[~SCE-040] [~EXT-0414] the audit log is searchable and its hash chain verifies` (partiel) | PASS |
| EXT-0415 | SHOULD | DSI | platform, integration | API — Création et paramétrage | `ErpApplicationIT#exportsOpenApiDocument` (partiel) | PARTIAL |
| EXT-0416 | MUST | DSI | platform, integration | API — Contrôle et validation | `KeycloakSsoIT#demoUserLogsInThroughKeycloakAndApiMapsAnnexGRole` (partiel)<br>`KeycloakSsoIT#tamperedTokenIsRejected` (partiel)<br>`KeycloakRoleConverterTest#mapsRealmAndClientRolesToAuthorities` (partiel)<br>`PlatformWebIT#apiRejectsAnonymousCalls` (partiel)<br>`PlatformWebIT#meReturnsTokenIdentityAndRoles` (partiel)<br>`[~EXT-0416] anonymous visitor is redirected to Keycloak and signs in` (partiel) | PARTIAL |
| EXT-0417 | MUST | DSI | platform, integration | API — Historique et traçabilité | — | NOT_COVERED |
| EXT-0418 | MUST | DSI | platform, integration | Monitoring — Création et paramétrage | `ErpApplicationIT#exposesPrometheusMetrics` (partiel)<br>`PlatformWebIT#healthAndPrometheusAreExposed` (partiel) | PARTIAL |
| EXT-0419 | SHOULD | DSI | platform, integration | Monitoring — Contrôle et validation | — | NOT_COVERED |
| EXT-0420 | MUST | DSI | platform, integration | Monitoring — Historique et traçabilité | — | NOT_COVERED |
| EXT-0421 | MUST | DSI | platform, integration | Backup — Création et paramétrage | — | NOT_COVERED |
| EXT-0422 | MUST | DSI | platform, integration | Backup — Contrôle et validation | — | NOT_COVERED |
| EXT-0423 | SHOULD | DSI | platform, integration | Backup — Historique et traçabilité | — | NOT_COVERED |
| EXT-0424 | MUST | DSI | platform, integration | PRA — Création et paramétrage | — | NOT_COVERED |
| EXT-0425 | MUST | DSI | platform, integration | PRA — Contrôle et validation | — | NOT_COVERED |
| EXT-0426 | MUST | DSI | platform, integration | PRA — Historique et traçabilité | — | NOT_COVERED |
| EXT-0427 | SHOULD | DSI | platform, integration | Environnements — Création et paramétrage | — | NOT_COVERED |
| EXT-0428 | MUST | DSI | platform, integration | Environnements — Contrôle et validation | `TransportIT#signedPackageShowsADiffAndRefusesTampering` (partiel) | PARTIAL |
| EXT-0429 | MUST | DSI | platform, integration | Environnements — Historique et traçabilité | — | NOT_COVERED |
| EXT-0430 | MUST | DSI | platform, integration | Transport — Création et paramétrage | `LogisticsIT#tripDeliversWithProofAndAColdChainBreakBlocksClosingUntilQualityAcknowledges`<br>`TransportIT#signedPackageShowsADiffAndRefusesTampering` | PASS |
| EXT-0431 | SHOULD | DSI | platform, integration | Transport — Contrôle et validation | `LogisticsIT#tripDeliversWithProofAndAColdChainBreakBlocksClosingUntilQualityAcknowledges`<br>`TransportIT#signedPackageShowsADiffAndRefusesTampering` | PASS |
| EXT-0432 | MUST | DSI | platform, integration | Transport — Historique et traçabilité | `LogisticsIT#tripDeliversWithProofAndAColdChainBreakBlocksClosingUntilQualityAcknowledges`<br>`TransportIT#signedPackageShowsADiffAndRefusesTampering` | PASS |
| EXT-0433 | MUST | DSI | platform, integration | Versioning — Création et paramétrage | — | NOT_COVERED |
| EXT-0434 | MUST | DSI | platform, integration | Versioning — Contrôle et validation | — | NOT_COVERED |
| EXT-0435 | SHOULD | DSI | platform, integration | Versioning — Historique et traçabilité | — | NOT_COVERED |
| EXT-0436 | MUST | DSI | platform, integration | Support — Création et paramétrage | `HelpdeskIT#ticketsFollowSlaEscalationAndStatistics` | PASS |
| EXT-0437 | MUST | DSI | platform, integration | Support — Contrôle et validation | `HelpdeskIT#ticketsFollowSlaEscalationAndStatistics` | PASS |
| EXT-0438 | MUST | DSI | platform, integration | Support — Historique et traçabilité | `HelpdeskIT#ticketsFollowSlaEscalationAndStatistics` | PASS |
| EXT-0439 | SHOULD | DSI | platform, integration | Réversibilité — Création et paramétrage | `MasterdataImportIT#itemMigrationFileWithRejectionsIsIdempotent` (partiel)<br>`ImportIT#simulationValidatesWithoutPersistingAndCommitIsIdempotent` (partiel) | PARTIAL |
| EXT-0440 | MUST | DSI | platform, integration | Réversibilité — Contrôle et validation | — | NOT_COVERED |
| EXT-0441 | MUST | DSI | platform, integration | Réversibilité — Historique et traçabilité | — | NOT_COVERED |
| EXT-0442 | MUST | DSI | platform, integration | Documentation — Création et paramétrage | `ErpApplicationIT#exportsOpenApiDocument` (partiel)<br>`ModularityTest#modulesRespectTheirBoundaries` (partiel)<br>`ModularityTest#writesModuleDocumentation` (partiel) | PARTIAL |
| EXT-0443 | SHOULD | DSI | platform, integration | Documentation — Contrôle et validation | — | NOT_COVERED |
| EXT-0444 | MUST | DSI | platform, integration | Documentation — Historique et traçabilité | — | NOT_COVERED |
| SCE-001 | MUST | Achats | purchasing, importtransit, supplierportal | Créer une DA, appliquer le seuil d'approbation, transformer en commande. | `WorkflowIT#smallAmountOnlyNeedsTheManager` (partiel)<br>`WorkflowIT#thresholdsAddTheDfcThenTheDg` (partiel)<br>`ProcureToPayIT#pci0RequisitionNeedsCostCentreJustificationAndSpecifications`<br>`ProcureToPayIT#requisitionApprovedOrderedReceivedInTwoDeliveriesInvoicedAndPosted`<br>`[D01] [SCE-001] [SCE-003] [SCE-004] requisition, approval, order, partial receipts, invoice exception and BAP` | PASS |
| SCE-002 | MUST | Achats | purchasing, importtransit, supplierportal | Sélectionner fournisseurs, comparer offres, enregistrer décision. | `ProcureToPayIT#pci2ConsultationNeedsThreeQuotesAboveThresholdAndADecision`<br>`[SCE-002] consultation with three quotes, comparison and motivated award` | PASS |
| SCE-003 | MUST | Achats | purchasing, importtransit, supplierportal | Réceptionner une partie, conserver le reliquat et suivre l'engagement. | `ProcureToPayIT#requisitionApprovedOrderedReceivedInTwoDeliveriesInvoicedAndPosted`<br>`[D01] [SCE-001] [SCE-003] [SCE-004] requisition, approval, order, partial receipts, invoice exception and BAP` | PASS |
| SCE-004 | MUST | Achats | purchasing, importtransit, supplierportal | Comparer commande, réception et facture; traiter un écart. | `ProcureToPayIT#pci5ExceptionAcceptedByAnotherUserWithAReason`<br>`ProcureToPayIT#pci5PriceDeviationAboveThresholdBlocksTheBapUntilAcceptedOrCredited`<br>`[D01] [SCE-001] [SCE-003] [SCE-004] requisition, approval, order, partial receipts, invoice exception and BAP` | PASS |
| SCE-005 | MUST | Finance | finance, budget, assets, tax, consolidation | Contrôler les données, comptabiliser et générer l'échéancier. | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected`<br>`[D02] [SCE-005] [SCE-006] [SCE-009] [SCE-011] order with discount approval, FEFO preparation, trip with proof of delivery, invoice, credit note and lettered receipt` | PASS |
| SCE-006 | MUST | Finance | finance, budget, assets, tax, consolidation | Enregistrer un règlement, lettrer et analyser le solde. | `OrderToCashIT#orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected`<br>`[D02] [SCE-005] [SCE-006] [SCE-009] [SCE-011] order with discount approval, FEFO preparation, trip with proof of delivery, invoice, credit note and lettered receipt` | PASS |
| SCE-007 | MUST | Finance | finance, budget, assets, tax, consolidation | Contrôler les écritures, anomalies et états avant clôture. | — | NOT_COVERED |
| SCE-008 | MUST | Trésorerie | treasury | Importer relevé, rapprocher automatiquement puis traiter exceptions. | `TreasuryIT#supplierPaymentIsDoubleSignedExecutedLetteredAndReconciled`<br>`[D07] [SCE-008] [~TRS-018] invoice, double-signed payment, statement import, reconciliation and reporting` | PASS |
| SCE-009 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Appliquer une grille tarifaire et un workflow de remise. | `OrderToCashIT#priceIsTheListPriceAndADiscountAboveTheGridNeedsSalesManagement`<br>`[D02] [SCE-005] [SCE-006] [SCE-009] [SCE-011] order with discount approval, FEFO preparation, trip with proof of delivery, invoice, credit note and lettered receipt` | PASS |
| SCE-010 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Gérer disponibilité, allocation et reliquat. | `OrderToCashIT#shortageCreatesABackorderAllocatedWhenStockArrives` | PASS |
| SCE-011 | MUST | Commercial | sales, crm, pos, logistics, customerportal | Créer un avoir avec justification et impact comptable. | `OrderToCashIT#creditNoteIsJustifiedValidatedByAnotherUserAndPosted`<br>`[D02] [SCE-005] [SCE-006] [SCE-009] [SCE-011] order with discount approval, FEFO preparation, trip with proof of delivery, invoice, credit note and lettered receipt` | PASS |
| SCE-012 | MUST | CRM | CRM | Créer, qualifier, planifier activités et convertir en client. | `CrmIT#opportunityIsQualifiedWorkedAndConvertedIntoACustomerValidatedByTheDataOwner`<br>`[SCE-012] opportunity qualified, worked and converted into a customer pending data-owner validation` | PASS |
| SCE-013 | MUST | Stocks | Stocks | Créer, expédier, réceptionner et tracer le transfert. | `TransferCountIT#interSiteTransferIsShippedFefoReceivedAndATransitLossIsPostedWithItsReason` | PASS |
| SCE-014 | MUST | Stocks | Stocks | Sélectionner emplacements, compter, analyser écarts et valider. | `TransferCountIT#blindCycleCountIsValidatedByAnotherUserAndTheDifferenceIsPosted`<br>`[SCE-014] [~SCE-022] [~STK-059] blind cycle count validated by the controller with the difference posted` | PASS |
| SCE-015 | MUST | Stocks | Stocks | Bloquer un lot qualité et empêcher son allocation. | `LotQualityIT#blockedLotLeavesItsAllocationsAndReleaseNeedsTwoDistinctQualityValidators`<br>`[D03] [SCE-015] [SCE-016] [SCE-018] [SCE-019] [SCE-020] [~SCE-017] opening stock, blocked lot, expiry, FEFO picking by scan, blind control, shipment and lot trace` | PASS |
| SCE-016 | MUST | Stocks | Stocks | Identifier les lots proches DLC et déclencher des alertes. | `LotQualityIT#lotsCloseToExpiryAreListedAndExpiredLotsAreNotAllocatable`<br>`[D03] [SCE-015] [SCE-016] [SCE-018] [SCE-019] [SCE-020] [~SCE-017] opening stock, blocked lot, expiry, FEFO picking by scan, blind control, shipment and lot trace` | PASS |
| SCE-017 | MUST | Entrepôt | warehouse | Réceptionner lot, contrôler, étiqueter et adresser. | `StockLedgerIT#purchaseReceiptCreatesQuarantinedDualUnitLotReleasedByQualityAndValuedLikeTheLedger` (partiel)<br>`WarehouseIT#receivedLotGetsAPutawayTaskToACompatibleColdRoomConfirmedByScanAndALabel`<br>`Gs1Test#ssccCheckDigitAndElementStringFollowGs1` (partiel)<br>`[D03] [SCE-015] [SCE-016] [SCE-018] [SCE-019] [SCE-020] [~SCE-017] opening stock, blocked lot, expiry, FEFO picking by scan, blind control, shipment and lot trace` (partiel) | PASS |
| SCE-018 | MUST | WMS (si connecté à l’ERP) | WMS (si connecté à l’ERP) | Préparer une commande en respectant la DLC et les règles FEFO. | `StockLedgerIT#allocationFollowsFefoAndIssuingALaterLotWithoutReservationIsRefused`<br>`WarehouseIT#pickListIsAllocatedFefoPickedByScanControlledByAnotherUserAndShippedWithItsCostPosted`<br>`[D03] [SCE-015] [SCE-016] [SCE-018] [SCE-019] [SCE-020] [~SCE-017] opening stock, blocked lot, expiry, FEFO picking by scan, blind control, shipment and lot trace` | PASS |
| SCE-019 | MUST | WMS (si connecté à l’ERP) | WMS (si connecté à l’ERP) | Scanner emplacement, article, lot et quantité puis confirmer. | `WarehouseIT#pickListIsAllocatedFefoPickedByScanControlledByAnotherUserAndShippedWithItsCostPosted`<br>`[D03] [SCE-015] [SCE-016] [SCE-018] [SCE-019] [SCE-020] [~SCE-017] opening stock, blocked lot, expiry, FEFO picking by scan, blind control, shipment and lot trace` | PASS |
| SCE-020 | MUST | WMS (si connecté à l’ERP) | WMS (si connecté à l’ERP) | Comparer préparation et colis avant expédition. | `WarehouseIT#pickListIsAllocatedFefoPickedByScanControlledByAnotherUserAndShippedWithItsCostPosted`<br>`[D03] [SCE-015] [SCE-016] [SCE-018] [SCE-019] [SCE-020] [~SCE-017] opening stock, blocked lot, expiry, FEFO picking by scan, blind control, shipment and lot trace` | PASS |
| SCE-021 | MUST | WMS (si connecté à l’ERP) | WMS (si connecté à l’ERP) | Réceptionner une marchandise destinée à une expédition immédiate. | `WarehouseIT#crossDockedGoodsAreShippedFromTheReceivingDockWithoutPutaway` | PASS |
| SCE-022 | MUST | Entrepôt | warehouse | Compter via terminal et synchroniser les écarts. | `TransferCountIT#annualCountSynchronisedFromMobileIsIdempotentAndLargeDifferencesNeedTheDirection`<br>`[SCE-014] [~SCE-022] [~STK-059] blind cycle count validated by the controller with the difference posted` (partiel) | PASS |
| SCE-023 | MUST | Production | production, planning, livestock | Créer OF, réserver composants et lancer production. | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance`<br>`[D04] [SCE-023] [SCE-024] [SCE-026] cutting order launched, consumed by lot, declared with scrap, in quarantine and closed with its yield` | PASS |
| SCE-024 | MUST | Production | production, planning, livestock | Déclarer quantités, lots, pertes et temps. | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance`<br>`[D04] [SCE-023] [SCE-024] [SCE-026] cutting order launched, consumed by lot, declared with scrap, in quarantine and closed with its yield` | PASS |
| SCE-025 | MUST | Production | production, planning, livestock | Retrouver matières utilisées à partir d'un lot fini et inversement. | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance`<br>`[~PRO-093] [~SCE-025] tagged animals bought, inspected fit and slaughtered into a traceable carcass lot` (partiel) | PASS |
| SCE-026 | MUST | Production | production, planning, livestock | Comparer standard et réel et expliquer les écarts. | `ProductionOrderIT#cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance`<br>`[D04] [SCE-023] [SCE-024] [SCE-026] cutting order launched, consumed by lot, declared with scrap, in quarantine and closed with its yield` | PASS |
| SCE-027 | MUST | Qualité | quality, coldchain | Appliquer plan de contrôle et décider libération/blocage. | `QualityIT#receiptInspectionFollowsThePlanWithCalibratedInstrumentsAndGatesTheRelease`<br>`[D05] [SCE-028] [~SCE-027] lot blocked, controlled, NC with rework and CAPA, recontrolled and released by double validation` (partiel) | PASS |
| SCE-028 | MUST | Qualité | quality, coldchain | Créer NC, analyser cause, affecter action et clôturer. | `QualityIT#nonConformityIsolatesTheLotItsFateIsDecidedByAnotherUserAndTheCapaIsCheckedForEffectiveness`<br>`[D05] [SCE-028] [~SCE-027] lot blocked, controlled, NC with rework and CAPA, recontrolled and released by double validation` | PASS |
| SCE-029 | MUST | Qualité | quality, coldchain | Planifier audit, constats, actions et preuves. | `QualityIT#auditFindingsGetCorrectiveActionsAndTheAuditClosesWithEvidenceOnly`<br>`[~SCE-029] audit with a major finding, its corrective action and evidence, closed by quality` (partiel) | PASS |
| SCE-030 | MUST | Maintenance | maintenance | Générer OT selon calendrier ou compteur. | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing`<br>`[D06] [SCE-030] [SCE-032] counter-based preventive work order, part reserved and issued by the store, permit, acceptance, closing and costs` | PASS |
| SCE-031 | MUST | Maintenance | maintenance | Créer demande, diagnostiquer, intervenir, clôturer et analyser. | `MaintenanceIT#correctiveRequestBecomesAWorkOrderWithContractorServicesAndFeedsMttrAndMtbf`<br>`[SCE-031] corrective request with the equipment down, converted by maintenance, diagnosed, repaired and accepted` | PASS |
| SCE-032 | MUST | Maintenance | maintenance | Réserver une pièce, consommer, valoriser et réapprovisionner. | `MaintenanceIT#preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing`<br>`[D06] [SCE-030] [SCE-032] counter-based preventive work order, part reserved and issued by the store, permit, acceptance, closing and costs` | PASS |
| SCE-033 | MUST | RH | hr, payroll, expenses | Demander, approuver, décompter et reporter. | — | NOT_COVERED |
| SCE-034 | MUST | RH | hr, payroll, expenses | Identifier besoin, planifier session, enregistrer présence et évaluation. | — | NOT_COVERED |
| SCE-035 | MUST | RH | hr, payroll, expenses | Associer compétences au poste et identifier écarts. | — | NOT_COVERED |
| SCE-036 | MUST | BI | bi | Présenter KPI, filtres, drill-down et export. | — | NOT_COVERED |
| SCE-037 | MUST | BI | bi | Analyser valeur, rotation, péremption et écarts. | — | NOT_COVERED |
| SCE-038 | MUST | BI | bi | Analyser rendement, volumes, rebuts et arrêts. | — | NOT_COVERED |
| SCE-039 | MUST | BI | bi | Analyser préventif, MTBF, MTTR et coûts. | — | NOT_COVERED |
| SCE-040 | MUST | DSI | platform, integration | Créer compte, rôle, durée et tracer validation. | `[~SCE-040] [~EXT-0414] the audit log is searchable and its hash chain verifies` (partiel) | NOT_RUN |
| SCE-041 | MUST | DSI | platform, integration | Extraire droits, identifier conflits et valider corrections. | `IamIT#accessReviewCampaignRevokesAndProducesMinutes` | PASS |
| SCE-042 | MUST | DSI | platform, integration | Détecter erreur, journaliser, alerter et rejouer si possible. | — | NOT_COVERED |
