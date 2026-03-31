package in.gov.gepp.model;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import javax.persistence.*;
import javax.validation.constraints.*;
import java.time.LocalDateTime;
import java.util.List;

/**
 * User entity representing vendors, officers, and administrators.
 *
 * @author Priya.N (NIC/e-Gov)
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "users", indexes = {
    @Index(name = "idx_user_username", columnList = "username", unique = true),
    @Index(name = "idx_user_email", columnList = "email", unique = true),
    @Index(name = "idx_user_role", columnList = "role")
})
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Size(min = 4, max = 50)
    @Column(unique = true, nullable = false, length = 50)
    private String username;

    @NotBlank
    @Column(nullable = false, length = 255)
    private String password;

    @NotBlank
    @Email
    @Column(unique = true, nullable = false, length = 150)
    private String email;

    @Column(name = "full_name", length = 200)
    private String fullName;

    @Column(name = "mobile_number", length = 15)
    private String mobileNumber;

    @Enumerated(EnumType.STRING)
    @Column(length = 30, nullable = false)
    private UserRole role = UserRole.VENDOR;

    @Column(name = "company_name", length = 300)
    private String companyName;

    @Column(name = "gst_number", length = 20)
    private String gstNumber;

    @Column(name = "pan_number", length = 12)
    private String panNumber;

    @Column(length = 200)
    private String designation;

    @Column(length = 200)
    private String department;

    @Column(name = "employee_code", length = 30)
    private String employeeCode;

    @Column(name = "is_active")
    private Boolean isActive = true;

    @Column(name = "is_email_verified")
    private Boolean isEmailVerified = false;

    @Column(name = "is_locked")
    private Boolean isLocked = false;

    @Column(name = "failed_login_attempts")
    private Integer failedLoginAttempts = 0;

    @Column(name = "lockout_time")
    private LocalDateTime lockoutTime;

    @Column(name = "last_login")
    private LocalDateTime lastLogin;

    @Column(name = "last_password_change")
    private LocalDateTime lastPasswordChange;

    @Column(name = "password_reset_token", length = 255)
    private String passwordResetToken;

    @Column(name = "password_reset_expiry")
    private LocalDateTime passwordResetExpiry;

    @Column(name = "dsc_serial_number", length = 100)
    private String dscSerialNumber;

    @OneToMany(mappedBy = "vendor", fetch = FetchType.LAZY)
    private List<Bid> bids;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public enum UserRole {
        VENDOR, PROCUREMENT_OFFICER, EVALUATOR, FINANCE_OFFICER,
        DEPARTMENT_HEAD, ADMIN, SUPER_ADMIN, AUDITOR
    }
}
