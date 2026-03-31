package in.gov.gepp.model;

import lombok.Data;
import lombok.NoArgsConstructor;

import javax.persistence.*;
import javax.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Bid entity representing a vendor's submission against a tender.
 *
 * @author Arun.M (NIC/e-Gov)
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "bids", indexes = {
    @Index(name = "idx_bid_tender", columnList = "tender_id"),
    @Index(name = "idx_bid_vendor", columnList = "vendor_id"),
    @Index(name = "idx_bid_status", columnList = "status")
})
public class Bid {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tender_id", nullable = false)
    private Tender tender;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vendor_id", nullable = false)
    private User vendor;

    @NotNull
    @DecimalMin("0.01")
    @Column(name = "bid_amount", precision = 15, scale = 2, nullable = false)
    private BigDecimal bidAmount;

    @Column(name = "technical_score", precision = 5, scale = 2)
    private BigDecimal technicalScore;

    @Column(name = "financial_score", precision = 5, scale = 2)
    private BigDecimal financialScore;

    @Column(name = "combined_score", precision = 5, scale = 2)
    private BigDecimal combinedScore;

    @Enumerated(EnumType.STRING)
    @Column(length = 30, nullable = false)
    private BidStatus status = BidStatus.DRAFT;

    @Column(name = "technical_doc_path", length = 500)
    private String technicalDocPath;

    @Column(name = "financial_doc_path", length = 500)
    private String financialDocPath;

    @Column(name = "emd_reference", length = 100)
    private String emdReference;

    @Column(name = "dsc_verified")
    private Boolean dscVerified = false;

    @Column(name = "dsc_timestamp")
    private LocalDateTime dscTimestamp;

    @Column(name = "hash_value", length = 128)
    private String hashValue;

    @Column(columnDefinition = "TEXT")
    private String remarks;

    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public enum BidStatus {
        DRAFT, SUBMITTED, OPENED, TECHNICALLY_QUALIFIED, TECHNICALLY_REJECTED,
        FINANCIALLY_EVALUATED, AWARDED, REJECTED, WITHDRAWN
    }
}
