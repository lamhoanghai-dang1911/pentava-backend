package com.nqt.onboarding.infrastructure.pool;

import com.nqt.onboarding.usecase.dto.DiagnosticReportDTO;
import com.nqt.onboarding.usecase.dto.OnboardingAnswerDTO;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class DynamicTaskPoolService {

    private static final int TASKS_PER_MOOD = 20;

    // Kho task phân loại theo Chủ đề Mục tiêu (Goal) -> Mood (BAD, NEUTRAL, GOOD)
    private final Map<String, GoalTaskSet> goalTaskMap = new HashMap<>();

    public DynamicTaskPoolService() {
        initTaskPools();
    }

    public DiagnosticReportDTO generateReport(OnboardingAnswerDTO answers) {
        String primaryGoal = answers.getPrimaryGoal();
        String matchedKey = matchGoalKey(primaryGoal);
        GoalTaskSet taskSet = goalTaskMap.getOrDefault(matchedKey, goalTaskMap.get("STRESS"));

        // Xáo trộn và lấy đúng 20 task cho mỗi mood
        List<String> badTasks = pickRandom(taskSet.badTasks, TASKS_PER_MOOD);
        List<String> neutralTasks = pickRandom(taskSet.neutralTasks, TASKS_PER_MOOD);
        List<String> goodTasks = pickRandom(taskSet.goodTasks, TASKS_PER_MOOD);

        // Sinh điểm số tự nhiên
        double rawScore = 6.5 + (ThreadLocalRandom.current().nextDouble() * 2.5); // từ 6.5 đến 9.0
        double score = BigDecimal.valueOf(rawScore).setScale(1, RoundingMode.HALF_UP).doubleValue();

        String healthStatus;
        if (score >= 8.2) healthStatus = "excellent";
        else if (score >= 7.5) healthStatus = "good";
        else healthStatus = "fair";

        List<String> topIssues = resolveTopIssues(matchedKey, answers);
        String summary = String.format(
                "Phân tích sức khỏe cho %s: Bạn đang có xu hướng ưu tiên mục tiêu '%s'. Hệ thống đã thiết kế lộ trình 4 tuần phù hợp với nhịp sống và thời gian rảnh của bạn.",
                answers.getName() != null ? answers.getName() : "bạn",
                primaryGoal
        );

        DiagnosticReportDTO.MoodTaskPlanDTO plan = DiagnosticReportDTO.MoodTaskPlanDTO.builder()
                .goal(primaryGoal)
                .description("Lộ trình rèn luyện 4 tuần cá nhân hóa theo trạng thái cảm xúc hàng ngày")
                .badTasks(badTasks)
                .neutralTasks(neutralTasks)
                .goodTasks(goodTasks)
                .build();

        return DiagnosticReportDTO.builder()
                .overallScore(score)
                .healthStatus(healthStatus)
                .topIssues(topIssues)
                .recommendedGoals(Collections.emptyList())
                .summary(summary)
                .moodTaskPlan(plan)
                .build();
    }

    private String matchGoalKey(String goal) {
        if (goal == null) return "STRESS";
        String lower = goal.toLowerCase();
        if (lower.contains("ngủ") || lower.contains("sleep")) return "SLEEP";
        if (lower.contains("tập") || lower.contains("thể lực") || lower.contains("năng lượng") || lower.contains("workout")) return "WORKOUT";
        if (lower.contains("cân bằng") || lower.contains("cảm xúc") || lower.contains("balance")) return "EMOTION";
        if (lower.contains("màn hình") || lower.contains("screen") || lower.contains("tập trung")) return "FOCUS";
        return "STRESS";
    }

    private List<String> resolveTopIssues(String key, OnboardingAnswerDTO answers) {
        return switch (key) {
            case "SLEEP" -> List.of("Chất lượng giấc ngủ chưa sâu", "Thói quen xem điện thoại trước khi ngủ");
            case "WORKOUT" -> List.of("Thiếu vận động thể chất đều đặn", "Mức năng lượng trong ngày dao động");
            case "EMOTION" -> List.of("Dễ bị áp lực công việc chi phối", "Cần thời gian nạp lại năng lượng tinh thần");
            case "FOCUS" -> List.of("Thời gian nhìn màn hình kéo dài", "Mất tập trung ngắt quãng trong giờ làm việc");
            default -> List.of("Căng thẳng tâm lý tích tụ", "Áp lực học tập và công việc hàng ngày");
        };
    }

    private List<String> pickRandom(List<String> source, int count) {
        List<String> copy = new ArrayList<>(source);
        Collections.shuffle(copy, ThreadLocalRandom.current());
        if (copy.size() > count) {
            return new ArrayList<>(copy.subList(0, count));
        }
        return copy;
    }

    private record GoalTaskSet(List<String> badTasks, List<String> neutralTasks, List<String> goodTasks) {}

    private void initTaskPools() {
        // 1. MỤC TIÊU: BỚT STRESS (STRESS)
        List<String> stressBad = List.of(
                "Uống 1 cốc nước ấm và hít thở sâu 3 phút",
                "Nghe 1 bản nhạc piano không lời thư giãn",
                "Nằm nghỉ nhắm mắt thư giãn cơ thể trong 10 phút",
                "Viết ra giấy 1 điều làm bạn cảm thấy nhẹ nhõm nhất lúc này",
                "Thực hiện bài tập kéo giãn cổ vai gáy nhẹ nhàng 3 phút",
                "Đứng dậy đi lại trong phòng và nhìn ra cửa sổ 2 phút",
                "Rửa mặt bằng nước mát để làm dịu cảm xúc căng thẳng",
                "Bật đèn vàng ấm hoặc đốt một chút tinh dầu nhẹ dịu",
                "Ôm thú cưng hoặc một chiếc gối mềm để tìm lại cảm giác an yên",
                "Tạm tắt các thông báo tin nhắn không quan trọng trong 30 phút",
                "Uống một tách trà hoa cúc hoặc trà thảo mộc ấm",
                "Thả lỏng hai vai và hít thở theo nhịp 4-7-8 ba lần",
                "Đọc 2 trang sách nhẹ nhàng về chữa lành tâm hồn",
                "Viết nhanh 3 cảm xúc tiêu cực ra giấy rồi xé bỏ",
                "Tắm nước ấm dưới vòi sen để gột rửa mệt mỏi",
                "Ăn một món ăn vặt lành mạnh mà bạn yêu thích",
                "Ngồi yên lặng trong không gian tĩnh và quan sát nhịp thở",
                "Thoa kem dưỡng tay với hương thơm dễ chịu",
                "Nghe âm thanh tiếng mưa rơi hoặc sóng biển trong 5 phút",
                "Tự nhắc nhở bản thân: Mọi việc hôm nay thế là đủ rồi",
                "Massage nhẹ nhàng hai bên thái dương và trán",
                "Ngả lưng thư giãn và thả lỏng từng nhóm cơ trên cơ thể",
                "Ngắm một bức ảnh kỷ niệm vui vẻ cùng người thân",
                "Để điện thoại sang một góc và tận hưởng 15 phút tĩnh lặng"
        );

        List<String> stressNeutral = List.of(
                "Đi bộ thong thả ngoài trời 15 phút hít thở không khí trong lành",
                "Dọn dẹp lại góc bàn học hoặc bàn làm việc cho gọn gàng",
                "Thực hiện bài thiền chánh niệm 10 phút trước khi làm việc",
                "Lên danh sách 3 việc quan trọng nhất cần làm hôm nay",
                "Gửi một tin nhắn hỏi thăm ngắn cho bạn bè hoặc người thân",
                "Tập 15 phút bài giãn cơ toàn thân chống mỏi lưng",
                "Hạn chế lướt mạng xã hội liên tục trong 1 tiếng buổi sáng",
                "Tự nấu một bữa ăn đủ chất dinh dưỡng và ăn chậm rãi",
                "Ghi chép nhật ký biết ơn về 3 điều may mắn trong ngày",
                "Tập bài thở bụng sâu 5 phút vào giữa giờ làm việc",
                "Uống đủ 1.5 đến 2 lít nước trong suốt cả ngày",
                "Lập kế hoạch giải quyết từng đầu việc theo phương pháp Pomodoro",
                "Sắp xếp lại tủ quần áo hoặc giá sách cho ngăn nắp",
                "Dành 15 phút vẽ tranh hoặc tô màu giải tỏa tâm trí",
                "Nghe một tập podcast truyền cảm hứng tích cực",
                "Tập các động tác yoga nhẹ nhàng giải phóng năng lượng tắc nghẽn",
                "Tránh dùng caffein sau 3 giờ chiều để giữ bình ổn tâm trạng",
                "Chuẩn bị trước trang phục cho ngày mai để sáng không vội vã",
                "Ngồi ngắm cây cối xung quanh và cảm nhận khoảnh khắc hiện tại",
                "Viết lại nhật ký cảm xúc cuối ngày để tổng kết những việc đã làm",
                "Uống nước lọc kèm vài lát chanh tươi thanh lọc cơ thể",
                "Thực hiện bài tập giãn cơ chân sau ngày dài đứng ngồi nhiều",
                "Ghi lại những thành tựu nhỏ bạn đã đạt được trong tuần",
                "Đặt điện thoại chế độ máy bay 30 phút trước khi đi ngủ"
        );

        List<String> stressGood = List.of(
                "Chạy bộ hoặc đạp xe ngoài trời 30 phút với tốc độ vừa phải",
                "Tham gia một buổi tập gym hoặc yoga kéo dài 45 phút",
                "Tự thưởng cho bản thân một chuyến dạo phố hoặc bảo tàng",
                "Hoàn thành xuất sắc 1 dự án hoặc bài tập tồn đọng lâu ngày",
                "Nấu một bữa ăn thịnh soạn mời người thân hoặc bạn bè cùng ăn",
                "Đọc trọn vẹn 1 chương sách chuyên môn hoặc phát triển bản thân",
                "Thực hiện bài thiền định sâu 20 phút buông bỏ mọi lo toan",
                "Lập kế hoạch mục tiêu chi tiết cho tháng tới",
                "Thử sức với một công thức nấu ăn hoặc làm bánh mới mẻ",
                "Dành trọn vẹn một buổi tối không dùng bất kỳ thiết bị điện tử nào",
                "Leo núi dã ngoại hoặc trekking cùng nhóm bạn cuối tuần",
                "Viết một bài chia sẻ cảm nghĩ tích cực lên trang cá nhân",
                "Đăng ký tham gia một khóa học kỹ năng mới mà bạn ấp ủ",
                "Luyện tập thể thao đối kháng như cầu lông hoặc bơi lội 45 phút",
                "Tổ chức lại toàn bộ không gian phòng ngủ tạo cảm hứng sống mới",
                "Dành lời khen ngợi chân thành đến 3 người bạn gặp trong ngày",
                "Tự thiết kế lộ trình cải thiện thói quen cá nhân trong 30 ngày tới",
                "Tham gia một hoạt động thiện nguyện hoặc giúp đỡ một ai đó",
                "Thực hiện bài kiểm tra thể lực định kỳ và ghi nhận tiến bộ",
                "Thức dậy sớm đón bình minh và tận hưởng bầu không khí trong lành",
                "Viết thư động viên chính mình trong tương lai",
                "Chinh phục cự ly chạy 5km với tinh thần sảng khoái",
                "Trải nghiệm một sở thích nghệ thuật mới như cắm hoa hoặc làm gốm",
                "Tập bài giãn cơ chuyên sâu giải tỏa hoàn toàn áp lực cơ bắp"
        );
        goalTaskMap.put("STRESS", new GoalTaskSet(stressBad, stressNeutral, stressGood));

        // 2. MỤC TIÊU: NGỦ TỐT HƠN (SLEEP)
        List<String> sleepBad = List.of(
                "Tắt bớt đèn trong phòng ngủ để cơ thể quen dần với bóng tối",
                "Uống 1 ngụm nước ấm trước khi lên giường ngủ 15 phút",
                "Nghe nhạc sóng não theta hoặc âm thanh mưa rào dịu êm",
                "Thả lỏng bàn chân và xoa bóp nhẹ mu bàn chân trước khi ngủ",
                "Kéo rèm cửa thật kín để phòng ngủ tối hoàn toàn",
                "Để nhiệt độ điều hòa ở mức mát mẻ 24-26 độ C",
                "Thay vỏ gối sạch sẽ tạo cảm giác êm ái khi nằm",
                "Nhắm mắt và tập trung đếm nhịp thở từ 1 đến 50",
                "Đặt báo thức cố định và để điện thoại xa khỏi tầm với",
                "Hít thở sâu 3 nhịp và buông lỏng hoàn toàn cơ mặt",
                "Không ăn vặt đồ ngọt ngay sát giờ đi ngủ",
                "Ngồi ngâm chân nước ấm với muối thảo mộc 10 phút",
                "Viết nhanh những lo lắng ra giấy để không nghĩ ngợi khi ngủ",
                "Mặc trang phục ngủ rộng rãi thoáng mát bằng chất liệu cotton",
                "Xịt một chút tinh dầu oải hương lên gối ngủ",
                "Không nhìn vào đồng hồ nếu bất chợt tỉnh giấc giữa đêm",
                "Thực hiện động tác gác chân lên tường 5 phút thư giãn tĩnh mạch",
                "Tập bài thư giãn cơ tiến triển (PMR) từ ngón chân lên đầu",
                "Đọc vài trang sách giấy thay vì lướt màn hình điện thoại",
                "Tự ru ngủ bằng lời khẳng định tích cực về giấc ngủ bình yên",
                "Thả lỏng quai hàm và hạ thấp hai vai khi nằm trên gối",
                "Uống một cốc sữa ấm không đường trước giờ ngủ 30 phút",
                "Tắt đèn ngủ hoặc chỉ dùng đèn ngủ ánh sáng đỏ cực nhẹ",
                "Giữ không gian phòng ngủ yên tĩnh tuyệt đối"
        );

        List<String> sleepNeutral = List.of(
                "Đi ngủ đúng giờ cố định 22h30 hàng ngày",
                "Ngừng sử dụng điện thoại và máy tính trước giờ ngủ 45 phút",
                "Không uống cà phê, trà đậm hoặc nước tăng lực sau 14h00",
                "Tập thể dục nhẹ nhàng trước 18h00 để tăng chất lượng giấc ngủ sâu",
                "Ăn bữa tối nhẹ nhàng, tránh thức ăn cay nóng nhiều dầu mỡ",
                "Dành 15 phút buổi tối đọc một cuốn tiểu thuyết nhẹ nhàng",
                "Tắm nước ấm trước khi đi ngủ 1 tiếng để hạ nhiệt độ lõi cơ thể",
                "Tập 10 phút các tư thế yoga phục hồi trước khi lên giường",
                "Dọn giường ngủ phẳng phiu và ngăn nắp ngay khi thức dậy",
                "Ghi chép thời gian ngủ và thức dậy vào nhật ký theo dõi",
                "Tận dụng ánh sáng mặt trời tự nhiên trong 20 phút đầu ngày",
                "Thực hiện bài thiền buông thư toàn thân trên giường",
                "Giữ phòng ngủ thông thoáng và có lưu thông không khí trong lành",
                "Tạo thói quen nghe audiobook với giọng đọc trầm ấm thư giãn",
                "Chuẩn bị sẵn cốc nước đầu giường để uống ngay sau khi tỉnh dậy",
                "Hạn chế uống quá nhiều nước sau 21h00 tránh thức giấc đi vệ sinh",
                "Tránh tranh luận hoặc tiếp nhận tin tức giật gân vào ban đêm",
                "Duy trì giờ thức dậy đồng đều kể cả vào dịp cuối tuần",
                "Thực hiện bài tập co duỗi cơ nhẹ nhàng sau giờ ăn tối",
                "Ghi nhận cảm giác sảng khoái của cơ thể sau một giấc ngủ ngon",
                "Kiểm tra chất lượng đệm và gối ngủ định kỳ",
                "Giữ khoảng cách ít nhất 2 mét giữa điện thoại và giường ngủ",
                "Thực hiện bài tập thở 4-7-8 giúp cơ thể dễ dàng đi vào giấc ngủ",
                "Tạo nhịp sinh học lành mạnh với giờ sinh hoạt đều đặn"
        );

        List<String> sleepGood = List.of(
                "Duy trì chu kỳ ngủ 7-8 tiếng trọn vẹn liên tục 7 ngày",
                "Tập luyện thể thao cường độ vừa phải 45 phút vào buổi sáng",
                "Thiết kế lại toàn bộ không gian phòng ngủ chuẩn khách sạn 5 sao",
                "Thức dậy sớm lúc 6h00 và tập bài thể dục đón ánh bình minh",
                "Cắt giảm 100% thức uống có cồn và chất kích thích buổi tối",
                "Thực hiện tuần lễ Detox màn hình điện tử sau 21h00",
                "Đo đạc chỉ số giấc ngủ sâu bằng smartwatch và tối ưu hóa",
                "Tập bài giãn cơ chuyên sâu sau buổi tập luyện thể lực",
                "Tham gia khóa học hoặc đọc sách về khoa học của giấc ngủ",
                "Chia sẻ kinh nghiệm duy trì giấc ngủ ngon cho bạn bè",
                "Chạy bộ cự ly 3km vào buổi sáng sớm đón năng lượng ngày mới",
                "Tự nấu bữa tối lành mạnh giàu magie và melatonin",
                "Xây dựng thành công quy trình chuẩn 60 phút trước khi ngủ",
                "Đạt chuỗi 14 ngày thức dậy không cần chuông báo thức",
                "Lắp đặt rèm cản sáng 100% tối ưu hóa bóng tối cho phòng ngủ",
                "Tham gia buổi thiền chuông xoay hoặc âm thanh trị liệu sâu",
                "Luyện tập thói quen nghỉ trưa đúng 20 phút tái tạo năng lượng",
                "Tạo danh sách nhạc thư giãn chuyên biệt phục vụ giấc ngủ",
                "Theo dõi và cải thiện chỉ số biến thiên nhịp tim (HRV)",
                "Cảm nhận cơ thể tràn trề sinh lực mỗi sáng thức giấc",
                "Thực hiện bài tập hít thở luân phiên mũi giúp an thần sâu",
                "Chinh phục mục tiêu 21 ngày ngủ đúng giờ và sâu giấc",
                "Duy trì thói quen vận động mỗi ngày để ngủ ngon tự nhiên",
                "Tận hưởng cuộc sống khỏe mạnh nhờ chất lượng giấc ngủ tối ưu"
        );
        goalTaskMap.put("SLEEP", new GoalTaskSet(sleepBad, sleepNeutral, sleepGood));

        // 3. MỤC TIÊU: TẬP LUYỆN ĐỀU ĐẶN / THỂ LỰC (WORKOUT)
        List<String> workoutBad = List.of(
                "Thực hiện 5 động tác xoay cổ tay và cổ chân nhẹ nhàng",
                "Đứng dậy vươn vai và hít thở thật sâu 5 lần",
                "Đi bộ quanh phòng hoặc hành lang 3 phút",
                "Thực hiện 10 lần squat nhẹ nhàng tại chỗ",
                "Tập bài kéo giãn cơ lưng và hông trên ghế làm việc",
                "Uống 1 cốc nước lớn để đánh thức các nhóm cơ",
                "Thực hiện động tác chống đẩy vào tường 10 lần",
                "Nhón gót chân lên xuống 15 lần kích hoạt bắp chân",
                "Xoay hông và eo nhẹ nhàng sang hai bên",
                "Thực hiện tư thế em bé (Child's Pose) thư giãn cột sống 3 phút",
                "Đứng một chân giữ thăng bằng trong 30 giây mỗi bên",
                "Massage nhẹ nhàng bắp đùi và cơ tay giảm căng cơ",
                "Tập bài nghiêng lườn kéo giãn cơ liên sườn hai bên",
                "Đi bộ lấy nước thay vì ngồi một chỗ quá 45 phút",
                "Vỗ nhẹ hai tay và hai chân đánh thức tuần hoàn máu",
                "Thực hiện động tác cây cầu (Bridge Pose) nhẹ nhàng 5 lần",
                "Hít thở sâu bằng bụng giúp cung cấp oxy cho cơ bắp",
                "Thực hiện động tác mèo - bò (Cat-Cow) uốn lượn cột sống 5 lần",
                "Rửa tay và chân bằng nước mát kích hoạt hệ thần kinh",
                "Tự khích lệ bản thân: Một chút vận động vẫn tốt hơn không",
                "Xoay khớp vai nhẹ nhàng về phía trước và phía sau 10 lần",
                "Thực hiện động tác cúi gập người ôm chân giãn gân kheo",
                "Đi dạo thong thả quanh nhà 5 phút hít thở sâu",
                "Gập duỗi khớp gối nhẹ nhàng bôi trơn ổ khớp"
        );

        List<String> workoutNeutral = List.of(
                "Đi bộ nhanh hoặc chạy bộ nhẹ nhàng 20 phút",
                "Thực hiện 3 hiệp bài tập chống đẩy, mỗi hiệp 10 lần",
                "Thực hiện bài tập Plank giữ vững trong 45 giây",
                "Thực hiện 30 lần gập bụng (sit-ups) củng cố cơ core",
                "Nhảy dây liên tục 300 cái với tốc độ đều đặn",
                "Tập 15 phút bài thể dục nhịp điệu (Cardio) theo video hướng dẫn",
                "Thực hiện 3 hiệp bài tập Lunge bước chùng chân săn chắc cơ đùi",
                "Leo cầu thang bộ 3 tầng thay vì đi thang máy",
                "Tập 20 phút yoga giãn cơ toàn thân sau giờ làm việc",
                "Thực hiện bài tập tạ tay nhẹ nhàng cho cơ vai và ngực",
                "Uống đủ 2 lít nước và bổ sung điện giải trong ngày tập",
                "Đo số bước chân đạt mốc 7.000 bước mỗi ngày",
                "Thực hiện bài tập Jumping Jacks 50 cái làm ấm cơ thể",
                "Tập bài kéo xà đơn hoặc bài kéo dây kháng lực 10 lần",
                "Ăn bữa phụ lành mạnh gồm chuối hoặc yến mạch trước khi tập",
                "Khởi động kỹ lưỡng các khớp trong 7 phút trước bài tập chính",
                "Thả lỏng và ép dẻo cơ thể 10 phút sau khi hoàn thành bài tập",
                "Ghi chép số hiệp và mức tạ đã thực hiện vào sổ tay theo dõi",
                "Rủ bạn bè hoặc người thân cùng tham gia buổi đi bộ thể dục",
                "Tập trung siết chặt cơ bụng trong từng chuyển động bài tập",
                "Đạp xe đạp quanh công viên hoặc khu dân cư 25 phút",
                "Thực hiện bài tập squat nhún sâu 20 lần 3 hiệp",
                "Theo dõi nhịp tim mục tiêu trong suốt quá trình tập luyện",
                "Bổ sung nguồn đạm tự nhiên sau buổi tập phục hồi cơ"
        );

        List<String> workoutGood = List.of(
                "Chạy bộ cự ly 5km ngoài trời với tốc độ ổn định",
                "Hoàn thành trọn vẹn buổi tập gym HIIT cường độ cao 45 phút",
                "Thực hiện bài tập Plank kỷ lục vượt mốc 2 phút liên tục",
                "Bơi lội liên tục 30 phút rèn luyện sức bền và dung tích phổi",
                "Chinh phục bài tập Burpees 30 cái đốt cháy mỡ thừa tối đa",
                "Đạt cột mốc 10.000 bước chân vận động năng động trong ngày",
                "Tham gia một trận đấu cầu lông hoặc bóng đá cùng bạn bè 1 tiếng",
                "Tập luyện bài tập thân dưới hạng nặng với tạ đòn",
                "Thực hiện 5 hiệp chống đẩy biến thể nâng cao",
                "Đạp xe đường trường cự ly 15km khám phá cung đường mới",
                "Thực hiện bài kiểm tra thể lực tổng quát vượt mục tiêu đề ra",
                "Tự nấu thực đơn eat-clean chuẩn dinh dưỡng cho cả tuần",
                "Thử sức với bộ môn thể thao mới như leo núi nhân tạo hoặc boxing",
                "Duy trì chuỗi 5 ngày tập luyện liên tiếp không bỏ buổi nào",
                "Thực hiện bài tập kéo xà đơn 15 cái với form chuẩn chỉ",
                "Tập bài rèn luyện sự dẻo dai với các tư thế yoga nâng cao",
                "Tham gia giải chạy hoặc sự kiện thể thao cộng đồng cuối tuần",
                "Tự quay video kiểm tra kỹ thuật động tác để chỉnh sửa chuẩn xác",
                "Cảm nhận cơ bắp săn chắc và năng lượng dồi dào suốt cả ngày",
                "Chia sẻ hành trình lột xác thể lực lên mạng xã hội truyền cảm hứng",
                "Đạt mức tạ kỷ lục cá nhân mới (Personal Record) trong phòng tập",
                "Thực hiện bài chạy biến tốc rèn luyện ngưỡng chịu đựng tim mạch",
                "Duy trì thói quen giãn cơ bọt biển (Foam Roller) phục hồi chuyên sâu",
                "Chinh phục đỉnh cao sức bền với tinh thần chiến binh thể thao"
        );
        goalTaskMap.put("WORKOUT", new GoalTaskSet(workoutBad, workoutNeutral, workoutGood));

        // 4. MỤC TIÊU: CÂN BẰNG CẢM XÚC (EMOTION)
        List<String> emotionBad = List.of(
                "Ngồi yên lặng nhìn ra ban công và thở chậm rãi trong 3 phút",
                "Viết 3 điều bạn cảm thấy biết ơn trong cuộc sống hôm nay",
                "Gọi điện hoặc nhắn tin cho một người bạn thân tin cậy",
                "Thắp một ngọn nến thơm và lắng nghe bài nhạc nhẹ dịu",
                "Tự thưởng cho bản thân một cốc trà mật ong ấm áp",
                "Đọc một câu danh ngôn truyền cảm hứng giúp xoa dịu tâm trí",
                "Gấp gọn chăn màn và dọn lại góc phòng nhỏ ngăn nắp",
                "Thả lỏng đôi vai và mỉm cười nhẹ với chính mình trong gương",
                "Nghe tiếng nước chảy hoặc âm thanh thiên nhiên 5 phút",
                "Ghi chép nhanh cảm xúc buồn bã ra giấy rồi gấp kín lại",
                "Hít một hơi thật sâu và tự nhủ: Mọi chuyện rồi sẽ ổn thôi",
                "Ăn một bữa cơm nóng sốt và chú tâm vào từng hương vị",
                "Đi dạo một vòng ngắn dưới tán cây râm mát",
                "Ôm một chiếc gối ấm và cho phép bản thân nghỉ ngơi",
                "Xem một đoạn video ngắn hài hước mang lại tiếng cười",
                "Vẽ một bức tranh nguệch ngoạc để giải phóng năng lượng tắc nghẽn",
                "Rửa mặt bằng nước mát và lau khô bằng khăn mềm",
                "Uống từng ngụm nước nhỏ và cảm nhận dòng nước chảy trong cơ thể",
                "Tạm gác lại những kỳ vọng quá cao đè nặng lên vai",
                "Dành 10 phút nằm thư giãn không suy nghĩ về công việc",
                "Cảm nhận sự ấm áp của ánh nắng buổi sớm chiếu qua khung cửa",
                "Ghi lại 1 điều nhỏ bạn đã hoàn thành tốt trong ngày",
                "Ngắm nhìn cây xanh trong chậu và tưới một chút nước",
                "Tự tha thứ cho những thiếu sót của bản thân ngày hôm nay"
        );

        List<String> emotionNeutral = List.of(
                "Dành 15 phút viết nhật ký chiêm nghiệm cảm xúc cuối ngày",
                "Thực hiện bài thiền quan sát tâm trí không phán xét 10 phút",
                "Dọn dẹp và sắp xếp lại không gian sống tạo cảm giác tươi mới",
                "Chủ động gửi lời cảm ơn đến một đồng nghiệp hoặc người thân",
                "Lên kế hoạch một buổi gặp gỡ cà phê ấm cúng cuối tuần",
                "Đọc 10 trang sách về tâm lý học hành vi hoặc chữa lành",
                "Hạn chế xem các tin tức tiêu cực trên mạng xã hội",
                "Thực hiện bài tập hít thở kết nối trái tim và tâm trí 5 phút",
                "Tham gia một buổi đi bộ chậm rãi quan sát nhịp sống xung quanh",
                "Tự chuẩn bị một bữa tối lành mạnh và thưởng thức cùng gia đình",
                "Học cách nói lời từ chối khéo léo với những yêu cầu không phù hợp",
                "Ghi lại những khoảnh khắc vui vẻ bất ngờ diễn ra trong ngày",
                "Tìm kiếm giải pháp xây dựng thay vì chìm đắm trong lời phàn nàn",
                "Luyện tập thói quen lắng nghe chân thành mà không ngắt lời người khác",
                "Tự thưởng cho bản thân một món quà nhỏ sau nỗ lực làm việc",
                "Tập các động tác yoga giải tỏa căng thẳng vùng hông và ngực",
                "Tạo danh sách những điều mang lại niềm vui cho bản thân",
                "Dành 30 phút tận hưởng một sở thích cá nhân mà bạn yêu thích",
                "Quan sát những suy nghĩ lo lắng và nhẹ nhàng buông bỏ chúng",
                "Thiết lập ranh giới rõ ràng giữa công việc và thời gian cá nhân",
                "Trao một nụ cười thân thiện cho người lạ bạn gặp hôm nay",
                "Viết thư tay gửi cho một người bạn cũ đã lâu không gặp",
                "Tự tạo cho mình một góc thư giãn ấm cúng trong căn phòng",
                "Ghi nhận và trân trọng những nỗ lực thầm lặng của chính mình"
        );

        List<String> emotionGood = List.of(
                "Tham gia một buổi hội thảo hoặc workshop phát triển bản thân",
                "Tổ chức một buổi dã ngoại gắn kết cùng những người thân yêu",
                "Hoàn thành một mục tiêu cá nhân mà bạn từng nghĩ mình không làm được",
                "Chủ động tha thứ và giải tỏa hiểu lầm với một người trong quá khứ",
                "Viết một bức thư bày tỏ lòng biết ơn sâu sắc đến cha mẹ hoặc thầy cô",
                "Truyền năng lượng tích cực và lắng nghe chia sẻ của một người bạn đang buồn",
                "Tham gia một lớp học kỹ năng nghệ thuật như hội họa hoặc âm nhạc",
                "Dành trọn vẹn một ngày cuối tuần sống chậm không vội vã",
                "Thực hiện bài thiền định sâu 30 phút nuôi dưỡng tâm an lạc",
                "Lập kế hoạch xây dựng lối sống cân bằng cho 3 tháng tiếp theo",
                "Tự tin bước ra khỏi vùng an toàn thử sức với một trải nghiệm mới",
                "Đóng góp một phần công sức hoặc tài chính cho hoạt động cộng đồng",
                "Tự ghi hình một video nhật ký nhìn lại chặng đường trưởng thành của mình",
                "Tạo dựng mối quan hệ bạn bè mới cùng chung chí hướng phát triển",
                "Học cách kiểm soát cơn giận bằng hơi thở chánh niệm",
                "Duy trì trạng thái tinh thần lạc quan trước những thử thách bất ngờ",
                "Tạo album ảnh lưu giữ những kỷ niệm đẹp trong năm vừa qua",
                "Viết bài cảm nhận sâu sắc về ý nghĩa cuộc sống chia sẻ cùng mọi người",
                "Dành tặng một món quà bất ngờ mang lại niềm vui cho người khác",
                "Làm chủ cảm xúc cá nhân và phản ứng bình thản trước mọi biến cố",
                "Khám phá một địa điểm thiên nhiên hoang sơ để nạp lại nguồn năng lượng",
                "Đạt trạng thái bình an nội tại và trân quý từng phút giây hiện tại",
                "Lan tỏa tinh thần sống tích cực đến những người xung quanh",
                "Tận hưởng trọn vẹn niềm hạnh phúc đến từ những điều giản dị nhất"
        );
        goalTaskMap.put("EMOTION", new GoalTaskSet(emotionBad, emotionNeutral, emotionGood));

        // 5. MỤC TIÊU: CAI NGHIỆN MÀN HÌNH / TẬP TRUNG (FOCUS)
        List<String> focusBad = List.of(
                "Đặt điện thoại úp mặt xuống bàn khi đang làm việc 15 phút",
                "Rời mắt khỏi màn hình và nhìn xa 6 mét trong vòng 20 giây",
                "Tắt thông báo của ứng dụng mạng xã hội gây phân tâm nhất",
                "Đọc 2 trang sách giấy thay vì lướt bảng tin tin tức",
                "Uống một cốc nước lọc và thả lỏng đôi mắt trong 2 phút",
                "Để điện thoại ở phòng khác trong giờ ăn cơm",
                "Ghi nhanh công việc cần làm ra giấy note thay vì mở điện thoại",
                "Tập chớp mắt chậm rãi 10 lần làm dịu đôi mắt khô mỏi",
                "Tắt màn hình máy tính và nghỉ ngơi giữa giờ 3 phút",
                "Đi bộ một vòng không cầm theo điện thoại trên tay",
                "Chuyển màn hình điện thoại sang chế độ thang độ xám (Grayscale)",
                "Đặt giới hạn thời gian sử dụng 30 phút cho ứng dụng giải trí",
                "Dọn dẹp màn hình chính điện thoại chỉ để lại các ứng dụng cần thiết",
                "Không kiểm tra điện thoại ngay khi vừa thức dậy trên giường",
                "Nhìn ngắm cây cối xung quanh giúp mắt điều tiết tự nhiên",
                "Tập bài massage quanh hốc mắt nhẹ nhàng thư giãn cơ mắt",
                "Để chuông báo ở chế độ im lặng khi cần hoàn thành nhiệm vụ gấp",
                "Tập trung hoàn thành 1 việc duy nhất trong 15 phút không ngắt quãng",
                "Viết nhật ký bằng bút mực trên sổ tay thay vì gõ phím",
                "Tự nhắc bản thân: Mạng xã hội có thể đợi, sức khỏe là trước tiên",
                "Dùng đồng hồ đeo tay xem giờ thay vì bấm sáng màn hình điện thoại",
                "Rửa mặt bằng nước mát giải tỏa cảm giác uể oải trước màn hình",
                "Thả lỏng cổ và vai sau nhiều giờ cúi nhìn thiết bị di động",
                "Dành 10 phút ngồi yên lặng lắng nghe tiếng động môi trường xung quanh"
        );

        List<String> focusNeutral = List.of(
                "Áp dụng phương pháp Pomodoro: 25 phút tập trung cao độ, 5 phút nghỉ",
                "Dành 1 tiếng buổi tối hoàn toàn không chạm vào điện thoại",
                "Đọc sách giấy liên tục 30 phút không bị phân tán tư tưởng",
                "Tắt hoàn toàn thông báo email và tin nhắn trong giờ làm việc chuyên sâu",
                "Giảm độ sáng màn hình và bật chế độ lọc ánh sáng xanh ban đêm",
                "Dọn dẹp các tab trình duyệt không sử dụng để tập trung vào việc chính",
                "Lên lịch cố định 2 khung giờ trong ngày để kiểm tra và trả lời tin nhắn",
                "Đi dạo công viên 30 phút mà không đeo tai nghe hay cầm điện thoại",
                "Sắp xếp bàn làm việc tối giản loại bỏ mọi vật dụng gây xao nhãng",
                "Theo dõi thời gian sử dụng màn hình (Screen Time) và giảm 15% mỗi ngày",
                "Tập bài thiền định rèn luyện khả năng chú ý trong 10 phút",
                "Viết to-do list rõ ràng cho ngày mới và đánh dấu hoàn thành từng mục",
                "Thay thế thói quen lướt điện thoại trước khi ngủ bằng đọc sách",
                "Không mang thiết bị điện tử vào phòng ngủ hoặc bàn ăn",
                "Thực hiện bài tập mắt số 8 giúp tăng cường cơ vận nhãn",
                "Chỉ mở một cửa sổ làm việc duy nhất trên màn hình máy tính",
                "Dành thời gian trò chuyện trực tiếp mặt đối mặt với người thân",
                "Ghi chép lại những khoảnh khắc bạn vô thức với tay cầm điện thoại",
                "Tự đặt ra thử thách 2 tiếng Digital Detox vào mỗi buổi chiều cuối tuần",
                "Học một kỹ năng thủ công đòi hỏi sự khéo léo của đôi tay",
                "Uống đủ nước để duy trì sự tỉnh táo và tập trung cho não bộ",
                "Nghe nhạc không lời tần số tập trung (Binaural Beats) khi học tập",
                "Kiểm tra lại tiến độ công việc và khen ngợi sự tập trung của bản thân",
                "Duy trì thói quen tắt wifi/dữ liệu di động khi đi ngủ"
        );

        List<String> focusGood = List.of(
                "Hoàn thành trọn vẹn một buổi sáng Chủ nhật không dùng internet",
                "Làm việc ở trạng thái dòng chảy (Flow State) liên tục trong 2 tiếng",
                "Đọc xong trọn vẹn một cuốn sách dày trong tuần",
                "Cắt giảm 50% thời gian sử dụng mạng xã hội so với tuần trước",
                "Thực hiện thử thách 24 giờ hoàn toàn không mạng xã hội cuối tuần",
                "Tham gia một chuyến cắm trại nơi không có sóng điện thoại kết nối thiên nhiên",
                "Hoàn thành một công trình nghiên cứu hoặc dự án lớn với độ tập trung cao",
                "Xóa bỏ hoàn toàn các ứng dụng trò chơi hoặc mạng xã hội gây nghiện",
                "Tổ chức buổi gặp mặt bạn bè với quy tắc tất cả cùng úp điện thoại",
                "Rèn luyện khả năng ghi nhớ và tư duy logic mà không cần tra cứu Google",
                "Duy trì chuỗi 7 ngày đạt mục tiêu Screen Time dưới 3 tiếng/ngày",
                "Tạo dựng thói quen làm việc sâu (Deep Work) mang lại năng suất đột phá",
                "Trải nghiệm một ngày làm đồ thủ công mỹ nghệ hoặc gốm sứ thủ công",
                "Thực hiện bài kiểm tra độ tập trung và đạt kết quả xuất sắc",
                "Chia sẻ bí quyết cai nghiện màn hình thành công cho cộng đồng",
                "Tận hưởng trọn vẹn cuộc sống thực tại với đôi mắt tinh anh khỏe mạnh",
                "Lập kế hoạch quản lý thời gian cá nhân bài bản và kỷ luật",
                "Tự hào làm chủ công nghệ thay vì để công nghệ thao túng bản thân",
                "Đạt trạng thái tâm trí tĩnh lặng và tập trung tuyệt đối vào mục tiêu",
                "Dành trọn vẹn một ngày bên gia đình với sự hiện diện 100%",
                "Chinh phục mục tiêu học tập mới với tốc độ tiếp thu nhanh chóng",
                "Trải nghiệm sự tự do tinh thần khi không còn lệ thuộc vào thông báo ảo",
                "Xây dựng thành công lối sống số lành mạnh và bền vững lâu dài",
                "Cảm nhận sự thăng hoa của trí tuệ khi làm việc với sự tập trung tối thượng"
        );
        goalTaskMap.put("FOCUS", new GoalTaskSet(focusBad, focusNeutral, focusGood));
    }
}
