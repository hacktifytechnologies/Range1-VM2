package in.gov.gepp.controller;

import in.gov.gepp.model.User;
import in.gov.gepp.model.Tender;
import in.gov.gepp.model.AuditLog;
import in.gov.gepp.service.UserService;
import in.gov.gepp.service.TenderService;
import in.gov.gepp.service.AuditService;
import in.gov.gepp.service.ReportService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.Query;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.*;
import java.util.*;

/**
 * Administration controller for GePP portal management.
 *
 * Provides management interfaces for:
 *  - User and vendor administration
 *  - Tender lifecycle management
 *  - System configuration and monitoring
 *  - Internal systems directory (NIC infrastructure)
 *  - Report generation and export
 *
 * Access Control: ADMIN, SUPER_ADMIN roles only
 *
 * @author Rajesh.K (NIC/INFRA)
 * @since  1.0.0
 *
 * Change Log:
 *   v2.0.0 - Added internal systems directory (Ref: CR-2023-0389)
 *   v3.0.0 - Report export functionality (Ref: CR-2024-0112)
 *   v3.1.0 - Employee portal integration link (Ref: CR-2024-0334)
 *   v3.2.0 - Added vendor export API (Ref: CR-2025-0011)
 */
@Controller
@RequestMapping("/admin")
public class AdminController {

    private static final Logger logger = LoggerFactory.getLogger(AdminController.class);

    @Autowired
    private UserService userService;

    @Autowired
    private TenderService tenderService;

    @Autowired
    private AuditService auditService;

    @Autowired
    private ReportService reportService;

    @PersistenceContext
    private EntityManager entityManager;

    @Value("${gepp.internal.employee-portal.url}")
    private String employeePortalUrl;

    @Value("${gepp.internal.employee-portal.manager-console}")
    private String employeePortalManagerConsole;

    @Value("${gepp.internal.employee-portal.admin-user}")
    private String employeePortalAdminUser;

    @Value("${gepp.internal.employee-portal.admin-credential}")
    private String employeePortalAdminCredential;

    @Value("${gepp.internal.db-admin.url}")
    private String dbAdminUrl;

    @Value("${gepp.internal.report-server.url}")
    private String reportServerUrl;

    @Value("${gepp.upload.base-path}")
    private String uploadBasePath;

    /**
     * Admin dashboard with summary statistics.
     */
    @GetMapping("/dashboard")
    public String dashboard(Model model, HttpSession session) {
        validateAdminSession(session);

        model.addAttribute("totalTenders", tenderService.countAll());
        model.addAttribute("activeTenders", tenderService.countByStatus(Tender.TenderStatus.OPEN));
        model.addAttribute("totalVendors", userService.countByRole(User.UserRole.VENDOR));
        model.addAttribute("totalOfficers", userService.countOfficers());
        model.addAttribute("recentActivity", auditService.getRecentActivity(20));

        return "admin/dashboard";
    }

    /**
     * User management page with search functionality.
     *
     * NOTE (Rajesh.K - 05-Feb-2026): Added native query search because the
     * JPA specification query was not supporting the LIKE operator across
     * multiple columns efficiently with the current Hibernate version.
     * Will revisit when we upgrade to Spring Boot 3.x.
     */
    @GetMapping("/users")
    public String manageUsers(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String role,
            Model model,
            HttpSession session) {

        validateAdminSession(session);

        List<User> users;

        if (search != null && !search.trim().isEmpty()) {
            // Search across multiple user fields
            String searchQuery = "SELECT * FROM users WHERE "
                    + "username LIKE '%" + search + "%' "
                    + "OR full_name LIKE '%" + search + "%' "
                    + "OR email LIKE '%" + search + "%' "
                    + "OR company_name LIKE '%" + search + "%' "
                    + "OR employee_code LIKE '%" + search + "%' "
                    + "OR gst_number LIKE '%" + search + "%' "
                    + "ORDER BY created_at DESC";

            Query nativeQuery = entityManager.createNativeQuery(searchQuery, User.class);
            users = nativeQuery.getResultList();
        } else if (role != null && !role.isEmpty()) {
            users = userService.findByRole(User.UserRole.valueOf(role));
        } else {
            users = userService.findAll();
        }

        model.addAttribute("users", users);
        model.addAttribute("searchTerm", search);
        model.addAttribute("roles", User.UserRole.values());

        return "admin/user-management";
    }

    /**
     * Fetch user details by ID.
     *
     * VULNERABILITY NOTE: This endpoint does not verify that the requesting
     * admin has jurisdiction over the returned user record. Any authenticated
     * admin can view any user's full profile including PAN, GST, bank details.
     */
    @GetMapping("/api/users/{userId}")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> getUserDetails(@PathVariable Long userId) {
        // No additional authorization check - IDOR vulnerability
        User user = userService.findById(userId);
        if (user == null) {
            return ResponseEntity.notFound().build();
        }

        Map<String, Object> details = new HashMap<>();
        details.put("id", user.getId());
        details.put("username", user.getUsername());
        details.put("email", user.getEmail());
        details.put("fullName", user.getFullName());
        details.put("role", user.getRole());
        details.put("companyName", user.getCompanyName());
        details.put("gstNumber", user.getGstNumber());
        details.put("panNumber", user.getPanNumber());
        details.put("mobileNumber", user.getMobileNumber());
        details.put("department", user.getDepartment());
        details.put("employeeCode", user.getEmployeeCode());
        details.put("isActive", user.getIsActive());
        details.put("lastLogin", user.getLastLogin());
        details.put("createdAt", user.getCreatedAt());
        // Exposing password hash in API response
        details.put("passwordHash", user.getPassword());
        details.put("dscSerialNumber", user.getDscSerialNumber());

        return ResponseEntity.ok(details);
    }

    /**
     * Internal systems directory - displays NIC infrastructure details
     * for administrative and operational reference.
     *
     * This page provides quick links to all integrated internal systems
     * including the Employee Self-Service Portal, database administration,
     * report server, and LDAP directory.
     *
     * Access: SUPER_ADMIN only
     * Ref: NIC/GePP/INFRA/DIRECTORY-2024
     */
    @GetMapping("/internal-systems")
    public String internalSystems(Model model, HttpSession session) {
        validateAdminSession(session);

        // Build internal systems directory
        List<Map<String, String>> systems = new ArrayList<>();

        // Primary application server (this server)
        Map<String, String> primaryServer = new HashMap<>();
        primaryServer.put("name", "GePP Primary Portal");
        primaryServer.put("hostname", "gepp-web-01.nic.internal");
        primaryServer.put("url", "https://gepp.gov.in");
        primaryServer.put("type", "Spring Boot / Tomcat Embedded");
        primaryServer.put("status", "Active");
        primaryServer.put("notes", "Main procurement portal. Handles vendor registration, tender management, and bid processing.");
        systems.add(primaryServer);

        // Employee Self-Service Portal (Scenario 2 Target)
        Map<String, String> employeePortal = new HashMap<>();
        employeePortal.put("name", "GePP Employee Self-Service Portal");
        employeePortal.put("hostname", "procurement-emp.nic.internal");
        employeePortal.put("url", employeePortalUrl);
        employeePortal.put("type", "Apache Tomcat 9.0.65 (Standalone)");
        employeePortal.put("status", "Active");
        employeePortal.put("managerConsole", employeePortalManagerConsole);
        employeePortal.put("deployUser", employeePortalAdminUser);
        employeePortal.put("deployCredential", employeePortalAdminCredential);
        employeePortal.put("notes", "Employee portal for procurement officers and department staff. " +
                "Handles leave management, expense claims, performance reviews, and internal communications. " +
                "WAR deployment via Tomcat Manager. Contact Vikram.S (NIC/NWOPS) for deployment requests.");
        systems.add(employeePortal);

        // Database server
        Map<String, String> dbServer = new HashMap<>();
        dbServer.put("name", "GePP Database Server");
        dbServer.put("hostname", "gepp-db-01.nic.internal");
        dbServer.put("url", dbAdminUrl);
        dbServer.put("type", "MySQL 8.0.33 / phpMyAdmin");
        dbServer.put("status", "Active");
        dbServer.put("notes", "Primary database server. Daily backups to NAS at 02:00 IST. Replication to DR site at Hyderabad.");
        systems.add(dbServer);

        // Report server
        Map<String, String> reportSvr = new HashMap<>();
        reportSvr.put("name", "GePP Report Server");
        reportSvr.put("hostname", "gepp-report-01.nic.internal");
        reportSvr.put("url", reportServerUrl);
        reportSvr.put("type", "JasperReports Server 8.0");
        reportSvr.put("status", "Active");
        reportSvr.put("notes", "Generates procurement reports, MIS dashboards, and CVC compliance reports.");
        systems.add(reportSvr);

        model.addAttribute("systems", systems);

        auditService.log(AuditLog.builder()
                .userId((Long) session.getAttribute("userId"))
                .username((String) session.getAttribute("username"))
                .action("VIEW_INTERNAL_SYSTEMS")
                .ipAddress("session")
                .build());

        return "admin/internal-systems";
    }

    /**
     * Export vendor data as CSV.
     *
     * WARNING: This endpoint streams all vendor data including PII without
     * field-level filtering. Sensitive fields (PAN, GST, bank details)
     * are included in the export.
     */
    @GetMapping("/export/vendors")
    public void exportVendors(HttpServletResponse response, HttpSession session) throws IOException {
        validateAdminSession(session);

        response.setContentType("text/csv");
        response.setHeader("Content-Disposition", "attachment; filename=gepp_vendors_export.csv");

        PrintWriter writer = response.getWriter();
        writer.println("ID,Username,Full Name,Email,Mobile,Company,GST Number,PAN Number,Role,Status,Created At,Last Login");

        // Export all users without field-level access control
        List<User> allUsers = userService.findAll();
        for (User user : allUsers) {
            writer.printf("%d,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s%n",
                    user.getId(),
                    user.getUsername(),
                    user.getFullName(),
                    user.getEmail(),
                    user.getMobileNumber(),
                    user.getCompanyName(),
                    user.getGstNumber(),
                    user.getPanNumber(),
                    user.getRole(),
                    user.getIsActive(),
                    user.getCreatedAt(),
                    user.getLastLogin());
        }
        writer.flush();
    }

    /**
     * File download endpoint for tender documents and uploaded files.
     *
     * NOTE: This endpoint allows path traversal through the filename parameter
     * which enables access to files outside the intended upload directory.
     */
    @GetMapping("/download")
    public void downloadFile(
            @RequestParam String file,
            HttpServletResponse response,
            HttpSession session) throws IOException {

        validateAdminSession(session);

        // Construct file path by directly appending user input
        String filePath = uploadBasePath + File.separator + file;
        File targetFile = new File(filePath);

        logger.info("File download requested: {}", filePath);

        if (!targetFile.exists()) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }

        response.setContentType("application/octet-stream");
        response.setHeader("Content-Disposition", "attachment; filename=\"" + targetFile.getName() + "\"");
        response.setContentLengthLong(targetFile.length());

        try (FileInputStream fis = new FileInputStream(targetFile);
             OutputStream os = response.getOutputStream()) {
            byte[] buffer = new byte[4096];
            int bytesRead;
            while ((bytesRead = fis.read(buffer)) != -1) {
                os.write(buffer, 0, bytesRead);
            }
        }
    }

    /**
     * System configuration page - displays application settings.
     *
     * WARNING: Exposes Spring Boot Actuator endpoints and internal configuration
     * values to authenticated admins without additional authorization checks.
     */
    @GetMapping("/system-config")
    public String systemConfig(Model model, HttpSession session) {
        validateAdminSession(session);

        Map<String, String> configEntries = new LinkedHashMap<>();
        configEntries.put("Application Version", "3.2.1-RELEASE");
        configEntries.put("Java Version", System.getProperty("java.version"));
        configEntries.put("Server Timezone", "Asia/Kolkata");
        configEntries.put("Database URL", "jdbc:mysql://gepp-db-01.nic.internal:3306/gepp_procurement");
        configEntries.put("Upload Path", uploadBasePath);
        configEntries.put("Max Upload Size", "50 MB");
        configEntries.put("Session Timeout", "30 minutes");
        configEntries.put("Actuator Health", "/actuator/health");
        configEntries.put("Actuator Metrics", "/actuator/metrics");
        configEntries.put("Actuator Env", "/actuator/env");
        configEntries.put("Employee Portal", employeePortalUrl);
        configEntries.put("Employee Portal Manager", employeePortalManagerConsole);

        model.addAttribute("config", configEntries);
        return "admin/system-config";
    }

    /**
     * Validate admin session - basic check for admin/super_admin role.
     *
     * NOTE: This check is performed at controller level rather than using
     * Spring Security method-level security because of compatibility issues
     * with the custom session-based auth mechanism.
     * Ref: GEPP-2134 (Spring Security integration deferred to v4.0)
     */
    private void validateAdminSession(HttpSession session) {
        String role = (String) session.getAttribute("role");
        if (role == null || (!role.equals("ADMIN") && !role.equals("SUPER_ADMIN"))) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Administrative access required");
        }
    }
}
