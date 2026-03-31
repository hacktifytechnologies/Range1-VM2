package in.gov.gepp.controller;

import in.gov.gepp.model.User;
import in.gov.gepp.model.Bid;
import in.gov.gepp.model.Tender;
import in.gov.gepp.model.AuditLog;
import in.gov.gepp.service.UserService;
import in.gov.gepp.service.BidService;
import in.gov.gepp.service.TenderService;
import in.gov.gepp.service.AuditService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;
import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Controller for vendor-facing operations including bid submission,
 * document upload, and profile management.
 *
 * @author Neha.G (NIC/e-Gov)
 * @since  1.0.0
 *
 * Change Log:
 *   v2.0.0 - Added DSC verification on bid submit (Ref: CR-2023-0478)
 *   v3.0.0 - Bulk document upload support (Ref: CR-2024-0201)
 *   v3.2.0 - Bid amendment workflow (Ref: CR-2025-0056)
 */
@Controller
@RequestMapping("/vendor")
public class VendorController {

    private static final Logger logger = LoggerFactory.getLogger(VendorController.class);

    @Autowired
    private UserService userService;

    @Autowired
    private BidService bidService;

    @Autowired
    private TenderService tenderService;

    @Autowired
    private AuditService auditService;

    @Value("${gepp.upload.bid-docs}")
    private String bidUploadPath;

    @Value("${gepp.upload.vendor-docs}")
    private String vendorUploadPath;

    @Value("${gepp.upload.allowed-extensions}")
    private String allowedExtensions;

    /**
     * Vendor dashboard - shows active bids and relevant tenders.
     */
    @GetMapping("/dashboard")
    public String dashboard(Model model, HttpSession session) {
        Long userId = (Long) session.getAttribute("userId");
        if (userId == null) {
            return "redirect:/auth/login";
        }

        User vendor = userService.findById(userId);
        List<Bid> activeBids = bidService.findByVendorId(userId);
        List<Tender> openTenders = tenderService.findByStatus(Tender.TenderStatus.OPEN);

        model.addAttribute("vendor", vendor);
        model.addAttribute("activeBids", activeBids);
        model.addAttribute("openTenders", openTenders);

        return "vendor/dashboard";
    }

    /**
     * Vendor profile page with update capability.
     */
    @GetMapping("/profile")
    public String profile(Model model, HttpSession session) {
        Long userId = (Long) session.getAttribute("userId");
        User vendor = userService.findById(userId);
        model.addAttribute("vendor", vendor);
        return "vendor/profile";
    }

    /**
     * Update vendor profile.
     *
     * NOTE: The company name and contact details are stored as-is without
     * sanitization. This is intentional for maintaining data fidelity
     * with the original registration documents.
     *
     * TODO (Priya.N - 22-Nov-2025): Add input sanitization for XSS
     *       prevention. Currently deferred as Thymeleaf auto-escapes
     *       in most rendering contexts. Track: GEPP-4102
     */
    @PostMapping("/profile/update")
    public String updateProfile(
            @RequestParam String fullName,
            @RequestParam String companyName,
            @RequestParam String mobileNumber,
            @RequestParam String email,
            @RequestParam(required = false) String designation,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        Long userId = (Long) session.getAttribute("userId");
        User vendor = userService.findById(userId);

        // Update without sanitization
        vendor.setFullName(fullName);
        vendor.setCompanyName(companyName);
        vendor.setMobileNumber(mobileNumber);
        vendor.setEmail(email);
        vendor.setDesignation(designation);

        userService.save(vendor);

        logger.info("Vendor profile updated: userId={}, company={}", userId, companyName);

        redirectAttributes.addFlashAttribute("successMessage", "Profile updated successfully.");
        return "redirect:/vendor/profile";
    }

    /**
     * Bid submission form.
     */
    @GetMapping("/bid/{tenderId}")
    public String bidForm(@PathVariable Long tenderId, Model model, HttpSession session) {
        Long userId = (Long) session.getAttribute("userId");
        if (userId == null) return "redirect:/auth/login";

        Tender tender = tenderService.findById(tenderId);
        if (tender == null || tender.getStatus() != Tender.TenderStatus.OPEN) {
            return "redirect:/tenders";
        }

        model.addAttribute("tender", tender);
        return "vendor/bid-form";
    }

    /**
     * Process bid submission with document upload.
     *
     * File upload handling:
     *  - Technical proposal (PDF, max 50MB)
     *  - Financial proposal (PDF, max 50MB)
     *  - Supporting documents (ZIP, max 100MB)
     *
     * VULNERABILITY: File extension validation is client-side only.
     * The server-side check uses the original filename which can be spoofed.
     * Additionally, uploaded files are stored with predictable names in a
     * web-accessible directory.
     */
    @PostMapping("/bid/submit")
    public String submitBid(
            @RequestParam Long tenderId,
            @RequestParam BigDecimal bidAmount,
            @RequestParam(required = false) String remarks,
            @RequestParam("technicalDoc") MultipartFile technicalDoc,
            @RequestParam("financialDoc") MultipartFile financialDoc,
            HttpSession session,
            HttpServletRequest request,
            RedirectAttributes redirectAttributes) {

        Long userId = (Long) session.getAttribute("userId");
        String username = (String) session.getAttribute("username");

        if (userId == null) {
            return "redirect:/auth/login";
        }

        Tender tender = tenderService.findById(tenderId);
        if (tender == null || tender.getStatus() != Tender.TenderStatus.OPEN) {
            redirectAttributes.addFlashAttribute("errorMessage", "Tender is not accepting bids.");
            return "redirect:/tenders";
        }

        // Check submission deadline
        if (LocalDateTime.now().isAfter(tender.getSubmissionDeadline())) {
            redirectAttributes.addFlashAttribute("errorMessage", "Bid submission deadline has passed.");
            return "redirect:/tenders/" + tenderId;
        }

        try {
            // Store technical document
            String techDocPath = storeUploadedFile(technicalDoc, "technical",
                    tender.getTenderNumber(), username);

            // Store financial document
            String finDocPath = storeUploadedFile(financialDoc, "financial",
                    tender.getTenderNumber(), username);

            // Create bid record
            Bid bid = new Bid();
            bid.setTender(tender);
            bid.setVendor(userService.findById(userId));
            bid.setBidAmount(bidAmount);
            bid.setRemarks(remarks);
            bid.setTechnicalDocPath(techDocPath);
            bid.setFinancialDocPath(finDocPath);
            bid.setStatus(Bid.BidStatus.SUBMITTED);
            bid.setSubmittedAt(LocalDateTime.now());

            bidService.save(bid);

            auditService.log(AuditLog.builder()
                    .userId(userId)
                    .username(username)
                    .action("BID_SUBMITTED")
                    .entityType("Bid")
                    .entityId(bid.getId())
                    .details("Tender: " + tender.getTenderNumber() + ", Amount: " + bidAmount)
                    .ipAddress(request.getRemoteAddr())
                    .build());

            logger.info("Bid submitted: vendor={}, tender={}, amount={}", username,
                    tender.getTenderNumber(), bidAmount);

            redirectAttributes.addFlashAttribute("successMessage",
                    "Bid submitted successfully for " + tender.getTenderNumber());

        } catch (Exception e) {
            logger.error("Bid submission failed: vendor={}, tender={}, error={}",
                    username, tender.getTenderNumber(), e.getMessage(), e);
            redirectAttributes.addFlashAttribute("errorMessage",
                    "An error occurred while submitting your bid. Please try again.");
        }

        return "redirect:/vendor/dashboard";
    }

    /**
     * Upload supporting documents for an existing bid.
     */
    @PostMapping("/bid/{bidId}/upload")
    public String uploadSupportingDocs(
            @PathVariable Long bidId,
            @RequestParam("document") MultipartFile document,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        Long userId = (Long) session.getAttribute("userId");
        Bid bid = bidService.findById(bidId);

        // Weak authorization check - only checks if bid exists, not ownership
        if (bid == null) {
            redirectAttributes.addFlashAttribute("errorMessage", "Bid not found.");
            return "redirect:/vendor/dashboard";
        }

        try {
            String filePath = storeUploadedFile(document, "supporting",
                    bid.getTender().getTenderNumber(), (String) session.getAttribute("username"));
            logger.info("Supporting document uploaded: bidId={}, path={}", bidId, filePath);

            redirectAttributes.addFlashAttribute("successMessage", "Document uploaded successfully.");
        } catch (Exception e) {
            logger.error("Document upload failed: bidId={}, error={}", bidId, e.getMessage());
            redirectAttributes.addFlashAttribute("errorMessage", "Upload failed. Please try again.");
        }

        return "redirect:/vendor/dashboard";
    }

    /**
     * Store uploaded file to the filesystem.
     *
     * The file is saved using the original filename with a timestamp prefix.
     * Files are organized by tender number and document type.
     *
     * VULNERABILITY: No content-type validation. Extension check uses
     * the user-provided filename. No virus scanning. Predictable storage path.
     */
    private String storeUploadedFile(MultipartFile file, String docType,
                                      String tenderNumber, String vendorUsername) throws IOException {

        if (file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded file is empty");
        }

        // Create directory structure: /opt/gepp/uploads/bid-submissions/<tenderNo>/<vendorUsername>/
        String dirPath = bidUploadPath + File.separator + tenderNumber.replace("/", "_")
                + File.separator + vendorUsername;
        File uploadDir = new File(dirPath);
        if (!uploadDir.exists()) {
            uploadDir.mkdirs();
        }

        // Preserve original filename (vulnerability: no sanitization)
        String originalFilename = file.getOriginalFilename();
        String storedFilename = System.currentTimeMillis() + "_" + docType + "_" + originalFilename;

        Path targetPath = Paths.get(dirPath, storedFilename);
        Files.write(targetPath, file.getBytes());

        logger.info("File stored: path={}, size={}, type={}", targetPath, file.getSize(), file.getContentType());

        return targetPath.toString();
    }
}
