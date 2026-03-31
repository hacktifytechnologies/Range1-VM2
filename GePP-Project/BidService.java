package in.gov.gepp.service;

import in.gov.gepp.model.Bid;
import java.util.List;

/**
 * @author Neha.G (NIC/e-Gov)
 */
public interface BidService {
    Bid findById(Long id);
    List<Bid> findByVendorId(Long vendorId);
    List<Bid> findByTenderId(Long tenderId);
    Bid save(Bid bid);
    long countByTender(Long tenderId);
}
