package dz.dnd.erp.platform.internal.exchange;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ImportHandler;
import dz.dnd.erp.platform.internal.common.Actors;
import dz.dnd.erp.platform.internal.common.Errors;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Generic import: line-by-line validation, rejection report, simulation mode (nothing persisted),
 * idempotent reload. Each row runs in its own transaction so a rejected row never blocks the others.
 */
@Service
public class ImportService {

  private final Map<String, ImportHandler> handlers;
  private final ImportJobRepository jobs;
  private final ImportRejectionRepository rejections;
  private final AccessControl access;
  private final AuditTrail audit;
  private final Actors actors;
  private final TransactionTemplate rowTx;
  private final TransactionTemplate jobTx;

  ImportService(List<ImportHandler> handlers, ImportJobRepository jobs, ImportRejectionRepository rejections,
      AccessControl access, AuditTrail audit, Actors actors, PlatformTransactionManager tx) {
    this.handlers = handlers.stream().collect(Collectors.toMap(ImportHandler::objectType, Function.identity()));
    this.jobs = jobs;
    this.rejections = rejections;
    this.access = access;
    this.audit = audit;
    this.actors = actors;
    this.rowTx = new TransactionTemplate(tx);
    this.rowTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.jobTx = new TransactionTemplate(tx);
  }

  public List<String> objectTypes() {
    return handlers.keySet().stream().sorted().toList();
  }

  public ImportHandler handler(String objectType) {
    ImportHandler handler = handlers.get(objectType);
    if (handler == null) {
      throw Errors.notFound("ImportHandler", objectType);
    }
    return handler;
  }

  public ImportJob run(String objectType, String filename, byte[] content, boolean simulation, UUID companyId) {
    access.require("platform:import:create");
    ImportHandler handler = handler(objectType);
    access.require(handler.requiredPermission());
    List<Map<String, String>> rows = TabularReader.read(filename, content);
    List<String> missing = handler.columns().stream().filter(ImportHandler.Column::required)
        .map(ImportHandler.Column::name)
        .filter(c -> !rows.isEmpty() && !rows.get(0).containsKey(c)).toList();
    if (!missing.isEmpty()) {
      throw new BusinessException("IMPORT_MISSING_COLUMNS", String.join(", ", missing));
    }
    ImportJob job = new ImportJob(objectType, filename, simulation ? "SIMULATION" : "COMMIT", sha256(content),
        companyId, actors.current());
    jobTx.executeWithoutResult(s -> jobs.save(job));
    ImportHandler.Context context = new ImportHandler.Context(companyId, simulation, actors.current());
    int line = 1;
    for (Map<String, String> row : rows) {
      line++;
      final int rowNumber = line;
      try {
        ImportHandler.RowOutcome outcome = rowTx.execute(status -> {
          for (ImportHandler.Column c : handler.columns()) {
            if (c.required() && (row.get(c.name()) == null || row.get(c.name()).isBlank())) {
              throw new ImportHandler.RowRejected(c.name(), "Champ obligatoire manquant");
            }
          }
          ImportHandler.RowOutcome result = handler.process(row, context);
          if (simulation) {
            status.setRollbackOnly();
          }
          return result;
        });
        job.count(outcome == null ? "REJECTED" : outcome.name());
      } catch (ImportHandler.RowRejected e) {
        job.count("REJECTED");
        rejections.save(new ImportRejection(job.getId(), rowNumber, e.getField(), e.getMessage(), row.toString()));
      } catch (BusinessException e) {
        job.count("REJECTED");
        rejections.save(new ImportRejection(job.getId(), rowNumber, null,
            e.getCode() + " " + java.util.Arrays.toString(e.getArgs()), row.toString()));
      } catch (org.springframework.dao.DataAccessException | IllegalArgumentException e) {
        job.count("REJECTED");
        rejections.save(new ImportRejection(job.getId(), rowNumber, null, String.valueOf(e.getMessage()),
            row.toString()));
      }
    }
    job.finish();
    jobTx.executeWithoutResult(s -> {
      jobs.save(job);
      audit.record("platform", "ImportJob", job.getId().toString(), job.getMode(), null,
          Map.of("objectType", objectType, "file", filename, "total", job.getTotalRows(),
              "created", job.getCreatedRows(), "updated", job.getUpdatedRows(), "rejected", job.getRejectedRows()),
          null, companyId);
    });
    return job;
  }

  public Page<ImportJob> history(Pageable pageable) {
    access.require("platform:import:read");
    return jobs.findAllByOrderByStartedAtDesc(pageable);
  }

  public List<ImportRejection> rejections(UUID jobId) {
    access.require("platform:import:read");
    return rejections.findByJobIdOrderByRowNumber(jobId);
  }

  private static String sha256(byte[] content) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
