package dz.dnd.erp.demo;

/** Domain events of the tests (captured by the outbound interfaces as {@code demo.<Name>}). */
public final class DemoEvents {

  private DemoEvents() {
  }

  public record Shipped(String number, String customer) {
  }
}
