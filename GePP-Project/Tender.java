package in.gov.gepp.model;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import javax.persistence.*;
import javax.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Tender entity representing a government procurement tender.
 * Maps to the 'tenders' table in the GePP database.
 *
 * @author Priya.N (NIC/e-Gov)
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "tenders", indexes = {
    @Index(name = "idx_tender_number", columnList = "tenderNumber", unique = true),
    @Index(name = "idx_tender_status", columnList = "status"),
    @Index(name = "idx_tender_department", columnList = "department"),
    @Index(name = "idx_tender_deadline", columnList = "submissionDeadline")
})
public class Tender {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Tender number is mandatory")
    @Column(name = "tender_number", unique = true, nullable = false, length = 50)
    private String tenderNumber;

    @NotBlank(message = "Title is required")
    @Size(max = 500)
    @Column(nullable = false, length = 500)
    private String title;

    @NotBlank
    @Column(nullable = false, length = 200)
    private String department;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(length = 100)
    private String category;

    @NotNull
    @DecimalMin(value = "0.01")
    @Column(name = "estimated_value", precision = 15, scale = 2, nullable = false)
    private BigDecimal estimatedValue;

    @Column(name = "earnest_money_deposit", precision = 15, scale = 2)
    private BigDecimal earnestMoneyDeposit;

    @Column(name = "tender_fee", precision = 10, scale = 2)
    private BigDecimal tenderFee;

    @NotNull
    @Column(name = "published_date", nullable = false)
    private LocalDate publishedDate;

    @NotNull
    @Column(name = "submission_deadline", nullable = false)
    private LocalDateTime submissionDeadline;

    @Column(name = "technical_opening_date")
    private LocalDateTime technicalOpeningDate;

    @Column(name = "financial_opening_date")
    private LocalDateTime financialOpeningDate;

    @Enumerated(EnumType.STRING)
    @Column(length = 30, nullable = false)
    private TenderStatus status = TenderStatus.DRAFT;

    @Enumerated(EnumType.STRING)
    @Column(name = "tender_type", length = 30)
    private TenderType tenderType;

    @Column(name = "bid_validity_days")
    private Integer bidValidityDays = 90;

    @Column(name = "pre_bid_meeting_date")
    private LocalDateTime preBidMeetingDate;

    @Column(name = "corrigendum_number")
    private Integer corrigendumNumber = 0;

    @Column(name = "document_download_url", length = 500)
    private String documentDownloadUrl;

    @Column(name = "is_two_envelope")
    private Boolean isTwoEnvelope = true;

    @Column(name = "requires_emd")
    private Boolean requiresEmd = true;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    @OneToMany(mappedBy = "tender", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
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

    public enum TenderStatus {
        DRAFT, PUBLISHED, OPEN, UNDER_EVALUATION, AWARDED, CANCELLED, CLOSED, RETENDERED
    }

    public enum TenderType {
        OPEN, LIMITED, SINGLE_SOURCE, TWO_STAGE, REVERSE_AUCTION, FRAMEWORK_AGREEMENT
    }
}
