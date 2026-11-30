package dz.dnd.erp.testsupport;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Links a test to one or more requirement IDs of {@code docs/requirements/exigences_inalca.csv}
 * (e.g. {@code FIN-001}, {@code EXT-0416}, {@code SCE-040}). Parsed by
 * {@code scripts/traceability.py} to build {@code docs/traceability.md}. Repeatable so that a test can
 * fully cover some requirements and partially cover others.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
@Repeatable(Requirement.List.class)
public @interface Requirement {

  String[] value();

  /**
   * True when the test proves only part of the requirement. A requirement is reported PASS (and
   * "STD" in the compliance export) only once at least one complete (non-partial) test is green.
   */
  boolean partial() default false;

  /** Container of repeated annotations. */
  @Documented
  @Retention(RetentionPolicy.RUNTIME)
  @Target({ElementType.TYPE, ElementType.METHOD})
  @interface List {
    Requirement[] value();
  }
}
