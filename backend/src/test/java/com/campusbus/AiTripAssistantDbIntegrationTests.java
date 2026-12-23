package com.campusbus;

import com.campusbus.ai.TripPlannerService;
import com.campusbus.dto.AiPlanRequest;
import com.campusbus.vo.AiPlanResponseVO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 真实 MySQL 只读联调测试：验证新增 MyBatis XML 查询及真实种子数据下的推荐与语气。
 */
@SpringBootTest
class AiTripAssistantDbIntegrationTests {

    @Autowired
    private TripPlannerService tripPlannerService;

    @Test
    void testRealDatabaseQueriesAndTone() {
        // 1. 乘客 1（20240001 陈思远）：已在 S1（明早 08:00）持有 01A 车票，绝不应重复推荐 S1
        AiPlanRequest r1 = new AiPlanRequest();
        r1.setMessage("明早 8 点半在信息工程学院有课，从西南门出发，要前排靠窗");
        AiPlanResponseVO res1 = tripPlannerService.plan(1L, r1);
        System.out.println("[Case1-已购票避让] status=" + res1.getStatus() + " | mode=" + res1.getMode());
        System.out.println("  reply=" + res1.getReplyText());
        assertNotNull(res1.getReplyText());
        assertEquals("ALTERNATIVE", res1.getStatus(), "明天 08:30 前仅有 S1 且已购票，必须标为放宽时段的 ALTERNATIVE");
        if (!res1.getOptions().isEmpty()) {
            assertNotEquals(1L, res1.getOptions().get(0).getLegs().get(0).getScheduleId(),
                    "乘客 1 已购 S1，不应重复推荐可订 S1");
            assertNotEquals(3L, res1.getOptions().get(0).getLegs().get(0).getScheduleId(),
                    "跨午夜 23:50 的 S3 绝不能冒充早八班次排第一");
        }

        // 2. 乘客 4（王建国，未购 S1）：查明天 08:30 前到信工院，应精准命中 S1 且避开 01A/01B（已被锁）
        AiPlanRequest r2 = new AiPlanRequest();
        r2.setMessage("明早 8 点半在信息工程学院有课，从西南门出发，要前排靠窗");
        AiPlanResponseVO res2 = tripPlannerService.plan(4L, r2);
        System.out.println("[Case2-精准推荐与空座避让] status=" + res2.getStatus() + " | reply=" + res2.getReplyText());
        assertEquals(1, res2.getOptions().size(), "明天 08:30 前仅 S1 满足，不应混入跨午夜班次 S3");
        if (!res2.getOptions().isEmpty()) {
            var leg = res2.getOptions().get(0).getLegs().get(0);
            System.out.println("  schedule=" + leg.getScheduleId() + " seat=" + leg.getRecommendedSeat().getSeatNo()
                    + " seatReason=" + leg.getSeatReason());
            assertNotEquals("01A", leg.getRecommendedSeat().getSeatNo());
            assertNotEquals("01B", leg.getRecommendedSeat().getSeatNo());
        }

        // 3. 免费校医院查询
        AiPlanRequest r3 = new AiPlanRequest();
        r3.setMessage("想去校医院，有没有免费的？");
        AiPlanResponseVO res3 = tripPlannerService.plan(4L, r3);
        System.out.println("[Case3-免费模糊终点] status=" + res3.getStatus() + " | reply=" + res3.getReplyText());
        assertFalse(res3.getOptions().isEmpty());

        // 4. 多轮追问：基于上一轮“去校医院”改问“换成靠过道”
        AiPlanRequest.ChatTurn prev = new AiPlanRequest.ChatTurn();
        prev.setRole("user");
        prev.setContent("想去校医院，有没有免费的？");
        AiPlanRequest r4 = new AiPlanRequest();
        r4.setMessage("换成靠过道");
        r4.setHistory(List.of(prev));
        AiPlanResponseVO res4 = tripPlannerService.plan(4L, r4);
        System.out.println("[Case4-多轮追问换座] status=" + res4.getStatus() + " | reply=" + res4.getReplyText());
        assertTrue(res4.getIntent().getSeatPrefs().contains("AISLE"));

        // 5. 不存在的站点（防幻觉）
        AiPlanRequest r5 = new AiPlanRequest();
        r5.setMessage("明天想去火星广场");
        AiPlanResponseVO res5 = tripPlannerService.plan(4L, r5);
        System.out.println("[Case5-未知站点防幻觉] status=" + res5.getStatus() + " | reply=" + res5.getReplyText());
        assertEquals("NO_MATCH", res5.getStatus());
        assertTrue(res5.getOptions().isEmpty());

        // 6. 明德苑 -> 综合训练馆（真实 DB 仅验证诚实返回，绝不编造不存在的换乘班次）
        AiPlanRequest r6 = new AiPlanRequest();
        r6.setMessage("明天从明德苑去综合训练馆怎么坐？");
        AiPlanResponseVO res6 = tripPlannerService.plan(4L, r6);
        System.out.println("[Case6-明德苑到训练馆] status=" + res6.getStatus() + " | reply=" + res6.getReplyText());
        assertNotNull(res6.getReplyText());
    }
}
