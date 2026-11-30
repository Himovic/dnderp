package dz.dnd.erp.platform.persistence;

/**
 * Declares the PostgreSQL schema owned by a business module. Every module registers one bean of this
 * type; migrations are read from {@code classpath:db/migration/<schema>} and applied in {@code order}.
 * A module never reads or writes another module's schema (verified by ArchUnit).
 */
public record ModuleSchema(String schema, int order) {

  public ModuleSchema {
    if (schema == null || !schema.matches("[a-z][a-z0-9_]{1,62}")) {
      throw new IllegalArgumentException("Invalid schema name: " + schema);
    }
  }

  public String migrationLocation() {
    return "classpath:db/migration/" + schema;
  }
}
