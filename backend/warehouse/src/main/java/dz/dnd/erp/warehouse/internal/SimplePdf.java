package dz.dnd.erp.warehouse.internal;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Minimal single-page PDF writer (Helvetica text and filled rectangles) for logistic labels. */
final class SimplePdf {

  /** Page size in points (layout coordinates, not amounts). */
  private final int width;
  private final int height;
  private final StringBuilder content = new StringBuilder();

  SimplePdf(int widthPt, int heightPt) {
    this.width = widthPt;
    this.height = heightPt;
  }

  SimplePdf text(double x, double y, double size, boolean bold, String text) {
    content.append(String.format(Locale.ROOT, "BT /%s %.1f Tf %.2f %.2f Td (%s) Tj ET%n", bold ? "F2" : "F1", size, x,
        y, escape(text)));
    return this;
  }

  SimplePdf rect(double x, double y, double w, double h) {
    content.append(String.format(Locale.ROOT, "%.3f %.3f %.3f %.3f re f%n", x, y, w, h));
    return this;
  }

  SimplePdf line(double x1, double y1, double x2, double y2) {
    content.append(String.format(Locale.ROOT, "0.8 w %.2f %.2f m %.2f %.2f l S%n", x1, y1, x2, y2));
    return this;
  }

  private static String escape(String s) {
    StringBuilder b = new StringBuilder();
    for (char c : s.toCharArray()) {
      if (c == '(' || c == ')' || c == '\\') {
        b.append('\\').append(c);
      } else if (c >= 32 && c < 127) {
        b.append(c);
      } else if (c >= 160 && c <= 255) {
        b.append(String.format("\\%03o", (int) c));
      } else {
        b.append('?');
      }
    }
    return b.toString();
  }

  byte[] toBytes() {
    byte[] stream = content.toString().getBytes(StandardCharsets.ISO_8859_1);
    List<String> objects = new ArrayList<>();
    objects.add("<< /Type /Catalog /Pages 2 0 R >>");
    objects.add("<< /Type /Pages /Kids [3 0 R] /Count 1 >>");
    objects.add(String.format(Locale.ROOT, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 %d %d] /Resources << "
        + "/Font << /F1 4 0 R /F2 5 0 R >> >> /Contents 6 0 R >>", width, height));
    objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>");
    objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>");
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    List<Integer> offsets = new ArrayList<>();
    write(out, "%PDF-1.4\n");
    for (int i = 0; i < objects.size(); i++) {
      offsets.add(out.size());
      write(out, (i + 1) + " 0 obj\n" + objects.get(i) + "\nendobj\n");
    }
    offsets.add(out.size());
    write(out, "6 0 obj\n<< /Length " + stream.length + " >>\nstream\n");
    out.writeBytes(stream);
    write(out, "\nendstream\nendobj\n");
    int xref = out.size();
    StringBuilder x = new StringBuilder("xref\n0 7\n0000000000 65535 f \n");
    offsets.forEach(o -> x.append(String.format("%010d 00000 n \n", o)));
    x.append("trailer\n<< /Size 7 /Root 1 0 R >>\nstartxref\n").append(xref).append("\n%%EOF\n");
    write(out, x.toString());
    return out.toByteArray();
  }

  private static void write(ByteArrayOutputStream out, String s) {
    out.writeBytes(s.getBytes(StandardCharsets.ISO_8859_1));
  }
}
