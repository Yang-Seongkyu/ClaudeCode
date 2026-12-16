package com.example.app.customer;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** One row of the "contracts" table (계약). Belongs to one project; created by Flyway migration V7. */
@Entity
@Table(name = "contracts")
public class Contract {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "project_id", nullable = false)
    private Long projectId;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ContractKind kind;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ContractStatus status;

    @Column(name = "signed_date")
    private LocalDate signedDate;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    /** In won, VAT excluded (공급가액). Null while negotiating. */
    private Long amount;

    /** For a CHANGE contract, the contract it changes; null otherwise. */
    @Column(name = "parent_contract_id")
    private Long parentContractId;

    /** The day a TERMINATED contract was ended; null otherwise. */
    @Column(name = "terminated_date")
    private LocalDate terminatedDate;

    @Column(length = 500)
    private String memo;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Contract() {
        // Required by JPA
    }

    public Contract(Long projectId, String name, ContractKind kind, ContractStatus status, LocalDate signedDate,
            LocalDate startDate, LocalDate endDate, Long amount, String memo) {
        this.projectId = projectId;
        this.name = name;
        this.kind = kind;
        this.status = status;
        this.signedDate = signedDate;
        this.startDate = startDate;
        this.endDate = endDate;
        this.amount = amount;
        this.memo = memo;
        this.createdAt = LocalDateTime.now();
    }

    /** True when the two inclusive periods share a day. */
    public boolean overlaps(LocalDate start, LocalDate end) {
        return !startDate.isAfter(end) && !endDate.isBefore(start);
    }

    public Long getId() { return id; }
    public Long getProjectId() { return projectId; }
    public String getName() { return name; }
    public ContractKind getKind() { return kind; }
    public ContractStatus getStatus() { return status; }
    public LocalDate getSignedDate() { return signedDate; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public Long getAmount() { return amount; }
    public Long getParentContractId() { return parentContractId; }
    public LocalDate getTerminatedDate() { return terminatedDate; }
    public String getMemo() { return memo; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    public void setName(String name) { this.name = name; }
    public void setKind(ContractKind kind) { this.kind = kind; }
    public void setStatus(ContractStatus status) { this.status = status; }
    public void setSignedDate(LocalDate signedDate) { this.signedDate = signedDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }
    public void setAmount(Long amount) { this.amount = amount; }
    public void setParentContractId(Long parentContractId) { this.parentContractId = parentContractId; }
    public void setTerminatedDate(LocalDate terminatedDate) { this.terminatedDate = terminatedDate; }
    public void setMemo(String memo) { this.memo = memo; }
}
