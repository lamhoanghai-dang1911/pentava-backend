package com.nqt.auth.usecase.boundary;

import com.nqt.auth.usecase.dto.QuickSeedUserRequestDTO;
import com.nqt.auth.usecase.dto.QuickSeedUserResponseDTO;

public interface QuickSeedInputPort {
    QuickSeedUserResponseDTO quickSeed(QuickSeedUserRequestDTO requestDTO);
}
