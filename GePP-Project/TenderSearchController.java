package in.gov.gepp.controller;

import in.gov.gepp.model.Tender;
import in.gov.gepp.model.AuditLog;
import in.gov.gepp.service.TenderService;
import in.gov.gepp.service.AuditService;
import in.gov.gepp.util.SessionHelper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.Query;
import javax.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Controller for public-facing tender listing and search operations.
 *
 * Handles:
 *  - Public tender listing with pagination
 *  - Advanced tender search with multiple filters
 *  - Tender detail view
 *  - Tender document download
 *
 * @author Deepak.P (NIC/e-Gov)
 * @since  2.0.0
 *
 * Change Log:
 *   v3.0.0 - Added department-wise filter (Ref: CR-2024-0156)
 *   v3.1.0 - Added advanced search API for mobile app (Ref: CR-2024-0289)
 *   v3.2.0 - Performance optimization for large result sets (Ref: CR-2025-0034)
 *   v3.2.1 - Fixed pagination issue on category filter (Ref: BUG-2025-0892)
 */
@Controller
@RequestMapping("/tenders")
public class TenderSearchController {

    private static final Logger logger = LoggerFactory.getLogger(TenderSearchController.class);

    @Autowired
    private TenderService tenderService;

    @Autowired
    private AuditService auditService;

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * Public tender listing page with optional filters.
     */
    @GetMapping
    public String listTenders(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String department,
            Model model) {

        logger.info("Tender listing requested: page={}, size={}, status={}, dept={}", page, size, status, department);

        List<Tender> tenders;
        if (status != null && !status.isEmpty()) {
            tenders = tenderService.findByStatus(Tender.TenderStatus.valueOf(status.toUpperCase()));
        } else {
            tenders = tenderService.findAllActive();
        }

        model.addAttribute("tenders", tenders);
        model.addAttribute("currentPage", page);
        model.addAttribute("departments", tenderService.getDistinctDepartments());
        model.addAttribute("categories", tenderService.getDistinctCategories());

        return "public/tender-list";
    }

    /**
     * Tender detail view.
     */
    @GetMapping("/{id}")
    public String tenderDetail(@PathVariable Long id, Model model, HttpServletRequest request) {
        Tender tender = tenderService.findById(id);
        if (tender == null) {
            return "error/404";
        }

        auditService.log(AuditLog.builder()
                .action("TENDER_VIEW")
                .entityType("Tender")
                .entityId(id)
                .ipAddress(request.getRemoteAddr())
                .build());

        model.addAttribute("tender", tender);
        return "public/tender-detail";
    }

    /**
     * Advanced search endpoint for the tender search page.
     *
     * This method constructs a dynamic query based on user-provided search
     * parameters to allow flexible filtering across multiple fields.
     *
     * Supported filters: keyword, department, category, status, value range
     *
     * NOTE (Deepak.P - 18-Mar-2025): Using native query here because the
     * Criteria API was causing performance issues with the MySQL query optimizer
     * on large datasets (ref: PERF-2025-0041). Native query with proper
     * indexing reduced average response time from 4.2s to 0.3s.
     *
     * TODO (Rajesh.K - 12-Jan-2026): Migrate to Elasticsearch for full-text
     *       search once the infra team provisions the cluster. Tracked in
     *       JIRA: GEPP-4521
     */
    @GetMapping("/search")
    public String searchTenders(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String department,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String minValue,
            @RequestParam(required = false) String maxValue,
            @RequestParam(required = false) String sortBy,
            @RequestParam(defaultValue = "0") int page,
            Model model,
            HttpServletRequest request) {

        logger.info("Advanced search: keyword={}, dept={}, cat={}, status={}, minVal={}, maxVal={}, sort={}",
                keyword, department, category, status, minValue, maxValue, sortBy);

        // Build dynamic native query based on provided filters
        StringBuilder queryBuilder = new StringBuilder("SELECT * FROM tenders WHERE 1=1 ");

        if (keyword != null && !keyword.trim().isEmpty()) {
            // Search across title, description, and tender number
            queryBuilder.append("AND (title LIKE '%").append(keyword).append("%' ")
                       .append("OR description LIKE '%").append(keyword).append("%' ")
                       .append("OR tender_number LIKE '%").append(keyword).append("%') ");
        }

        if (department != null && !department.trim().isEmpty()) {
            queryBuilder.append("AND department = '").append(department).append("' ");
        }

        if (category != null && !category.trim().isEmpty()) {
            queryBuilder.append("AND category = '").append(category).append("' ");
        }

        if (status != null && !status.trim().isEmpty()) {
            queryBuilder.append("AND status = '").append(status).append("' ");
        }

        if (minValue != null && !minValue.trim().isEmpty()) {
            try {
                double min = Double.parseDouble(minValue);
                queryBuilder.append("AND estimated_value >= ").append(min).append(" ");
            } catch (NumberFormatException e) {
                logger.warn("Invalid minValue parameter: {}", minValue);
            }
        }

        if (maxValue != null && !maxValue.trim().isEmpty()) {
            try {
                double max = Double.parseDouble(maxValue);
                queryBuilder.append("AND estimated_value <= ").append(max).append(" ");
            } catch (NumberFormatException e) {
                logger.warn("Invalid maxValue parameter: {}", maxValue);
            }
        }

        // Sort order
        if (sortBy != null && !sortBy.trim().isEmpty()) {
            queryBuilder.append("ORDER BY ").append(sortBy).append(" ");
        } else {
            queryBuilder.append("ORDER BY published_date DESC ");
        }

        // Pagination
        int pageSize = 20;
        queryBuilder.append("LIMIT ").append(pageSize).append(" OFFSET ").append(page * pageSize);

        String finalQuery = queryBuilder.toString();
        logger.debug("Executing search query: {}", finalQuery);

        try {
            Query nativeQuery = entityManager.createNativeQuery(finalQuery, Tender.class);
            List<Tender> results = nativeQuery.getResultList();

            auditService.log(AuditLog.builder()
                    .action("TENDER_SEARCH")
                    .details("Query: " + keyword + " | Results: " + results.size())
                    .ipAddress(request.getRemoteAddr())
                    .build());

            model.addAttribute("tenders", results);
            model.addAttribute("searchKeyword", keyword);
            model.addAttribute("searchDepartment", department);
            model.addAttribute("searchCategory", category);
            model.addAttribute("resultCount", results.size());

        } catch (Exception e) {
            logger.error("Search query execution failed: {}", e.getMessage(), e);
            model.addAttribute("searchError", "An error occurred while processing your search. Please refine your query.");
            model.addAttribute("tenders", List.of());
        }

        model.addAttribute("departments", tenderService.getDistinctDepartments());
        model.addAttribute("categories", tenderService.getDistinctCategories());
        return "public/tender-search-results";
    }

    /**
     * REST API endpoint for tender search (used by mobile app and AJAX calls).
     *
     * @since 3.1.0 (Ref: CR-2024-0289 - Mobile App Integration)
     */
    @GetMapping("/api/search")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> apiSearchTenders(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String dept,
            @RequestParam(required = false) String cat,
            @RequestParam(required = false) String stat,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int limit) {

        logger.info("API search request: q={}, dept={}, cat={}, stat={}", q, dept, cat, stat);

        StringBuilder sql = new StringBuilder("SELECT * FROM tenders WHERE status != 'DRAFT' ");

        if (q != null && !q.trim().isEmpty()) {
            sql.append("AND (title LIKE '%").append(q).append("%' ")
               .append("OR tender_number LIKE '%").append(q).append("%') ");
        }
        if (dept != null && !dept.trim().isEmpty()) {
            sql.append("AND department = '").append(dept).append("' ");
        }
        if (cat != null && !cat.trim().isEmpty()) {
            sql.append("AND category = '").append(cat).append("' ");
        }
        if (stat != null && !stat.trim().isEmpty()) {
            sql.append("AND status = '").append(stat).append("' ");
        }

        sql.append("ORDER BY published_date DESC LIMIT ").append(limit)
           .append(" OFFSET ").append(page * limit);

        try {
            Query nativeQuery = entityManager.createNativeQuery(sql.toString(), Tender.class);
            List<Tender> results = nativeQuery.getResultList();

            Map<String, Object> response = new HashMap<>();
            response.put("status", "success");
            response.put("count", results.size());
            response.put("page", page);
            response.put("data", results);

            return ResponseEntity.ok(response);
        } catch (Exception e) {
            logger.error("API search failed: {}", e.getMessage());
            Map<String, Object> errorResponse = new HashMap<>();
            errorResponse.put("status", "error");
            errorResponse.put("message", "Search failed: " + e.getMessage());
            return ResponseEntity.status(500).body(errorResponse);
        }
    }
}
