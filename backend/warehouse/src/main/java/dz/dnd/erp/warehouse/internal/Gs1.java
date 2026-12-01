package dz.dnd.erp.warehouse.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** GS1 helpers: SSCC check digit, GS1-128 element strings and a Code 128 (subset B, FNC1) encoder. */
final class Gs1 {

  /** Code 128 bar/space widths of the symbol values 0..106 (106 = stop, 7 elements). */
  static final String[] PATTERNS = {"212222", "222122", "222221", "121223", "121322", "131222", "122213", "122312",
    "132212", "221213", "221312", "231212", "112232", "122132", "122231", "113222", "123122", "123221", "223211",
    "221132", "221231", "213212", "223112", "312131", "311222", "321122", "321221", "312212", "322112", "322211",
    "212123", "212321", "232121", "111323", "131123", "131321", "112313", "132113", "132311", "211313", "231113",
    "231311", "112133", "112331", "132131", "113123", "113321", "133121", "313121", "211331", "231131", "213113",
    "213311", "213131", "311123", "311321", "331121", "312113", "312311", "332111", "314111", "221411", "431111",
    "111224", "111422", "121124", "121421", "141122", "141221", "112214", "112412", "122114", "122411", "142112",
    "142211", "241211", "221114", "413111", "241112", "134111", "111242", "121142", "121241", "114212", "124112",
    "124211", "411212", "421112", "421211", "212141", "214121", "412121", "111143", "111341", "131141", "114113",
    "114311", "411113", "411311", "113141", "114131", "311141", "411131", "211412", "211214", "211232", "2331112"};

  static final int START_B = 104;
  static final int FNC1 = 102;
  static final int STOP = 106;
  /** Marker of the FNC1 separator inside an element string. */
  static final char GS = '\u001d';

  private Gs1() {
  }

  /** GS1 mod-10 check digit of a numeric string (weights 3,1 from the right). */
  static int checkDigit(String digits) {
    int sum = 0;
    for (int i = 0; i < digits.length(); i++) {
      int d = digits.charAt(digits.length() - 1 - i) - '0';
      sum += i % 2 == 0 ? d * 3 : d;
    }
    return (10 - sum % 10) % 10;
  }

  /** 18-digit SSCC: extension digit + company prefix + serial reference + check digit. */
  static String sscc(String extension, String companyPrefix, long serial) {
    String prefix = (extension + companyPrefix).replaceAll("\\D", "");
    int serialLength = 17 - prefix.length();
    if (serialLength < 1) {
      throw new IllegalArgumentException("GS1 company prefix too long");
    }
    String s = String.format("%0" + serialLength + "d", serial % (long) Math.pow(10, serialLength));
    String body = prefix + s;
    return body + checkDigit(body);
  }

  /**
   * Element string: (00) SSCC, (17) expiry, (3103) net weight, (240) item code, (10) lot — fixed-length
   * fields first, variable-length fields separated by FNC1 (GS).
   */
  static String elementString(String sscc, LocalDate expiry, BigDecimal netWeight, String itemCode, String lot) {
    StringBuilder b = new StringBuilder("00").append(sscc);
    if (expiry != null) {
      b.append("17").append(String.format("%02d%02d%02d", expiry.getYear() % 100, expiry.getMonthValue(),
          expiry.getDayOfMonth()));
    }
    if (netWeight != null && netWeight.signum() > 0) {
      long grams = netWeight.setScale(3, RoundingMode.HALF_UP).movePointRight(3).longValueExact();
      b.append("3103").append(String.format("%06d", Math.min(grams, 999_999)));
    }
    boolean lotPresent = lot != null && !lot.isBlank() && !"-".equals(lot);
    if (itemCode != null) {
      b.append("240").append(ascii(itemCode, 30));
      if (lotPresent) {
        b.append(GS);
      }
    }
    if (lotPresent) {
      b.append("10").append(ascii(lot, 20));
    }
    return b.toString();
  }

  /** Human readable form with the AIs in parentheses. */
  static String humanReadable(String element) {
    StringBuilder out = new StringBuilder();
    int i = 0;
    while (i < element.length()) {
      if (element.charAt(i) == GS) {
        i++;
        continue;
      }
      String ai;
      int len;
      if (element.startsWith("00", i)) {
        ai = "00";
        len = 18;
      } else if (element.startsWith("17", i)) {
        ai = "17";
        len = 6;
      } else if (element.startsWith("3103", i)) {
        ai = "3103";
        len = 6;
      } else {
        ai = element.startsWith("240", i) ? "240" : element.substring(i, Math.min(i + 2, element.length()));
        int end = element.indexOf(GS, i);
        len = (end < 0 ? element.length() : end) - i - ai.length();
      }
      int start = i + ai.length();
      out.append('(').append(ai).append(')').append(element, start, Math.min(start + len, element.length()));
      i = start + len;
    }
    return out.toString();
  }

  private static String ascii(String s, int max) {
    String clean = s.replaceAll("[^\\x21-\\x7E]", "");
    return clean.length() > max ? clean.substring(0, max) : clean;
  }

  /** Code 128 symbol values (start B, FNC1, data, check, stop) of a GS1 element string. */
  static List<Integer> code128(String element) {
    List<Integer> values = new ArrayList<>();
    values.add(START_B);
    values.add(FNC1);
    for (char c : element.toCharArray()) {
      values.add(c == GS ? FNC1 : c - 32);
    }
    int sum = values.get(0);
    for (int i = 1; i < values.size(); i++) {
      sum += values.get(i) * i;
    }
    values.add(sum % 103);
    values.add(STOP);
    return values;
  }

  /** Module widths (bar, space, bar, …) of the symbol. */
  static List<Integer> modules(List<Integer> values) {
    List<Integer> widths = new ArrayList<>();
    for (int v : values) {
      for (char c : PATTERNS[v].toCharArray()) {
        widths.add(c - '0');
      }
    }
    return widths;
  }
}
