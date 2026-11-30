package dz.dnd.erp.masterdata.internal.partner;

import java.math.BigInteger;

/** Algerian identifiers: format checks are parameterised regexes; the RIB key is computed modulo 97. */
public final class LegalIds {

  private LegalIds() {
  }

  /**
   * Algerian RIB (20 digits = bank 3 + agency 5 + account 10 + key 2):
   * key = 97 - ((bank·agency·account × 100) mod 97).
   */
  public static boolean isValidRib(String rib) {
    if (rib == null) {
      return false;
    }
    String digits = rib.replaceAll("[\\s-]", "");
    if (!digits.matches("\\d{20}")) {
      return false;
    }
    BigInteger body = new BigInteger(digits.substring(0, 18));
    int key = Integer.parseInt(digits.substring(18));
    int expected = 97 - body.multiply(BigInteger.valueOf(100)).mod(BigInteger.valueOf(97)).intValue();
    return key == expected;
  }

  /** Normalises a RIB (digits only). */
  public static String normaliseRib(String rib) {
    return rib == null ? null : rib.replaceAll("[\\s-]", "");
  }

  /** Computes the 2-digit key for an 18-digit RIB body (used by tests and data generators). */
  public static String ribKey(String body18) {
    int key = 97 - new BigInteger(body18).multiply(BigInteger.valueOf(100)).mod(BigInteger.valueOf(97)).intValue();
    return String.format("%02d", key);
  }
}
