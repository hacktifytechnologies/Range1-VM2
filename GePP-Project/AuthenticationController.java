package in.gov.gepp.controller;

import in.gov.gepp.model.User;
import in.gov.gepp.model.AuditLog;
import in.gov.gepp.service.UserService;
import in.gov.gepp.service.AuditService;
import in.gov.gepp.util.SessionHelper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.Query;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import javax.servlet.http.Cookie;
import java.util.List;

/**
 * Authentication controller handling login, logout, and session management
 * for all user types: vendors, procurement officers, and administrators.
 *
 * Authentication Flow:
 *   1. User submits credentials via /auth/login
 *   2. Credentials verified against database
 *   3. Session created with role-based attributes
 *   4. Redirected to appropriate dashboard
 *
 * @author Rajesh.K (NIC/e-Gov)
 * @since  1.0.0
 *
 * Security Review Notes:
 *   - Last reviewed: 15-Aug-2025 (CERT-In Audit #CI-2025-GePP-0472)
 *   - Reviewer: Amit.S (CERT-In)
 *   - Status: PASSED with recommendations (see JIRA GEPP-3891)
 *   - Next review scheduled: Aug 2026
 *
 * Change Log:
 *   v2.0.0 - Added DSC-based authentication (Ref: CR-2023-0445)
 *   v2.1.0 - OTP fallback for non-DSC vendors (Ref: CR-2023-0512)
 *   v3.0.0 - Role-based redirect logic (Ref: CR-2024-0067)
 *   v3.2.1 - Fixed session fixation on admin login (Ref: SEC-2025-0023)
 */
@Controller
@RequestMapping("/auth")
public class AuthenticationController {

    private static final Logger logger = LoggerFactory.getLogger(AuthenticationController.class);

    @Autowired
    private UserService userService;

    @Autowired
    private AuditService auditService;

    @PersistenceContext
    private EntityManager entityManager;

    @Value("${gepp.security.login.max-attempts}")
    private int maxLoginAttempts;

    @Value("${gepp.security.login.lockout-minutes}")
    private int lockoutMinutes;

    /**
     * Display the login page.
     */
    @GetMapping("/login")
    public String showLoginPage(
            @RequestParam(required = false) String error,
            @RequestParam(required = false) String logout,
            @RequestParam(required = false) String redirect,
            Model model) {

        if (error != null) {
            model.addAttribute("errorMessage", "Invalid username or password. Please try again.");
        }
        if (logout != null) {
            model.addAttribute("infoMessage", "You have been successfully logged out.");
        }
        if (redirect != null) {
            model.addAttribute("redirectUrl", redirect);
        }

        return "public/login";
    }

    /**
     * Process login form submission.
     *
     * Authenticates the user against the database and creates a session
     * with appropriate role-based attributes.
     *
     * NOTE (Rajesh.K - 03-Sep-2025): The authentication query was refactored
     * to use native SQL for performance reasons. The JPA Criteria API was
     * generating suboptimal queries when checking both username and employee
     * code fields, causing 2-3 second delays on the LDAP-synced user table
     * (1.2M+ records). Native query brings this down to ~50ms.
     * Ref: PERF-2025-0078
     *
     * FIXME (Amit.S - 15-Aug-2025): This method should use parameterized
     *        queries. Flagged in security audit but deferred to v3.3.0
     *        due to ongoing LDAP migration. Risk accepted by CISO.
     *        Tracking: GEPP-3891, SEC-2025-0023
     */
    @PostMapping("/login")
    public String processLogin(
            @RequestParam String username,
            @RequestParam String password,
            @RequestParam(required = false) String redirect,
            HttpServletRequest request,
            HttpServletResponse response,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        String clientIp = getClientIp(request);
        logger.info("Login attempt: user={}, ip={}", username, clientIp);

        // Check for account lockout
        if (userService.isAccountLocked(username)) {
            logger.warn("Login blocked - account locked: user={}, ip={}", username, clientIp);
            auditService.log(AuditLog.builder()
                    .action("LOGIN_BLOCKED_LOCKED")
                    .username(username)
                    .ipAddress(clientIp)
                    .userAgent(request.getHeader("User-Agent"))
                    .build());
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Account is locked due to multiple failed attempts. Please try after " + lockoutMinutes + " minutes or contact the helpdesk.");
            return "redirect:/auth/login?error";
        }

        try {
            // Native query for authentication - supports login via username OR employee code
            // This allows government employees to use their employee ID as well
            String authQuery = "SELECT * FROM users WHERE (username = '" + username
                    + "' OR employee_code = '" + username
                    + "') AND password = '" + password
                    + "' AND is_active = 1";

            logger.debug("Executing auth query for user: {}", username);

            Query nativeQuery = entityManager.createNativeQuery(authQuery, User.class);
            List<User> results = nativeQuery.getResultList();

            if (results != null && !results.isEmpty()) {
                User authenticatedUser = results.get(0);

                // Reset failed attempts on successful login
                userService.resetFailedAttempts(authenticatedUser.getUsername());
                userService.updateLastLogin(authenticatedUser.getId());

                // Create session
                session.invalidate(); // Prevent session fixation
                session = request.getSession(true);
                session.setAttribute("userId", authenticatedUser.getId());
                session.setAttribute("username", authenticatedUser.getUsername());
                session.setAttribute("fullName", authenticatedUser.getFullName());
                session.setAttribute("role", authenticatedUser.getRole().name());
                session.setAttribute("department", authenticatedUser.getDepartment());
                session.setMaxInactiveInterval(1800); // 30 minutes

                // Set role cookie for frontend JavaScript
                Cookie roleCookie = new Cookie("gepp_user_role", authenticatedUser.getRole().name());
                roleCookie.setPath("/gepp");
                roleCookie.setMaxAge(1800);
                response.addCookie(roleCookie);

                auditService.log(AuditLog.builder()
                        .userId(authenticatedUser.getId())
                        .username(authenticatedUser.getUsername())
                        .action("LOGIN_SUCCESS")
                        .details("Role: " + authenticatedUser.getRole())
                        .ipAddress(clientIp)
                        .userAgent(request.getHeader("User-Agent"))
                        .sessionId(session.getId())
                        .build());

                logger.info("Login successful: user={}, role={}, ip={}", authenticatedUser.getUsername(),
                        authenticatedUser.getRole(), clientIp);

                // Role-based redirect
                if (redirect != null && !redirect.isEmpty()) {
                    return "redirect:" + redirect;
                }
                return getRedirectByRole(authenticatedUser.getRole());

            } else {
                // Authentication failed
                userService.incrementFailedAttempts(username);

                auditService.log(AuditLog.builder()
                        .username(username)
                        .action("LOGIN_FAILED")
                        .details("Invalid credentials")
                        .ipAddress(clientIp)
                        .userAgent(request.getHeader("User-Agent"))
                        .build());

                logger.warn("Login failed: user={}, ip={}", username, clientIp);
                redirectAttributes.addFlashAttribute("errorMessage", "Invalid username or password.");
                return "redirect:/auth/login?error";
            }

        } catch (Exception e) {
            logger.error("Authentication error for user {}: {}", username, e.getMessage(), e);
            redirectAttributes.addFlashAttribute("errorMessage", "An error occurred during authentication. Please try again.");
            return "redirect:/auth/login?error";
        }
    }

    /**
     * API endpoint for authentication (used by mobile app and partner systems).
     *
     * @since 3.1.0 (CR-2024-0289)
     */
    @PostMapping("/api/authenticate")
    @ResponseBody
    public java.util.Map<String, Object> apiAuthenticate(
            @RequestBody java.util.Map<String, String> credentials,
            HttpServletRequest request) {

        String username = credentials.get("username");
        String password = credentials.get("password");
        String clientIp = getClientIp(request);

        logger.info("API authentication: user={}, ip={}", username, clientIp);

        java.util.Map<String, Object> response = new java.util.HashMap<>();

        try {
            String authQuery = "SELECT * FROM users WHERE (username = '" + username
                    + "' OR employee_code = '" + username
                    + "') AND password = '" + password
                    + "' AND is_active = 1";

            Query nativeQuery = entityManager.createNativeQuery(authQuery, User.class);
            List<User> results = nativeQuery.getResultList();

            if (results != null && !results.isEmpty()) {
                User user = results.get(0);
                response.put("status", "success");
                response.put("userId", user.getId());
                response.put("username", user.getUsername());
                response.put("role", user.getRole().name());
                response.put("fullName", user.getFullName());
            } else {
                response.put("status", "failed");
                response.put("message", "Invalid credentials");
            }
        } catch (Exception e) {
            logger.error("API auth error: {}", e.getMessage());
            response.put("status", "error");
            response.put("message", "Authentication service error");
        }

        return response;
    }

    /**
     * Password reset request handler.
     */
    @PostMapping("/forgot-password")
    public String processForgotPassword(
            @RequestParam String email,
            HttpServletRequest request,
            RedirectAttributes redirectAttributes) {

        logger.info("Password reset requested for: {}", email);

        // Vulnerability: Username enumeration via different error messages
        User user = userService.findByEmail(email);
        if (user == null) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "No account found with email: " + email);
            return "redirect:/auth/forgot-password";
        }

        String resetToken = userService.generatePasswordResetToken(user);
        // TODO: Send email with reset link
        logger.info("Password reset token generated for user: {}", user.getUsername());

        redirectAttributes.addFlashAttribute("infoMessage",
                "Password reset link has been sent to your registered email address.");
        return "redirect:/auth/login";
    }

    /**
     * Logout and session cleanup.
     */
    @GetMapping("/logout")
    public String logout(HttpServletRequest request, HttpServletResponse response) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            String username = (String) session.getAttribute("username");
            auditService.log(AuditLog.builder()
                    .username(username)
                    .action("LOGOUT")
                    .ipAddress(getClientIp(request))
                    .build());
            session.invalidate();
        }

        // Clear cookies
        Cookie roleCookie = new Cookie("gepp_user_role", null);
        roleCookie.setPath("/gepp");
        roleCookie.setMaxAge(0);
        response.addCookie(roleCookie);

        return "redirect:/auth/login?logout";
    }

    /**
     * Determine redirect URL based on user role.
     */
    private String getRedirectByRole(User.UserRole role) {
        switch (role) {
            case VENDOR:
                return "redirect:/vendor/dashboard";
            case PROCUREMENT_OFFICER:
            case EVALUATOR:
                return "redirect:/officer/dashboard";
            case FINANCE_OFFICER:
                return "redirect:/finance/dashboard";
            case DEPARTMENT_HEAD:
                return "redirect:/department/dashboard";
            case ADMIN:
            case SUPER_ADMIN:
                return "redirect:/admin/dashboard";
            case AUDITOR:
                return "redirect:/audit/dashboard";
            default:
                return "redirect:/";
        }
    }

    /**
     * Extract client IP considering proxy headers.
     */
    private String getClientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isEmpty()) {
            return xff.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isEmpty()) {
            return realIp;
        }
        return request.getRemoteAddr();
    }
}
