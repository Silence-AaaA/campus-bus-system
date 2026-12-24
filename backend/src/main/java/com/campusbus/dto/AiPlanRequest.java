package com.campusbus.dto;

import com.campusbus.vo.AiPlanResponseVO.AiParsedIntentVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 乘客端智能出行规划请求
 */
public class AiPlanRequest {
    @NotBlank(message = "请输入你的出行需求")
    @Size(max = 300, message = "单次描述请控制在 300 字以内")
    private String message;

    @Valid
    @Size(max = 8, message = "上下文最多保留 8 条")
    private List<ChatTurn> history;

    private AiParsedIntentVO context;
    private Long selectedRouteId;

    public Long getSelectedRouteId() { return selectedRouteId; }
    public void setSelectedRouteId(Long selectedRouteId) { this.selectedRouteId = selectedRouteId; }
    public AiParsedIntentVO getContext() { return context; }
    public void setContext(AiParsedIntentVO context) { this.context = context; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public List<ChatTurn> getHistory() { return history; }
    public void setHistory(List<ChatTurn> history) { this.history = history; }

    public static class ChatTurn {
        @NotBlank(message = "对话角色不能为空")
        private String role; // user | assistant

        @NotBlank(message = "对话内容不能为空")
        @Size(max = 500, message = "单条历史消息过长")
        private String content;

        public String getRole() { return role; }
        public void setRole(String role) { this.role = role; }
        public String getContent() { return content; }
        public void setContent(String content) { this.content = content; }
    }
}
