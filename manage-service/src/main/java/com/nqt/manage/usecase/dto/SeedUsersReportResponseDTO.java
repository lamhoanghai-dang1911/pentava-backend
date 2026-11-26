package com.nqt.manage.usecase.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SeedUsersReportResponseDTO {
    private int totalSubmitted;
    private int createdCount;
    private int skippedCount;
    private int failedCount;
    private int basicPlanCount;
    private int goldPlanCount;
    private int premiumPlanCount;
    private long totalTopupVnd;
    private long totalSubscriptionVnd;
    private long totalRevenueVnd;
    private List<SeedUserDetailDTO> details;
}
