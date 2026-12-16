package com.example.app.customer;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * A contract as the API returns it, with its project and customer names for lists. warnings is filled
 * after a save when the period leaves the project period or overlaps another signed contract; the save
 * still happens.
 */
public record ContractResponse(
        Long id,
        Long projectId,
        String projectName,
        Long customerId,
        String customerName,
        String name,
        ContractKind kind,
        String kindLabel,
        ContractStatus status,
        String statusLabel,
        LocalDate signedDate,
        LocalDate startDate,
        LocalDate endDate,
        Long amount,
        String memo,
        LocalDateTime createdAt,
        List<String> warnings) {
}
