package com.campusbus.ai;

import com.campusbus.entity.ScheduleSeat;
import com.campusbus.mapper.ScheduleSeatMapper;
import com.campusbus.vo.AiPlanResponseVO.AiTripLegVO;
import com.campusbus.vo.AiPlanResponseVO.AiTripOptionVO;
import com.campusbus.vo.PassengerSeatVO;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class SeatRecommender {
    private final ScheduleSeatMapper seatMapper;

    public SeatRecommender(ScheduleSeatMapper seatMapper) {
        this.seatMapper = seatMapper;
    }

    void recommend(List<AiTripOptionVO> options, Set<String> preferences) {
        List<AiTripLegVO> legs = options.stream()
                .flatMap(option -> option.getLegs().stream())
                .filter(leg -> Boolean.TRUE.equals(leg.getCanBook()))
                .toList();
        if (legs.isEmpty()) return;

        List<Long> scheduleIds = legs.stream().map(AiTripLegVO::getScheduleId).distinct().toList();
        Map<Long, List<ScheduleSeat>> bySchedule = seatMapper.selectSeatsForRecommendation(scheduleIds).stream()
                .collect(Collectors.groupingBy(ScheduleSeat::getScheduleId));
        for (AiTripLegVO leg : legs) {
            List<ScheduleSeat> seats = bySchedule.getOrDefault(leg.getScheduleId(), List.of());
            int maxRow = seats.stream().mapToInt(ScheduleSeat::getSeatRow).max().orElse(1);
            List<PassengerSeatVO> choices = seats.stream()
                    .filter(seat -> "AVAILABLE".equals(seat.getSeatStatus()))
                    .sorted(Comparator.comparingInt((ScheduleSeat seat) -> score(seat, maxRow, preferences)).reversed())
                    .limit(3)
                    .map(this::toPassengerSeat)
                    .toList();
            if (choices.isEmpty()) continue;

            PassengerSeatVO best = choices.get(0);
            leg.setRecommendedSeat(best);
            leg.setBackupSeats(choices.subList(1, choices.size()));
            leg.setSeatReason(CampusToneFormatter.buildSeatReason(best.getSeatNo(), best.getSeatRow(),
                    best.getSeatCol(), preferences, best.getSeatRow() >= maxRow - 1, best.getSeatRow() <= 3));
        }
    }

    private int score(ScheduleSeat seat, int maxRow, Set<String> preferences) {
        int row = seat.getSeatRow();
        boolean window = "A".equals(seat.getSeatCol()) || "D".equals(seat.getSeatCol());
        if (preferences.isEmpty()) {
            return (window ? 20 : 0) + Math.max(0, 20 - row * 2);
        }
        int score = 0;
        if (preferences.contains(AiTripIntent.SEAT_WINDOW)) score += window ? 40 : -15;
        if (preferences.contains(AiTripIntent.SEAT_AISLE)) score += window ? -15 : 40;
        if (preferences.contains(AiTripIntent.SEAT_FRONT)) score += Math.max(-10, 40 - (row - 1) * 8);
        if (preferences.contains(AiTripIntent.SEAT_BACK)) score += Math.max(-10, 40 - (maxRow - row) * 8);
        return score;
    }

    private PassengerSeatVO toPassengerSeat(ScheduleSeat seat) {
        PassengerSeatVO result = new PassengerSeatVO();
        result.setId(seat.getId());
        result.setSeatNo(seat.getSeatNo());
        result.setSeatRow(seat.getSeatRow());
        result.setSeatCol(seat.getSeatCol());
        result.setSeatStatus(seat.getSeatStatus());
        return result;
    }
}
