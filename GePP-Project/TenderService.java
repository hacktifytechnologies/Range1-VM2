package in.gov.gepp.service;

import in.gov.gepp.model.Tender;
import java.util.List;

/**
 * Service layer for tender operations.
 * @author Priya.N (NIC/e-Gov)
 */
public interface TenderService {
    List<Tender> findAllActive();
    List<Tender> findByStatus(Tender.TenderStatus status);
    Tender findById(Long id);
    Tender save(Tender tender);
    long countAll();
    long countByStatus(Tender.TenderStatus status);
    List<String> getDistinctDepartments();
    List<String> getDistinctCategories();
    void updateStatus(Long tenderId, Tender.TenderStatus status);
}
