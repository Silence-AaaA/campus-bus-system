package com.campusbus.service;

import com.campusbus.common.BusinessException;
import com.campusbus.common.PageResult;
import com.campusbus.dto.OrderCreateRequest;
import com.campusbus.dto.RefundApplyRequest;
import com.campusbus.dto.RefundReviewRequest;
import com.campusbus.entity.TicketOrder;
import com.campusbus.mapper.ScheduleMapper;
import com.campusbus.mapper.ScheduleSeatMapper;
import com.campusbus.mapper.TicketOrderMapper;
import com.campusbus.vo.OrderDetailVO;
import com.campusbus.vo.ScheduleForBookVO;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class OrderService {
    private static final DateTimeFormatter ORDER_TIME_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final String RANDOM_CHARS = "0123456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final TicketOrderMapper ticketOrderMapper;
    private final ScheduleMapper scheduleMapper;
    private final ScheduleSeatMapper scheduleSeatMapper;

    public OrderService(TicketOrderMapper ticketOrderMapper,
                        ScheduleMapper scheduleMapper,
                        ScheduleSeatMapper scheduleSeatMapper) {
        this.ticketOrderMapper = ticketOrderMapper;
        this.scheduleMapper = scheduleMapper;
        this.scheduleSeatMapper = scheduleSeatMapper;
    }

    public PageResult<OrderDetailVO> pagePassengerOrders(Long passengerId, String orderStatus, Long routeId,
                                                         LocalDate departDate, Integer pageNum, Integer pageSize) {
        int pn = PageResult.normalizePageNum(pageNum);
        int ps = PageResult.normalizePageSize(pageSize);
        int offset = PageResult.calculateOffset(pn, ps);
        long total = ticketOrderMapper.countPage(passengerId, orderStatus, routeId, departDate, null);
        List<OrderDetailVO> list = total > 0
                ? ticketOrderMapper.selectPage(passengerId, orderStatus, routeId, departDate, null, offset, ps)
                : List.of();
        return new PageResult<>(list, total, pn, ps);
    }

    public PageResult<OrderDetailVO> pageAdminOrders(String orderStatus, Long routeId, LocalDate departDate,
                                                     String keyword, Integer pageNum, Integer pageSize) {
        int pn = PageResult.normalizePageNum(pageNum);
        int ps = PageResult.normalizePageSize(pageSize);
        int offset = PageResult.calculateOffset(pn, ps);
        long total = ticketOrderMapper.countPage(null, orderStatus, routeId, departDate, keyword);
        List<OrderDetailVO> list = total > 0
                ? ticketOrderMapper.selectPage(null, orderStatus, routeId, departDate, keyword, offset, ps)
                : List.of();
        return new PageResult<>(list, total, pn, ps);
    }

    public OrderDetailVO getPassengerOrderDetail(Long orderId, Long passengerId) {
        OrderDetailVO vo = ticketOrderMapper.selectDetailById(orderId, passengerId);
        if (vo == null) {
            throw new BusinessException(404, "订单不存在");
        }
        return vo;
    }

    /**
     * 选座订票并发事务（严格遵循《系统分析.md》2.3 流程图）
     * C1(FOR SHARE 读线路/班次) -> C2(截止>15分 & 限购1张) -> U1(锁座) -> U2(扣余票) -> INS(写订单)
     */
    @Transactional
    public OrderDetailVO createOrder(Long passengerId, OrderCreateRequest request) {
        Long scheduleId = request.getScheduleId();
        Long seatId = request.getSeatId();

        // C1: FOR SHARE 读线路与班次状态
        ScheduleForBookVO schedule = scheduleMapper.selectForShareWithRoute(scheduleId);
        if (schedule == null) {
            throw new BusinessException(404, "班次不存在");
        }
        if (!Integer.valueOf(1).equals(schedule.getRouteStatus()) || !"OPEN".equals(schedule.getStatus())) {
            throw new BusinessException(409, "当前线路已停用或班次不可售");
        }

        // C2: 距发车 > 15分钟 且 同班次无有效票
        if (!Boolean.TRUE.equals(schedule.getBeforeCutoff())) {
            throw new BusinessException(409, "距发车已不足 15 分钟，停止订票");
        }
        if (ticketOrderMapper.countActiveBooking(scheduleId, passengerId) > 0) {
            throw new BusinessException(409, "您在该班次已持有有效车票，限购 1 张");
        }

        // U1: 原子锁座（同时校验 seat_id 归属 schedule_id）
        int seatRows = scheduleSeatMapper.lockSeatAtomic(seatId, scheduleId);
        if (seatRows != 1) {
            throw new BusinessException(409, "该座位已被抢占或无效，请重新选择");
        }

        // U2: 原子扣余票（再次校验 OPEN、余票 > 0 及 15 分钟截止）
        int scheduleRows = scheduleMapper.decrementRemainingSeatAtomic(scheduleId);
        if (scheduleRows != 1) {
            throw new BusinessException(409, "班次状态已变更、已过截止时间或余票不足");
        }

        // INS: 写入订单（成交价快照取 DB 的 schedule.price）
        TicketOrder order = new TicketOrder();
        order.setOrderNo(generateOrderNo(scheduleMapper.selectNow()));
        order.setPassengerId(passengerId);
        order.setScheduleId(scheduleId);
        order.setSeatId(seatId);
        order.setAmount(schedule.getPrice());
        try {
            ticketOrderMapper.insert(order);
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(409, "您在该班次已持有有效车票，限购 1 张");
        }

        return ticketOrderMapper.selectDetailById(order.getId(), passengerId);
    }

    @Transactional
    public OrderDetailVO applyRefund(Long orderId, Long passengerId, RefundApplyRequest request) {
        OrderDetailVO existing = ticketOrderMapper.selectDetailById(orderId, passengerId);
        if (existing == null) {
            throw new BusinessException(404, "订单不存在");
        }
        if (!"BOOKED".equals(existing.getOrderStatus())) {
            throw new BusinessException(409, "仅已订票状态的订单可发起退票申请");
        }
        int rows = ticketOrderMapper.applyRefundAtomic(orderId, passengerId, request.getRefundReason());
        if (rows != 1) {
            throw new BusinessException(409, "当前距发车已不足 15 分钟或订单状态已变更，无法申请退票");
        }
        return ticketOrderMapper.selectDetailById(orderId, passengerId);
    }

    /**
     * 管理员退票审批（严格遵循《系统分析.md》2.4 事务顺序）
     * 通过：ticket_order -> schedule_seat -> schedule 逐条校验影响行数均为 1（不限 15 分钟）
     * 驳回：必填原因，终态维持锁座与 active_flag = 1
     */
    @Transactional
    public OrderDetailVO reviewRefund(Long orderId, Long adminId, RefundReviewRequest request) {
        String action = request.getAction();
        String remark = request.getReviewRemark() == null ? "" : request.getReviewRemark().trim();

        if ("REJECT".equals(action)) {
            if (remark.isEmpty()) {
                throw new BusinessException(400, "驳回为终态操作，请填写明确的驳回意见");
            }
            TicketOrder order = ticketOrderMapper.selectForUpdate(orderId);
            if (order == null) {
                throw new BusinessException(404, "订单不存在");
            }
            int rows = ticketOrderMapper.rejectRefundAtomic(orderId, adminId, remark);
            if (rows != 1) {
                throw new BusinessException(409, "仅待审核退票的订单允许驳回");
            }
            return ticketOrderMapper.selectDetailById(orderId, null);
        }

        // APPROVE: 按严格顺序更新 3 张表并逐条校验影响行数均为 1
        TicketOrder order = ticketOrderMapper.selectForUpdate(orderId);
        if (order == null) {
            throw new BusinessException(404, "订单不存在");
        }
        String finalRemark = remark.isEmpty() ? "审核通过，已释放座位并回补余票" : remark;

        int orderRows = ticketOrderMapper.approveRefundAtomic(orderId, adminId, finalRemark);
        if (orderRows != 1) {
            throw new BusinessException(409, "仅待审核退票的订单允许审批通过");
        }

        int seatRows = scheduleSeatMapper.releaseSeatAtomic(order.getSeatId(), order.getScheduleId());
        if (seatRows != 1) {
            throw new BusinessException(409, "座位状态异常，退票审批已回滚");
        }

        int scheduleRows = scheduleMapper.incrementRemainingSeatAtomic(order.getScheduleId());
        if (scheduleRows != 1) {
            throw new BusinessException(409, "班次余票数据异常，退票审批已回滚");
        }

        return ticketOrderMapper.selectDetailById(orderId, null);
    }

    private String generateOrderNo(LocalDateTime now) {
        StringBuilder sb = new StringBuilder(22);
        sb.append("BT").append(now.format(ORDER_TIME_FMT));
        for (int i = 0; i < 6; i++) {
            sb.append(RANDOM_CHARS.charAt(SECURE_RANDOM.nextInt(RANDOM_CHARS.length())));
        }
        return sb.toString();
    }
}
