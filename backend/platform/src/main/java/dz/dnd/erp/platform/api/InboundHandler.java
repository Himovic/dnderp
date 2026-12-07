package dz.dnd.erp.platform.api;

import java.util.List;
import java.util.UUID;

/**
 * SPI of the inbound interfaces: a business module processes the messages received for a handler key (WMS scans,
 * payroll elements from the HRIS, bank statements…). The integration module journals the message, calls the handler
 * in its own transaction with the permissions of the caller, and keeps the message for detection and replay.
 */
public interface InboundHandler {

  /** Handler keys offered in the interface sheet (for the selection list). */
  List<String> handlerKeys();

  /** True when this handler processes the key configured on the interface (e.g. {@code import:item}). */
  boolean supports(String handlerKey);

  /** Permission required to send this message (checked before processing). */
  String requiredPermission(String handlerKey);

  /**
   * Processes the JSON payload; returns the business reference created or updated. A {@link BusinessException}
   * rejects the message (status FAILED, kept for correction and replay).
   */
  String handle(String handlerKey, UUID companyId, String payloadJson);
}
