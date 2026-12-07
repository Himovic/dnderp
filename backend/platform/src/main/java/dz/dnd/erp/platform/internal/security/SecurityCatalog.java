package dz.dnd.erp.platform.internal.security;

import dz.dnd.erp.platform.api.ConfigurationCatalog;
import dz.dnd.erp.platform.api.ControlRules.Mode;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Component;

/** Default parameters and control rules of security and operations (phase 12, ADR 0020). */
@Component
class SecurityCatalog implements ConfigurationCatalog {

  @Override
  public List<ParameterDefinition> parameters() {
    return List.of(
        new ParameterDefinition("security.mfa.methods", "STRING", "otp,hwk,swk,mfa,sms",
            "Méthodes d’authentification (claim amr) qui prouvent un second facteur"),
        new ParameterDefinition("security.mfa.acr-values", "STRING", "mfa",
            "Niveaux d’authentification (claim acr) qui prouvent un second facteur"),
        new ParameterDefinition("security.access.max-days", "INTEGER", "365",
            "Durée maximale d’un accès demandé (jours) — tout accès demandé est daté"),
        new ParameterDefinition("ops.backup.retention-days", "INTEGER", "35",
            "Rétention des sauvegardes (jours), appliquée par le job de sauvegarde"),
        new ParameterDefinition("ops.dr.rto-minutes", "INTEGER", "240",
            "Objectif de durée de reprise (RTO, minutes) du PRA"),
        new ParameterDefinition("ops.dr.rpo-minutes", "INTEGER", "1440",
            "Objectif de perte de données maximale (RPO, minutes) du PRA"));
  }

  @Override
  public List<ControlRuleDefinition> controlRules() {
    return List.of(
        new ControlRuleDefinition("SEC_MFA_REQUIRED", Mode.BLOCK, null,
            "Second facteur exigé pour les rôles marqués MFA (BLOCK refuse l’appel, WARN le trace)"),
        new ControlRuleDefinition("OPS_BACKUP_ENCRYPTED", Mode.BLOCK, null,
            "Une sauvegarde non chiffrée est refusée comme sauvegarde valide"),
        new ControlRuleDefinition("OPS_BACKUP_RPO", Mode.BLOCK, new BigDecimal("26"),
            "Âge maximal (heures) de la dernière sauvegarde réussie et vérifiée — au-delà : incident"),
        new ControlRuleDefinition("OPS_DR_TARGETS", Mode.BLOCK, null,
            "Un exercice PRA hors objectifs RTO / RPO ou sans chaîne d’audit intègre ne peut pas être validé"),
        new ControlRuleDefinition("OPS_DEPLOY_DOWNGRADE", Mode.BLOCK, null,
            "Démarrage refusé d’une version applicative antérieure à la dernière déployée dans l’environnement"));
  }
}
