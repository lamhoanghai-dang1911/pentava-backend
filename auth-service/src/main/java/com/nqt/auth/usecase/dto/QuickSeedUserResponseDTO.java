package com.nqt.auth.usecase.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QuickSeedUserResponseDTO {
    private Long userId;
    private String email;
    private String name;
    private String role;
    private String accessToken;
    private boolean isAlreadyExisted;
    private boolean hasCompletedOnboarding;
}
