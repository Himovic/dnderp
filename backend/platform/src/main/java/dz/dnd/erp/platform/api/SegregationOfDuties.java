package dz.dnd.erp.platform.api;

/** Execution-time segregation of duties ("the person who prepared cannot validate"). */
public interface SegregationOfDuties {

  /**
   * Throws {@code SOD_<ruleCode>} when the rule is active and both actors are the same person.
   *
   * @param ruleCode an execution rule code (table {@code sod_execution_rule}), e.g. {@code P2P_INVOICE_BAP}
   */
  void assertDistinct(String ruleCode, String firstActor, String secondActor);
}
