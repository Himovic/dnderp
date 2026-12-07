package dz.dnd.erp.masterdata.internal;

import dz.dnd.erp.platform.api.ConfigurationCatalog;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.PermissionCatalog;
import dz.dnd.erp.platform.api.PermissionDefinition;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** Permissions, parameters and control rules declared by the master data module. */
@Component
class MasterdataCatalogs implements PermissionCatalog, ConfigurationCatalog {

  @Override
  public List<PermissionDefinition> permissions() {
    List<PermissionDefinition> list = new ArrayList<>();
    String[][] resources = {{"item", "Articles"}, {"family", "Familles d'articles"}, {"uom", "Unités"},
      {"partner", "Tiers"}, {"bankaccount", "RIB des tiers"}, {"warehouse", "Entrepôts"},
      {"location", "Zones et emplacements"}, {"governance", "Gouvernance des données"}};
    for (String[] r : resources) {
      list.addAll(PermissionCatalog.crud("masterdata", r[0], r[1]));
    }
    return list;
  }

  @Override
  public List<ParameterDefinition> parameters() {
    return List.of(
        new ParameterDefinition("masterdata.partner.rc.regex", "STRING",
            "^[0-9]{2}/[0-9]{2}-[0-9]{7} ?[A-Z] ?[0-9]{2}$",
            "Format du registre de commerce"),
        new ParameterDefinition("masterdata.partner.nif.regex", "STRING", "^[0-9]{15}([0-9]{5})?$",
            "Format du NIF"),
        new ParameterDefinition("masterdata.partner.nis.regex", "STRING", "^[0-9]{15}$", "Format du NIS"),
        new ParameterDefinition("masterdata.partner.ai.regex", "STRING", "^[0-9]{11}$",
            "Format de l'article d'imposition"),
        new ParameterDefinition("masterdata.partner.legal-ids.required", "BOOLEAN", "true",
            "RC et NIF obligatoires pour les personnes morales clientes/fournisseurs"),
        new ParameterDefinition("masterdata.rib.key-check", "BOOLEAN", "true", "Contrôle de la clé RIB (DZD)"),
        new ParameterDefinition("masterdata.item.duplicate.similarity", "DECIMAL", "0.45",
            "Seuil de similarité des libellés pour la détection de doublons d'articles"),
        new ParameterDefinition("masterdata.partner.duplicate.similarity", "DECIMAL", "0.5",
            "Seuil de similarité des raisons sociales pour la détection de doublons"),
        new ParameterDefinition("masterdata.address.kinds", "STRING", "BILLING,DELIVERY,HEAD_OFFICE,PICKUP",
            "Types d'adresse des tiers"),
        new ParameterDefinition("masterdata.address.wilayas", "STRING",
            dz.dnd.erp.masterdata.internal.partner.PartnerService.WILAYAS,
            "Référentiel des wilayas (ordre = numéro)"),
        new ParameterDefinition("masterdata.address.postal-code.regex", "STRING", "^[0-9]{5}$",
            "Format du code postal (Algérie)"));
  }

  @Override
  public List<ControlRuleDefinition> controlRules() {
    return List.of(new ControlRuleDefinition("MD_DUAL_QTY_TOLERANCE", ControlRules.Mode.BLOCK, BigDecimal.ZERO,
        "Écart entre poids réel et poids nominal × pièces au-delà de la tolérance de l'article"),
        new ControlRuleDefinition("MD_PARTNER_ADDRESS_REQUIRED", ControlRules.Mode.WARN, null,
            "Validation d'un client / fournisseur sans adresse de facturation"));
  }
}
