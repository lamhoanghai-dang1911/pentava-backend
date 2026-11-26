package com.nqt.manage.usecase.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nqt.manage.usecase.boundary.AuthServiceGateway;
import com.nqt.manage.usecase.dto.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Service
public class AutomationSeedService {

    private final AuthServiceGateway authServiceGateway;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    @Value("${services.auth-uri:http://auth-service:8082}")
    private String authServiceUri;

    @Value("${services.onboarding-uri:http://onboarding-service:8083}")
    private String onboardingServiceUri;

    @Value("${services.shop-uri:http://shop-service:8087}")
    private String shopServiceUri;

    private static final List<String> VIETNAMESE_NAMES = List.of(
            "Minh Anh", "Hải Đăng", "Khánh Linh", "Tuấn Kiệt", "Bảo Ngọc",
            "Phương Thảo", "Gia Huy", "Thanh Trúc", "Đức Minh", "Hồng Nhung",
            "Quốc Bảo", "Mai Phương", "Hoàng Long", "Yến Nhi", "Trọng Hiếu",
            "Thùy Dương", "Nhật Minh", "Kim Ngân", "Quang Huy", "Diệu Linh",
            "Văn Khoa", "Ngọc Trâm", "Anh Dũng", "Tuyết Mai", "Thành Nam"
    );

    private static final List<String> PRIMARY_GOALS = List.of(
            "Bớt stress",
            "Ngủ tốt hơn",
            "Tập luyện đều đặn",
            "Cân bằng cảm xúc",
            "Cai nghiện màn hình"
    );

    private record RealisticShopScenario(long topupVnd, long rubyAmount, String packageCode, Long skinId, String skinName) {}

    private static final List<RealisticShopScenario> SHOP_SCENARIOS = List.of(
            new RealisticShopScenario(40_000L, 20L, null, 2L, "Khăn quàng vàng"),
            new RealisticShopScenario(50_000L, 25L, null, 3L, "Kính râm xanh"),
            new RealisticShopScenario(50_000L, 25L, null, 4L, "Kính râm vàng"),
            new RealisticShopScenario(60_000L, 30L, null, 5L, "Mũ lưỡi trai xanh"),
            new RealisticShopScenario(100_000L, 50L, "SMALL", 4L, "Kính râm vàng"),
            new RealisticShopScenario(100_000L, 50L, "SMALL", 9L, "Thùng cá carton"),
            new RealisticShopScenario(120_000L, 60L, null, 6L, "Vương miện hoàng gia"),
            new RealisticShopScenario(50_000L, 25L, null, 7L, "Cá xanh tươi"),
            new RealisticShopScenario(70_000L, 35L, null, 9L, "Thùng cá carton")
    );

    public AutomationSeedService(AuthServiceGateway authServiceGateway, ObjectMapper objectMapper) {
        this.authServiceGateway = authServiceGateway;
        this.objectMapper = objectMapper;
        this.restClient = RestClient.builder().build();
    }

    public SeedUsersReportResponseDTO executeSeed(List<String> emails, String defaultPassword, Boolean simulatePurchase) {
        String finalPassword = (defaultPassword != null && !defaultPassword.isBlank()) ? defaultPassword.trim() : "User@123";
        boolean doPurchase = !Boolean.FALSE.equals(simulatePurchase);

        List<SeedUserDetailDTO> details = new ArrayList<>();
        int createdCount = 0;
        int skippedCount = 0;
        int failedCount = 0;
        int basicPlanCount = 0;
        int goldPlanCount = 0;
        int premiumPlanCount = 0;
        long totalTopupVnd = 0L;
        long totalSubscriptionVnd = 0L;

        if (emails == null || emails.isEmpty()) {
            return SeedUsersReportResponseDTO.builder()
                    .totalSubmitted(0)
                    .details(Collections.emptyList())
                    .build();
        }

        for (String rawEmail : emails) {
            if (rawEmail == null || rawEmail.isBlank()) continue;
            String email = rawEmail.trim().toLowerCase();

            log.info("--- Bắt đầu xử lý tự động cho email: {} ---", email);

            // 1. Kiểm tra xem email đã tồn tại trong database trên VPS chưa
            boolean existed = authServiceGateway.getUserByEmail(email).isPresent();
            if (existed) {
                log.info("Email '{}' đã tồn tại trong database, bỏ qua.", email);
                skippedCount++;
                details.add(SeedUserDetailDTO.builder()
                        .email(email)
                        .status("SKIPPED_EXISTED")
                        .error("Email đã tồn tại trong cơ sở dữ liệu trên VPS")
                        .build());
                continue;
            }

            try {
                // 2. Tạo tài khoản trực tiếp qua auth-service (isVerified = true, không gửi SMTP rác)
                String randomName = VIETNAMESE_NAMES.get(ThreadLocalRandom.current().nextInt(VIETNAMESE_NAMES.size()));
                JsonNode seedAuthResp = callQuickSeedAuth(email, finalPassword, randomName);

                Long userId = seedAuthResp.path("userId").asLong();
                String accessToken = seedAuthResp.path("accessToken").asText();
                boolean alreadyExistedInAuth = seedAuthResp.path("alreadyExisted").asBoolean(false);

                if (alreadyExistedInAuth) {
                    skippedCount++;
                    details.add(SeedUserDetailDTO.builder()
                            .email(email)
                            .userId(userId)
                            .name(randomName)
                            .status("SKIPPED_EXISTED")
                            .error("Email đã tồn tại trong auth-service")
                            .build());
                    continue;
                }

                createdCount++;

                // 3. Thực hiện Onboarding tự động với DynamicTaskPool (useTemplate = true)
                String chosenGoal = PRIMARY_GOALS.get(ThreadLocalRandom.current().nextInt(PRIMARY_GOALS.size()));
                submitAutomatedOnboarding(accessToken, randomName, chosenGoal);
                log.info("Hoàn tất Onboarding cho user '{}' với mục tiêu '{}'", email, chosenGoal);

                // 4. Tự động hóa mua hàng (Gói cước & Nạp Ruby) nếu được bật
                String subPlan = null;
                Long subPrice = null;
                Long rubyTopup = null;
                Long rubyVnd = null;
                String itemBought = null;

                if (doPurchase) {
                    // A. Mua gói cước: 45% Basic (39k), 30% Gold (59k), 25% Premium (149k)
                    int subRoll = ThreadLocalRandom.current().nextInt(100);
                    if (subRoll < 45) {
                        subPlan = "BASIC";
                        subPrice = 39_000L;
                        basicPlanCount++;
                    } else if (subRoll < 75) {
                        subPlan = "GOLD";
                        subPrice = 59_000L;
                        goldPlanCount++;
                    } else {
                        subPlan = "PREMIUM";
                        subPrice = 149_000L;
                        premiumPlanCount++;
                    }
                    totalSubscriptionVnd += subPrice;
                    executeSubscriptionPurchase(accessToken, subPlan);

                    // B. Nạp Ruby theo giá đồ trong shop & Mua đồ
                    RealisticShopScenario scenario = SHOP_SCENARIOS.get(ThreadLocalRandom.current().nextInt(SHOP_SCENARIOS.size()));
                    rubyTopup = scenario.rubyAmount;
                    rubyVnd = scenario.topupVnd;
                    totalTopupVnd += rubyVnd;

                    executeRubyTopup(accessToken, scenario);
                    executeBuyShopItem(accessToken, scenario.skinId);
                    itemBought = scenario.skinName;

                    log.info("Hoàn tất mua gói {} và nạp {} Ruby mua '{}' cho user '{}'", subPlan, rubyTopup, itemBought, email);
                }

                details.add(SeedUserDetailDTO.builder()
                        .email(email)
                        .status("CREATED")
                        .userId(userId)
                        .name(randomName)
                        .primaryGoal(chosenGoal)
                        .subscriptionPlan(subPlan)
                        .subscriptionPriceVnd(subPrice)
                        .rubyToppedUp(rubyTopup)
                        .rubyTopupVnd(rubyVnd)
                        .itemPurchased(itemBought)
                        .build());

            } catch (Exception e) {
                log.error("Lỗi khi xử lý tự động cho email '{}': {}", email, e.getMessage(), e);
                failedCount++;
                details.add(SeedUserDetailDTO.builder()
                        .email(email)
                        .status("FAILED")
                        .error(e.getMessage())
                        .build());
            }
        }

        return SeedUsersReportResponseDTO.builder()
                .totalSubmitted(emails.size())
                .createdCount(createdCount)
                .skippedCount(skippedCount)
                .failedCount(failedCount)
                .basicPlanCount(basicPlanCount)
                .goldPlanCount(goldPlanCount)
                .premiumPlanCount(premiumPlanCount)
                .totalTopupVnd(totalTopupVnd)
                .totalSubscriptionVnd(totalSubscriptionVnd)
                .totalRevenueVnd(totalTopupVnd + totalSubscriptionVnd)
                .details(details)
                .build();
    }

    private JsonNode callQuickSeedAuth(String email, String password, String name) {
        String url = authServiceUri + "/api/auth/internal/quick-seed";
        Map<String, Object> body = Map.of(
                "email", email,
                "password", password,
                "name", name
        );

        String responseStr = restClient.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);

        try {
            return objectMapper.readTree(responseStr);
        } catch (Exception e) {
            throw new RuntimeException("Không thể parse phản hồi từ auth-service: " + responseStr, e);
        }
    }

    private void submitAutomatedOnboarding(String accessToken, String name, String goal) {
        String url = onboardingServiceUri + "/api/onboarding/submit";

        String gender = ThreadLocalRandom.current().nextBoolean() ? "Nam" : "Nữ";
        String age = ThreadLocalRandom.current().nextBoolean() ? "18-24" : "25-34";
        String routine = switch (ThreadLocalRandom.current().nextInt(3)) {
            case 0 -> "Nhẹ nhàng";
            case 1 -> "Cân bằng";
            default -> "Thử thách";
        };
        String sleepHours = switch (ThreadLocalRandom.current().nextInt(3)) {
            case 0 -> "5-6";
            case 1 -> "7-8";
            default -> "Không đều";
        };
        String exerciseFrequency = switch (ThreadLocalRandom.current().nextInt(3)) {
            case 0 -> "1-2/tuần";
            case 1 -> "3-4/tuần";
            default -> "Gần như không";
        };
        String stressFrequency = switch (ThreadLocalRandom.current().nextInt(3)) {
            case 0 -> "Vài lần/tuần";
            case 1 -> "Thỉnh thoảng";
            default -> "Gần như mỗi ngày";
        };
        String screenTime = switch (ThreadLocalRandom.current().nextInt(3)) {
            case 0 -> "5-8";
            case 1 -> "3-5";
            default -> "Trên 8";
        };
        String habitDuration = switch (ThreadLocalRandom.current().nextInt(3)) {
            case 0 -> "1 tuần";
            case 1 -> "2-3 tuần";
            default -> "Dài hơn";
        };
        List<String> freeTimes = switch (ThreadLocalRandom.current().nextInt(3)) {
            case 0 -> List.of("Tối");
            case 1 -> List.of("Sáng", "Tối");
            default -> List.of("Chiều", "Tối");
        };

        Map<String, Object> body = new HashMap<>();
        body.put("name", name);
        body.put("gender", gender);
        body.put("age", age);
        body.put("primaryGoal", goal);
        body.put("routineType", routine);
        body.put("sleepHours", sleepHours);
        body.put("exerciseFrequency", exerciseFrequency);
        body.put("stressFrequency", stressFrequency);
        body.put("screenTime", screenTime);
        body.put("habitDuration", habitDuration);
        body.put("freeTimes", freeTimes);
        body.put("useTemplate", true); // kích hoạt DynamicTaskPool, không gọi Groq

        restClient.post()
                .uri(url)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }

    private void executeSubscriptionPurchase(String accessToken, String planCode) {
        String initUrl = shopServiceUri + "/api/shop/subscription/init";
        Map<String, Object> initBody = Map.of("planCode", planCode);

        String initResp = restClient.post()
                .uri(initUrl)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(initBody)
                .retrieve()
                .body(String.class);

        try {
            JsonNode initJson = objectMapper.readTree(initResp);
            String txCode = initJson.path("transactionCode").asText();
            if (txCode == null || txCode.isBlank()) return;

            String confirmUrl = shopServiceUri + "/api/shop/subscription/mock-confirm/" + txCode;
            restClient.post()
                    .uri(confirmUrl)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.warn("Không thể hoàn tất mock confirm gói cước {}: {}", planCode, e.getMessage());
        }
    }

    private void executeRubyTopup(String accessToken, RealisticShopScenario scenario) {
        String initUrl = shopServiceUri + "/api/shop/topup/init";
        Map<String, Object> initBody = new HashMap<>();
        if (scenario.packageCode != null) {
            initBody.put("packageCode", scenario.packageCode);
        } else {
            initBody.put("amountVnd", scenario.topupVnd);
        }

        String initResp = restClient.post()
                .uri(initUrl)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(initBody)
                .retrieve()
                .body(String.class);

        try {
            JsonNode initJson = objectMapper.readTree(initResp);
            String txCode = initJson.path("transactionCode").asText();
            if (txCode == null || txCode.isBlank()) return;

            String confirmUrl = shopServiceUri + "/api/shop/topup/mock-confirm/" + txCode;
            restClient.post()
                    .uri(confirmUrl)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.warn("Không thể hoàn tất mock confirm nạp Ruby: {}", e.getMessage());
        }
    }

    private void executeBuyShopItem(String accessToken, Long skinId) {
        if (skinId == null) return;
        try {
            String buyUrl = shopServiceUri + "/api/shop/items/" + skinId + "/buy";
            restClient.post()
                    .uri(buyUrl)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.warn("Không thể hoàn tất mua skin {}: {}", skinId, e.getMessage());
        }
    }
}
