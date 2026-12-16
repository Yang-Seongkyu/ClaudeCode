package com.example.app.customer;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** One row of the "customers" table (고객사). Created by Flyway migration V7. */
@Entity
@Table(name = "customers")
public class Customer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String name;

    /** 사업자등록번호, free text such as 123-45-67890. */
    @Column(name = "business_number", length = 20)
    private String businessNumber;

    @Column(name = "contact_name", length = 50)
    private String contactName;

    @Column(name = "contact_phone", length = 30)
    private String contactPhone;

    @Column(name = "contact_email", length = 100)
    private String contactEmail;

    @Column(length = 500)
    private String memo;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Customer() {
        // Required by JPA
    }

    public Customer(String name, String businessNumber, String contactName, String contactPhone,
            String contactEmail, String memo) {
        this.name = name;
        this.businessNumber = businessNumber;
        this.contactName = contactName;
        this.contactPhone = contactPhone;
        this.contactEmail = contactEmail;
        this.memo = memo;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getBusinessNumber() { return businessNumber; }
    public String getContactName() { return contactName; }
    public String getContactPhone() { return contactPhone; }
    public String getContactEmail() { return contactEmail; }
    public String getMemo() { return memo; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    public void setName(String name) { this.name = name; }
    public void setBusinessNumber(String businessNumber) { this.businessNumber = businessNumber; }
    public void setContactName(String contactName) { this.contactName = contactName; }
    public void setContactPhone(String contactPhone) { this.contactPhone = contactPhone; }
    public void setContactEmail(String contactEmail) { this.contactEmail = contactEmail; }
    public void setMemo(String memo) { this.memo = memo; }
}
