package com.nqt.manage.usecase.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SeedUserDetailDTO {
    private String email;
    private String status; // CREATED, SKIPPED_EXISTED, FAILED
    private Long userId;
    private String name;
    private String primaryGoal;
    private String subscriptionPlan;
    private Long subscriptionPriceVnd;
    private Long rubyToppedUp;
    private Long rubyTopupVnd;
    private String itemPurchased;
    private String error;
}
