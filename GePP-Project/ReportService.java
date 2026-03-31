package in.gov.gepp.service;

/**
 * Report generation service using JasperReports.
 * @author Arun.M (NIC/e-Gov)
 */
public interface ReportService {
    byte[] generateTenderReport(Long tenderId, String format);
    byte[] generateVendorReport(String role, String format);
    byte[] generateMISReport(String fromDate, String toDate);
}
