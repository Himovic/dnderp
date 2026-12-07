package dz.dnd.erp.platform.internal.audit;

import dz.dnd.erp.platform.api.Notifications;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.context.annotation.Lazy;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Recomputes the whole hash chain (daily job and on demand). */
@Service
public class AuditVerifier {

  /** Verification outcome. */
  public record Result(boolean valid, long entries, Long firstBrokenSeq, String message) {
  }

  private final JdbcTemplate jdbc;
  private final Notifications notifications;

  AuditVerifier(JdbcTemplate jdbc, @Lazy Notifications notifications) {
    this.jdbc = jdbc;
    this.notifications = notifications;
  }

  @Transactional
  public Result verifyAndRecord() {
    Result result = verify();
    jdbc.update("INSERT INTO platform.audit_verification (id, verified_at, entries, valid, first_broken_seq, message)"
        + " VALUES (?, ?, ?, ?, ?, ?)", UUID.randomUUID(), Timestamp.from(Instant.now()), result.entries(),
        result.valid(), result.firstBrokenSeq(), result.message());
    if (!result.valid()) {
      notifications.notifyRole("SECURITY_ADMIN", "SECURITY", "Journal d'audit altéré",
          result.message(), "/admin/audit");
    }
    return result;
  }

  @Scheduled(cron = "${erp.audit.verification-cron:0 30 2 * * *}", zone = "Africa/Algiers")
  @SchedulerLock(name = "audit-chain-verification", lockAtMostFor = "PT2H")
  public void scheduledVerification() {
    verifyAndRecord();
  }

  /** Streams the chain in order; stops at the first inconsistent entry. */
  @Transactional(readOnly = true)
  public Result verify() {
    return verify(jdbc);
  }

  /** Verifies the chain of any database holding the platform schema (restore tests, EXT-0425). */
  public static Result verify(JdbcTemplate jdbc) {
    final long[] count = {0};
    final String[] previous = {"0".repeat(64)};
    final Long[] broken = {null};
    final String[] message = {"Chaîne d'audit intègre"};
    jdbc.query("""
        SELECT seq, prev_hash, hash,
               platform.audit_hash(prev_hash, id, occurred_at, actor, module, entity_type, entity_id, action,
                                   before_state, after_state, diff, reason) AS expected
        FROM platform.audit_log ORDER BY seq
        """, rs -> {
          if (broken[0] != null) {
            return;
          }
          count[0]++;
          long seq = rs.getLong("seq");
          String prev = rs.getString("prev_hash");
          String hash = rs.getString("hash");
          if (!previous[0].equals(prev)) {
            broken[0] = seq;
            message[0] = "Rupture de chaînage à l'entrée " + seq + " (entrée supprimée ou insérée)";
          } else if (!hash.equals(rs.getString("expected"))) {
            broken[0] = seq;
            message[0] = "Contenu modifié à l'entrée " + seq;
          }
          previous[0] = hash;
        });
    return new Result(broken[0] == null, count[0], broken[0], message[0]);
  }
}
