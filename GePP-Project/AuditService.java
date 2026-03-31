package in.gov.gepp.service;

import in.gov.gepp.model.AuditLog;
import java.util.List;

/**
 * Audit trail service as mandated by CVC guidelines.
 * @author Sunita.R (NIC/Security)
 */
public interface AuditService {
    void log(AuditLog entry);
    List<AuditLog> getRecentActivity(int limit);
    List<AuditLog> findByUser(Long userId);
    List<AuditLog> findByAction(String action);
}
