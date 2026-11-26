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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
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

    private enum ActionType {
        BUY_SUBSCRIPTION,
        TOPUP_RUBY,
        BUY_SKIN
    }

    private static class ScheduledAction {
        ActionType type;
        LocalDateTime timestamp;
        String accessToken;
        SeedUserDetailDTO userDetail;
        String planCode;
        RealisticShopScenario shopScenario;

        ScheduledAction(ActionType type, LocalDateTime timestamp, String accessToken,
                        SeedUserDetailDTO userDetail, String planCode, RealisticShopScenario shopScenario) {
            this.type = type;
            this.timestamp = timestamp;
            this.accessToken = accessToken;
            this.userDetail = userDetail;
            this.planCode = planCode;
            this.shopScenario = shopScenario;
        }
    }

    public AutomationSeedService(AuthServiceGateway authServiceGateway, ObjectMapper objectMapper) {
        this.authServiceGateway = authServiceGateway;
        this.objectMapper = objectMapper;
        this.restClient = RestClient.builder().build();
    }

    public SeedUsersReportResponseDTO executeSeed(List<SeedUserItemDTO> userItems, Integer spreadDays,
                                                  String defaultPassword, Boolean simulatePurchase) {
        String finalPassword = (defaultPassword != null && !defaultPassword.isBlank()) ? defaultPassword.trim() : "User@123";
        boolean doPurchase = !Boolean.FALSE.equals(simulatePurchase);
        int days = (spreadDays != null && spreadDays > 0) ? spreadDays : 14;

        List<SeedUserDetailDTO> details = new ArrayList<>();
        int createdCount = 0;
        int skippedCount = 0;
        int failedCount = 0;
        int basicPlanCount = 0;
        int goldPlanCount = 0;
        int premiumPlanCount = 0;
        long totalTopupVnd = 0L;
        long totalSubscriptionVnd = 0L;

        if (userItems == null || userItems.isEmpty()) {
            return SeedUsersReportResponseDTO.builder()
                    .totalSubmitted(0)
                    .details(Collections.emptyList())
                    .build();
        }

        int totalUsers = userItems.size();
        LocalDate today = LocalDate.now();
        List<ScheduledAction> actionQueue = new ArrayList<>();

        // GIAI ĐOẠN 1: Tạo tài khoản & Onboarding rải rác trong 14 ngày qua
        for (int i = 0; i < totalUsers; i++) {
            SeedUserItemDTO item = userItems.get(i);
            if (item == null || item.getEmail() == null || item.getEmail().isBlank()) continue;
            String email = item.getEmail().trim().toLowerCase();

            // Tính toán ngày đăng ký phân bổ từ (today - days + 1) đến today
            int baseDayIndex = (int) Math.round(((double) i / Math.max(1, totalUsers - 1)) * (days - 1));
            // Thêm độ lệch ngẫu nhiên 1 ngày để không quá cứng nhắc
            int jitter = ThreadLocalRandom.current().nextInt(-1, 2);
            int finalDayOffset = Math.max(0, Math.min(days - 1, baseDayIndex + jitter));
            LocalDate userRegDate = today.minusDays((days - 1) - finalDayOffset);
            LocalDateTime regTimestamp = generateRealisticTime(userRegDate);

            log.info("--- Xử lý user [{}/{}]: {} (Thời gian giả lập: {}) ---", i + 1, totalUsers, email, regTimestamp);

            // Kiểm tra trùng
            if (authServiceGateway.getUserByEmail(email).isPresent()) {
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
                // Xác định tên người dùng (từ input hoặc random)
                String resolvedName = (item.getName() != null && !item.getName().isBlank())
                        ? item.getName().trim()
                        : VIETNAMESE_NAMES.get(ThreadLocalRandom.current().nextInt(VIETNAMESE_NAMES.size()));

                // Tạo tài khoản trong auth-service với timestamp trong quá khứ
                JsonNode seedAuthResp = callQuickSeedAuth(email, finalPassword, resolvedName, regTimestamp);

                Long userId = seedAuthResp.path("userId").asLong();
                String accessToken = seedAuthResp.path("accessToken").asText();
                boolean alreadyExistedInAuth = seedAuthResp.path("alreadyExisted").asBoolean(false);

                if (alreadyExistedInAuth) {
                    skippedCount++;
                    details.add(SeedUserDetailDTO.builder()
                            .email(email)
                            .userId(userId)
                            .name(resolvedName)
                            .status("SKIPPED_EXISTED")
                            .error("Email đã tồn tại trong auth-service")
                            .build());
                    continue;
                }

                createdCount++;

                // Onboarding với DynamicTaskPool (thời gian sau đăng ký 2 - 5 phút)
                LocalDateTime onboardTime = regTimestamp.plusMinutes(ThreadLocalRandom.current().nextInt(2, 6));
                String chosenGoal = PRIMARY_GOALS.get(ThreadLocalRandom.current().nextInt(PRIMARY_GOALS.size()));
                submitAutomatedOnboarding(accessToken, resolvedName, chosenGoal, onboardTime);

                SeedUserDetailDTO userDetail = SeedUserDetailDTO.builder()
                        .email(email)
                        .status("CREATED")
                        .userId(userId)
                        .name(resolvedName)
                        .primaryGoal(chosenGoal)
                        .build();
                details.add(userDetail);

                // Lên kế hoạch các hành động mua hàng (được lên lịch để lát sau xáo trộn xen kẽ)
                if (doPurchase) {
                    // 1. Gói cước: 45% Basic, 30% Gold, 25% Premium
                    int subRoll = ThreadLocalRandom.current().nextInt(100);
                    String subPlan;
                    long subPrice;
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
                    userDetail.setSubscriptionPlan(subPlan);
                    userDetail.setSubscriptionPriceVnd(subPrice);

                    // Thời gian mua gói: sau onboarding ngẫu nhiên từ 5 phút đến vài tiếng
                    LocalDateTime subTime = onboardTime.plusMinutes(ThreadLocalRandom.current().nextInt(5, 180));
                    if (subTime.isAfter(LocalDateTime.now())) subTime = LocalDateTime.now().minusMinutes(ThreadLocalRandom.current().nextInt(5, 30));
                    actionQueue.add(new ScheduledAction(ActionType.BUY_SUBSCRIPTION, subTime, accessToken, userDetail, subPlan, null));

                    // 2. Nạp Ruby & Mua Skin
                    RealisticShopScenario scenario = SHOP_SCENARIOS.get(ThreadLocalRandom.current().nextInt(SHOP_SCENARIOS.size()));
                    totalTopupVnd += scenario.topupVnd;
                    userDetail.setRubyToppedUp(scenario.rubyAmount);
                    userDetail.setRubyTopupVnd(scenario.topupVnd);
                    userDetail.setItemPurchased(scenario.skinName);

                    // Thời gian nạp Ruby: sau khi onboard từ 15 phút đến nửa ngày
                    LocalDateTime topupTime = onboardTime.plusMinutes(ThreadLocalRandom.current().nextInt(15, 360));
                    if (topupTime.isAfter(LocalDateTime.now())) topupTime = LocalDateTime.now().minusMinutes(ThreadLocalRandom.current().nextInt(10, 45));
                    actionQueue.add(new ScheduledAction(ActionType.TOPUP_RUBY, topupTime, accessToken, userDetail, null, scenario));

                    // Thời gian mua Skin: sau khi nạp Ruby từ 2 đến 10 phút
                    LocalDateTime skinTime = topupTime.plusMinutes(ThreadLocalRandom.current().nextInt(2, 11));
                    if (skinTime.isAfter(LocalDateTime.now())) skinTime = LocalDateTime.now().minusMinutes(ThreadLocalRandom.current().nextInt(1, 9));
                    actionQueue.add(new ScheduledAction(ActionType.BUY_SKIN, skinTime, accessToken, userDetail, null, scenario));
                }

            } catch (Exception e) {
                log.error("Lỗi khi tạo user cho email '{}': {}", email, e.getMessage(), e);
                failedCount++;
                details.add(SeedUserDetailDTO.builder()
                        .email(email)
                        .status("FAILED")
                        .error(e.getMessage())
                        .build());
            }
        }

        // GIAI ĐOẠN 2: XẾP HÀNG ĐỢI VÀ XÁO TRỘN XEN KẼ "MẤT TRẬT TỰ" THEO TRỤC THỜI GIAN
        // Sắp xếp các hành động mua hàng của TẤT CẢ các user theo mốc thời gian tăng dần.
        // Nhờ vậy, User A mua gói -> User B nạp ruby -> User C mua gói -> User B mua skin... đan xen hoàn toàn tự nhiên!
        actionQueue.sort(Comparator.comparing(a -> a.timestamp));

        log.info("Bắt đầu thực thi {} hành động giao dịch xen kẽ trên dòng thời gian 14 ngày...", actionQueue.size());

        for (ScheduledAction action : actionQueue) {
            String timeStr = action.timestamp.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            try {
                switch (action.type) {
                    case BUY_SUBSCRIPTION -> {
                        log.info("[{}] User '{}' mua gói cước {}", timeStr, action.userDetail.getEmail(), action.planCode);
                        executeSubscriptionPurchase(action.accessToken, action.planCode, action.timestamp);
                    }
                    case TOPUP_RUBY -> {
                        log.info("[{}] User '{}' nạp {} VNĐ ({} Ruby)", timeStr, action.userDetail.getEmail(),
                                action.shopScenario.topupVnd, action.shopScenario.rubyAmount);
                        executeRubyTopup(action.accessToken, action.shopScenario, action.timestamp);
                    }
                    case BUY_SKIN -> {
                        log.info("[{}] User '{}' mua skin '{}'", timeStr, action.userDetail.getEmail(), action.shopScenario.skinName);
                        executeBuyShopItem(action.accessToken, action.shopScenario.skinId, action.timestamp);
                    }
                }
            } catch (Exception e) {
                log.warn("Lỗi khi thực thi action {} cho user {}: {}", action.type, action.userDetail.getEmail(), e.getMessage());
            }
        }

        log.info("Hoàn tất quy trình tự động hóa cho {} user!", totalUsers);

        return SeedUsersReportResponseDTO.builder()
                .totalSubmitted(totalUsers)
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

    /**
     * Sinh mốc giờ hoạt động tự nhiên của con người trong ngày:
     * - Sáng: 08:30 - 11:30 (20%)
     * - Trưa: 12:00 - 13:30 (25%)
     * - Chiều: 14:30 - 17:30 (20%)
     * - Tối / Đêm: 19:30 - 23:15 (35%)
     */
    private LocalDateTime generateRealisticTime(LocalDate date) {
        int roll = ThreadLocalRandom.current().nextInt(100);
        int hour;
        int minute = ThreadLocalRandom.current().nextInt(60);
        int second = ThreadLocalRandom.current().nextInt(60);

        if (roll < 20) {
            // Sáng: 08:30 - 11:30
            hour = ThreadLocalRandom.current().nextInt(8, 12);
            if (hour == 8) minute = ThreadLocalRandom.current().nextInt(30, 60);
            if (hour == 11) minute = ThreadLocalRandom.current().nextInt(0, 31);
        } else if (roll < 45) {
            // Trưa: 12:00 - 13:30
            hour = ThreadLocalRandom.current().nextInt(12, 14);
            if (hour == 13) minute = ThreadLocalRandom.current().nextInt(0, 31);
        } else if (roll < 65) {
            // Chiều: 14:30 - 17:30
            hour = ThreadLocalRandom.current().nextInt(14, 18);
            if (hour == 14) minute = ThreadLocalRandom.current().nextInt(30, 60);
            if (hour == 17) minute = ThreadLocalRandom.current().nextInt(0, 31);
        } else {
            // Tối: 19:30 - 23:15
            hour = ThreadLocalRandom.current().nextInt(19, 24);
            if (hour == 19) minute = ThreadLocalRandom.current().nextInt(30, 60);
            if (hour == 23) minute = ThreadLocalRandom.current().nextInt(0, 16);
        }

        LocalDateTime dt = date.atTime(hour, minute, second);
        LocalDateTime now = LocalDateTime.now();
        if (dt.isAfter(now)) {
            dt = now.minusMinutes(ThreadLocalRandom.current().nextInt(5, 60));
        }
        return dt;
    }

    private JsonNode callQuickSeedAuth(String email, String password, String name, LocalDateTime createdAt) {
        String url = authServiceUri + "/api/auth/internal/quick-seed";
        Map<String, Object> body = new HashMap<>();
        body.put("email", email);
        body.put("password", password);
        body.put("name", name);
        if (createdAt != null) {
            body.put("createdAt", createdAt.toString());
        }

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

    private void submitAutomatedOnboarding(String accessToken, String name, String goal, LocalDateTime createdAt) {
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
        body.put("useTemplate", true);
        if (createdAt != null) {
            body.put("createdAt", createdAt.toString());
        }

        restClient.post()
                .uri(url)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }

    private void executeSubscriptionPurchase(String accessToken, String planCode, LocalDateTime timestamp) {
        String initUrl = shopServiceUri + "/api/shop/subscription/init";
        Map<String, Object> initBody = Map.of("planCode", planCode);

        var req = restClient.post()
                .uri(initUrl)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON);
        if (timestamp != null) {
            req.header("X-Custom-Timestamp", timestamp.toString());
        }

        String initResp = req.body(initBody)
                .retrieve()
                .body(String.class);

        try {
            JsonNode initJson = objectMapper.readTree(initResp);
            String txCode = initJson.path("transactionCode").asText();
            if (txCode == null || txCode.isBlank()) return;

            String confirmUrl = shopServiceUri + "/api/shop/subscription/mock-confirm/" + txCode;
            var confirmReq = restClient.post()
                    .uri(confirmUrl)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
            if (timestamp != null) {
                confirmReq.header("X-Custom-Timestamp", timestamp.toString());
            }
            confirmReq.retrieve().toBodilessEntity();
        } catch (Exception e) {
            log.warn("Không thể hoàn tất mock confirm gói cước {}: {}", planCode, e.getMessage());
        }
    }

    private void executeRubyTopup(String accessToken, RealisticShopScenario scenario, LocalDateTime timestamp) {
        String initUrl = shopServiceUri + "/api/shop/topup/init";
        Map<String, Object> initBody = new HashMap<>();
        if (scenario.packageCode != null) {
            initBody.put("packageCode", scenario.packageCode);
        } else {
            initBody.put("amountVnd", scenario.topupVnd);
        }

        var req = restClient.post()
                .uri(initUrl)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON);
        if (timestamp != null) {
            req.header("X-Custom-Timestamp", timestamp.toString());
        }

        String initResp = req.body(initBody)
                .retrieve()
                .body(String.class);

        try {
            JsonNode initJson = objectMapper.readTree(initResp);
            String txCode = initJson.path("transactionCode").asText();
            if (txCode == null || txCode.isBlank()) return;

            String confirmUrl = shopServiceUri + "/api/shop/topup/mock-confirm/" + txCode;
            var confirmReq = restClient.post()
                    .uri(confirmUrl)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
            if (timestamp != null) {
                confirmReq.header("X-Custom-Timestamp", timestamp.toString());
            }
            confirmReq.retrieve().toBodilessEntity();
        } catch (Exception e) {
            log.warn("Không thể hoàn tất mock confirm nạp Ruby: {}", e.getMessage());
        }
    }

    private void executeBuyShopItem(String accessToken, Long skinId, LocalDateTime timestamp) {
        if (skinId == null) return;
        try {
            String buyUrl = shopServiceUri + "/api/shop/items/" + skinId + "/buy";
            var req = restClient.post()
                    .uri(buyUrl)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
            if (timestamp != null) {
                req.header("X-Custom-Timestamp", timestamp.toString());
            }
            req.retrieve().toBodilessEntity();
        } catch (Exception e) {
            log.warn("Không thể hoàn tất mua skin {}: {}", skinId, e.getMessage());
        }
    }
}
