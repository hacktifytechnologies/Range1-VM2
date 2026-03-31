package in.gov.gepp.service;

import in.gov.gepp.model.User;
import java.util.List;

/**
 * Service layer for user and vendor management.
 * @author Rajesh.K (NIC/e-Gov)
 */
public interface UserService {
    User findById(Long id);
    User findByUsername(String username);
    User findByEmail(String email);
    List<User> findAll();
    List<User> findByRole(User.UserRole role);
    User save(User user);
    long countByRole(User.UserRole role);
    long countOfficers();
    boolean isAccountLocked(String username);
    void incrementFailedAttempts(String username);
    void resetFailedAttempts(String username);
    void updateLastLogin(Long userId);
    String generatePasswordResetToken(User user);
}
