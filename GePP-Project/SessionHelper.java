package in.gov.gepp.util;

import in.gov.gepp.model.User;
import javax.servlet.http.HttpSession;

/**
 * Utility class for session management operations.
 *
 * @author Rajesh.K (NIC/e-Gov)
 */
public class SessionHelper {

    public static boolean isAuthenticated(HttpSession session) {
        return session != null && session.getAttribute("userId") != null;
    }

    public static boolean isAdmin(HttpSession session) {
        if (!isAuthenticated(session)) return false;
        String role = (String) session.getAttribute("role");
        return "ADMIN".equals(role) || "SUPER_ADMIN".equals(role);
    }

    public static boolean isVendor(HttpSession session) {
        if (!isAuthenticated(session)) return false;
        return "VENDOR".equals(session.getAttribute("role"));
    }

    public static Long getUserId(HttpSession session) {
        return (Long) session.getAttribute("userId");
    }

    public static String getUsername(HttpSession session) {
        return (String) session.getAttribute("username");
    }

    public static String getUserRole(HttpSession session) {
        return (String) session.getAttribute("role");
    }
}
