package com.nqt.shop.usecase.interactor;

import com.nqt.shop.domain.model.RubyPackage;
import com.nqt.shop.domain.model.TopupStatus;
import com.nqt.shop.infrastructure.persistence.entity.TopupTransactionEntity;
import com.nqt.shop.infrastructure.persistence.entity.UserWalletEntity;
import com.nqt.shop.infrastructure.persistence.repository.TopupTransactionRepository;
import com.nqt.shop.infrastructure.persistence.repository.UserWalletRepository;
import com.nqt.shop.usecase.boundary.ShopWalletInputPort;
import com.nqt.shop.usecase.dto.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ShopWalletInteractor implements ShopWalletInputPort {

    public static final long BASE_VND_PER_RUBY = 2000L;
    public static final long MIN_RUBY = 10L;
    public static final long MIN_AMOUNT_VND = 20000L;

    private final UserWalletRepository userWalletRepository;
    private final TopupTransactionRepository topupTransactionRepository;
    private final com.nqt.shop.infrastructure.persistence.repository.SubscriptionOrderRepository subscriptionOrderRepository;
    private final com.nqt.shop.usecase.boundary.SubscriptionInputPort subscriptionInputPort;
    private final com.nqt.shop.infrastructure.security.CurrentUserProvider currentUserProvider;
    @org.springframework.context.annotation.Lazy
    private final com.nqt.shop.usecase.boundary.CashflowInputPort cashflowInputPort;

    @Value("${sepay.api-key:your_sepay_api_key_here}")
    private String sepayApiKey;

    @Value("${sepay.bank-code:MBBank}")
    private String sepayBankCode;

    @Value("${sepay.account-number:0123456789}")
    private String sepayAccountNumber;

    @Value("${sepay.account-name:PENTAVA}")
    private String sepayAccountName;

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern CODE_PATTERN = Pattern.compile("PENTAVA\\d+", Pattern.CASE_INSENSITIVE);

    @Override
    @Transactional
    public WalletResponseDTO getWallet(Long userId) {
        UserWalletEntity wallet = userWalletRepository.findByUserId(userId)
                .orElseGet(() -> userWalletRepository.save(UserWalletEntity.builder()
                        .userId(userId)
                        .rubyBalance(0)
                        .updatedAt(LocalDateTime.now())
                        .build()));

        return WalletResponseDTO.builder()
                .userId(wallet.getUserId())
                .rubyBalance(wallet.getRubyBalance())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public RubyTopupPricingResponseDTO getTopupPricing() {
        List<RubyPackageDTO> packageDTOs = Arrays.stream(RubyPackage.values())
                .map(p -> RubyPackageDTO.builder()
                        .code(p.getCode())
                        .name(p.getName())
                        .rubyAmount(p.getRubyAmount())
                        .priceVnd(p.getPriceVnd())
                        .originalPriceVnd(p.getRubyAmount() * BASE_VND_PER_RUBY)
                        .discountVnd(p.getDiscountVnd())
                        .bonusRuby(p.getBonusRuby())
                        .description(p.getDescription())
                        .isPopular(p.isPopular())
                        .isBestValue(p.isBestValue())
                        .build())
                .toList();

        return RubyTopupPricingResponseDTO.builder()
                .baseRateVndPerRuby(BASE_VND_PER_RUBY)
                .minCustomTopupVnd(MIN_AMOUNT_VND)
                .minCustomTopupRuby(MIN_RUBY)
                .customTopupRule("10 ruby = 20.000 VNĐ (1 ruby = 2.000 VNĐ, tối thiểu 10 ruby)")
                .packages(packageDTOs)
                .build();
    }

    @Override
    @Transactional
    public TopupInitResponseDTO initTopup(Long userId, Long amountVnd) {
        return initTopup(userId, TopupInitRequestDTO.builder().amountVnd(amountVnd).build());
    }

    @Override
    @Transactional
    public TopupInitResponseDTO initTopup(Long userId, TopupInitRequestDTO request) {
        if (request == null) {
            throw new IllegalArgumentException("Yêu cầu nạp tiền không hợp lệ");
        }

        String packageCode;
        String packageName;
        String description;
        long amountVnd;
        long rubyAmount;

        // 1. Trường hợp người dùng chọn gói nạp Ruby
        if (request.getPackageCode() != null && !request.getPackageCode().isBlank()) {
            RubyPackage pack = RubyPackage.fromCode(request.getPackageCode())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Gói nạp Ruby không hợp lệ: '" + request.getPackageCode()
                                    + "'. Các gói hợp lệ: SMALL, MEDIUM, LARGE"));
            packageCode = pack.getCode();
            packageName = pack.getName();
            amountVnd = pack.getPriceVnd();
            rubyAmount = pack.getRubyAmount();
            description = pack.getDescription();
        }
        // 2. Trường hợp nạp lẻ hoặc người dùng truyền số tiền VNĐ
        else if (request.getAmountVnd() != null && request.getAmountVnd() > 0) {
            Optional<RubyPackage> matchedPack = RubyPackage.fromAmountVnd(request.getAmountVnd());
            if (matchedPack.isPresent()) {
                RubyPackage pack = matchedPack.get();
                packageCode = pack.getCode();
                packageName = pack.getName();
                amountVnd = pack.getPriceVnd();
                rubyAmount = pack.getRubyAmount();
                description = pack.getDescription();
            } else {
                if (request.getAmountVnd() < MIN_AMOUNT_VND) {
                    throw new IllegalArgumentException("Số tiền nạp tối thiểu là 20.000 VNĐ (tương đương 10 Ruby)");
                }
                if (request.getAmountVnd() % BASE_VND_PER_RUBY != 0) {
                    throw new IllegalArgumentException(
                            "Số tiền nạp lẻ phải là bội số của 2.000 VNĐ (10 Ruby = 20.000 VNĐ)");
                }
                packageCode = "CUSTOM";
                packageName = "Nạp lẻ";
                amountVnd = request.getAmountVnd();
                rubyAmount = amountVnd / BASE_VND_PER_RUBY;
                description = String.format("Nạp lẻ %d Ruby = %,d VNĐ", rubyAmount, amountVnd);
            }
        }
        // 3. Trường hợp nạp lẻ truyền số Ruby mong muốn
        else if (request.getRubyAmount() != null && request.getRubyAmount() > 0) {
            Optional<RubyPackage> matchedPack = RubyPackage.fromRubyAmount(request.getRubyAmount());
            if (matchedPack.isPresent()) {
                RubyPackage pack = matchedPack.get();
                packageCode = pack.getCode();
                packageName = pack.getName();
                amountVnd = pack.getPriceVnd();
                rubyAmount = pack.getRubyAmount();
                description = pack.getDescription();
            } else {
                if (request.getRubyAmount() < MIN_RUBY) {
                    throw new IllegalArgumentException("Số Ruby nạp tối thiểu là 10 Ruby (tương đương 20.000 VNĐ)");
                }
                packageCode = "CUSTOM";
                packageName = "Nạp lẻ";
                rubyAmount = request.getRubyAmount();
                amountVnd = rubyAmount * BASE_VND_PER_RUBY;
                description = String.format("Nạp lẻ %d Ruby = %,d VNĐ", rubyAmount, amountVnd);
            }
        }
        // 4. Không có thông tin hợp lệ
        else {
            throw new IllegalArgumentException(
                    "Vui lòng chọn gói nạp Ruby (SMALL, MEDIUM, LARGE) hoặc nhập số tiền nạp lẻ (tối thiểu 20.000 VNĐ = 10 Ruby)");
        }

        // Sinh mã giao dịch: ví dụ PENTAVA849201
        String txCode = "PENTAVA" + (100000 + RANDOM.nextInt(900000));

        LocalDateTime createdTime = currentUserProvider != null
                ? currentUserProvider.getCustomTimestamp().orElse(LocalDateTime.now())
                : LocalDateTime.now();

        TopupTransactionEntity tx = TopupTransactionEntity.builder()
                .userId(userId)
                .transactionCode(txCode)
                .amountVnd(amountVnd)
                .rubyAmount(rubyAmount)
                .packageCode(packageCode)
                .packageName(packageName)
                .status(TopupStatus.PENDING)
                .paymentMethod("SEPAY")
                .bankCode(sepayBankCode)
                .accountNumber(sepayAccountNumber)
                .accountName(sepayAccountName)
                .createdAt(createdTime)
                .build();

        TopupTransactionEntity savedTx = topupTransactionRepository.save(tx);
        try {
            cashflowInputPort.recordTopupPending(savedTx);
        } catch (Exception e) {
            log.warn("Không thể ghi nhận cashflow pending: {}", e.getMessage());
        }

        // Sinh URL mã QR SePay
        String qrUrl = String.format(
                "https://qr.sepay.vn/img?acc=%s&bank=%s&amount=%d&des=%s&template=compact",
                URLEncoder.encode(sepayAccountNumber, StandardCharsets.UTF_8),
                URLEncoder.encode(sepayBankCode, StandardCharsets.UTF_8),
                amountVnd,
                URLEncoder.encode(txCode, StandardCharsets.UTF_8));

        log.info("Initialized topup for user {}: txCode={}, package={}, amountVnd={}, rubyAmount={}",
                userId, txCode, packageCode, amountVnd, rubyAmount);

        return TopupInitResponseDTO.builder()
                .transactionCode(txCode)
                .amountVnd(amountVnd)
                .rubyAmount(rubyAmount)
                .packageCode(packageCode)
                .packageName(packageName)
                .description(description)
                .bankCode(sepayBankCode)
                .accountNumber(sepayAccountNumber)
                .accountName(sepayAccountName)
                .transferContent(txCode)
                .qrCodeUrl(qrUrl)
                .status(TopupStatus.PENDING)
                .build();
    }

    @Override
    @Transactional
    public void handleSepayWebhook(SepayWebhookPayloadDTO payload, String authHeader) {
        log.info("Received SePay webhook: {}", payload);

        // Xác thực API Key từ SePay header (constant-time comparison, không log secret)
        if (sepayApiKey != null && !sepayApiKey.isBlank() && !"your_sepay_api_key_here".equals(sepayApiKey)) {
            if (!isValidSepayAuthHeader(authHeader)) {
                log.warn("Unauthorized SePay webhook call rejected (missing or invalid Authorization header)");
                throw new IllegalStateException("Unauthorized SePay Webhook");
            }
        }

        if (payload == null || !"in".equalsIgnoreCase(payload.getTransferType())) {
            log.info("Bỏ qua giao dịch không phải chiều tiền vào (in): {}", payload);
            return;
        }

        // Tìm mã giao dịch trong nội dung chuyển khoản
        String foundCode = extractTransactionCode(payload.getContent());
        if (foundCode == null && payload.getCode() != null) {
            foundCode = extractTransactionCode(payload.getCode());
        }

        if (foundCode == null) {
            log.warn("Không tìm thấy mã giao dịch PENTAVA trong nội dung: {}", payload.getContent());
            return;
        }

        String finalTxCode = foundCode.toUpperCase();
        // Khóa bản ghi giao dịch bằng PESSIMISTIC_WRITE (SELECT ... FOR UPDATE) để chống race condition khi SePay retry đồng thời
        TopupTransactionEntity tx = topupTransactionRepository.findByTransactionCodeForUpdate(finalTxCode)
                .orElse(null);

        if (tx == null) {
            com.nqt.shop.infrastructure.persistence.entity.SubscriptionOrderEntity subOrder = subscriptionOrderRepository
                    .findByTransactionCodeForUpdate(finalTxCode)
                    .orElse(null);

            if (subOrder != null) {
                log.info("Xác thực thấy mã giao dịch {} thuộc đơn mua gói cước (Plan: {}). Chuyển tiếp xử lý...",
                        finalTxCode, subOrder.getPlan().getCode());
                subscriptionInputPort.processSubscriptionOrderPayment(subOrder, payload);
                return;
            }

            log.warn("Không tìm thấy giao dịch nạp Ruby hoặc mua gói cước với mã: {}", finalTxCode);
            return;
        }

        if (tx.getStatus() == TopupStatus.SUCCESS) {
            log.info("Giao dịch {} đã được xử lý thành công trước đó", finalTxCode);
            return;
        }

        long transferred = payload.getTransferAmount() != null ? payload.getTransferAmount() : 0L;
        if (transferred < tx.getAmountVnd()) {
            log.warn("Số tiền chuyển ({} VNĐ) nhỏ hơn số tiền yêu cầu ({} VNĐ) cho mã {}",
                    transferred, tx.getAmountVnd(), finalTxCode);
            return;
        }

        // Thành công: Cập nhật trạng thái và cộng Ruby vào ví
        LocalDateTime completedTime = (currentUserProvider != null && currentUserProvider.getCustomTimestamp().isPresent())
                ? currentUserProvider.getCustomTimestamp().get()
                : (tx.getCreatedAt() != null ? tx.getCreatedAt().plusMinutes(2) : LocalDateTime.now());

        tx.setStatus(TopupStatus.SUCCESS);
        tx.setCompletedAt(completedTime);
        tx.setSepayReferenceCode(payload.getReferenceCode());
        topupTransactionRepository.save(tx);

        creditRubyToUser(tx.getUserId(), tx.getRubyAmount());
        try {
            cashflowInputPort.recordTopupSuccess(tx);
        } catch (Exception e) {
            log.warn("Không thể ghi nhận cashflow success: {}", e.getMessage());
        }
        log.info("Processed SePay topup successfully: txCode={}, userId={}, rubyAdded={}",
                finalTxCode, tx.getUserId(), tx.getRubyAmount());
    }

    @Override
    @Transactional
    public void mockConfirmTopup(String transactionCode) {
        TopupTransactionEntity tx = topupTransactionRepository.findByTransactionCodeForUpdate(transactionCode.toUpperCase())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy giao dịch: " + transactionCode));

        if (tx.getStatus() == TopupStatus.SUCCESS) {
            log.info("Giao dịch {} đã hoàn thành trước đó", transactionCode);
            return;
        }

        LocalDateTime completedTime = (currentUserProvider != null && currentUserProvider.getCustomTimestamp().isPresent())
                ? currentUserProvider.getCustomTimestamp().get()
                : (tx.getCreatedAt() != null ? tx.getCreatedAt().plusMinutes(2) : LocalDateTime.now());

        tx.setStatus(TopupStatus.SUCCESS);
        tx.setCompletedAt(completedTime);
        topupTransactionRepository.save(tx);

        creditRubyToUser(tx.getUserId(), tx.getRubyAmount());
        try {
            cashflowInputPort.recordTopupSuccess(tx);
        } catch (Exception e) {
            log.warn("Không thể ghi nhận cashflow success cho mock: {}", e.getMessage());
        }
        log.info("Mock confirmed topup: txCode={}, userId={}, rubyAdded={}",
                transactionCode, tx.getUserId(), tx.getRubyAmount());
    }

    @Override
    @Transactional(readOnly = true)
    public List<TopupHistoryResponseDTO> getTopupHistory(Long userId) {
        return topupTransactionRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(tx -> TopupHistoryResponseDTO.builder()
                        .id(tx.getId())
                        .transactionCode(tx.getTransactionCode())
                        .amountVnd(tx.getAmountVnd())
                        .rubyAmount(tx.getRubyAmount())
                        .packageCode(tx.getPackageCode())
                        .packageName(tx.getPackageName())
                        .status(tx.getStatus())
                        .paymentMethod(tx.getPaymentMethod())
                        .createdAt(tx.getCreatedAt())
                        .completedAt(tx.getCompletedAt())
                        .build())
                .collect(Collectors.toList());
    }

    private void creditRubyToUser(Long userId, long rubyAmount) {
        UserWalletEntity wallet = userWalletRepository.findByUserIdForUpdate(userId)
                .orElseGet(() -> UserWalletEntity.builder()
                        .userId(userId)
                        .rubyBalance(0)
                        .updatedAt(LocalDateTime.now())
                        .build());

        wallet.setRubyBalance(wallet.getRubyBalance() + rubyAmount);
        wallet.setUpdatedAt(LocalDateTime.now());
        userWalletRepository.save(wallet);
    }

    private boolean isValidSepayAuthHeader(String authHeader) {
        if (authHeader == null || authHeader.isBlank()) {
            return false;
        }
        String trimmed = authHeader.trim();
        String providedKey = trimmed;
        if (trimmed.length() > 7 && trimmed.regionMatches(true, 0, "Apikey ", 0, 7)) {
            providedKey = trimmed.substring(7).trim();
        }
        return MessageDigest.isEqual(
                providedKey.getBytes(StandardCharsets.UTF_8),
                sepayApiKey.getBytes(StandardCharsets.UTF_8)
        );
    }

    private String extractTransactionCode(String content) {
        if (content == null) {
            return null;
        }
        Matcher matcher = CODE_PATTERN.matcher(content);
        if (matcher.find()) {
            return matcher.group();
        }
        return null;
    }
}
