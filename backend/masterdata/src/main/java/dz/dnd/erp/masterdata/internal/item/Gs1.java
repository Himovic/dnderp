package dz.dnd.erp.masterdata.internal.item;

/** GS1 helpers (GTIN check digit). */
public final class Gs1 {

  private Gs1() {
  }

  /** Validates GTIN-8/12/13/14 with the GS1 mod-10 check digit. */
  public static boolean isValidGtin(String gtin) {
    if (gtin == null || !gtin.matches("\\d{8}|\\d{12,14}")) {
      return false;
    }
    int sum = 0;
    int len = gtin.length();
    for (int i = 0; i < len - 1; i++) {
      int digit = gtin.charAt(len - 2 - i) - '0';
      sum += i % 2 == 0 ? digit * 3 : digit;
    }
    int check = (10 - sum % 10) % 10;
    return check == gtin.charAt(len - 1) - '0';
  }
}
