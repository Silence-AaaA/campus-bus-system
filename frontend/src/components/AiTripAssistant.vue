<template>
  <section class="ai-assistant flat-card" aria-label="一句话智能找车">
    <!-- 紧凑输入条：常态只占一行，不挤压地图视野 -->
    <div class="ai-bar">
      <div class="ai-brand">
        <span class="ai-spark" aria-hidden="true">
          <svg viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" stroke-width="2.1">
            <path d="M12 3l2.2 5.8L20 11l-5.8 2.2L12 19l-2.2-5.8L4 11l5.8-2.2L12 3z" stroke-linejoin="round" />
          </svg>
        </span>
        <span class="ai-brand-name">智能找车</span>
        <span
          v-if="lastResult"
          class="ai-mode-pill"
          :class="lastResult.mode === 'LLM' ? 'is-llm' : 'is-rule'"
          :title="lastResult.mode === 'LLM' ? '已由大模型语义接口解析，行程与座位由数据库实时计算' : '当前未接入大模型 Key，使用本地确定性规则引擎解析'"
        >
          {{ lastResult.mode === 'LLM' ? 'AI 语义' : '规则解析' }}
        </span>
      </div>

      <el-input
        v-model="inputText"
        clearable
        placeholder="直接说需求，例如：明早 8 点半在信息工程学院有课，从西南门走，靠窗前排"
        class="ai-input"
        maxlength="300"
        @keydown.enter.prevent="submitQuery()"
      />

      <div class="ai-bar-actions">
        <el-button
          type="primary"
          :loading="loading"
          :disabled="!inputText.trim()"
          @click="submitQuery()"
        >
          帮我找车
        </el-button>
        <el-button
          v-if="hasConversation"
          plain
          @click="panelExpanded = !panelExpanded"
        >
          {{ panelExpanded ? '收起' : '展开结果' }}
        </el-button>
      </div>
    </div>

    <!-- 未提问时提供 3 条校内真实高频示例气泡 -->
    <div v-if="!hasConversation" class="ai-sample-row">
      <span class="sample-label">试试这样说：</span>
      <button
        v-for="sample in samplePrompts"
        :key="sample"
        type="button"
        class="sample-chip"
        @click="submitQuery(sample)"
      >
        {{ sample }}
      </button>
    </div>

    <!-- 展开结果区：解析标签 + 助手自然回复 + 可操作推荐卡片 + 快捷追问 -->
    <transition name="ai-fold">
      <div v-if="hasConversation && panelExpanded" class="ai-panel">
        <div class="ai-panel-head">
          <div class="ai-head-left">
            <span class="ai-turn-tag">已问：{{ lastUserMessage }}</span>
            <template v-if="lastResult?.intent?.summaryTags?.length">
              <span class="ai-sep">·</span>
              <span
                v-for="tag in lastResult.intent.summaryTags"
                :key="tag"
                class="intent-chip"
              >
                {{ tag }}
              </span>
            </template>
          </div>
          <div class="ai-head-right">
            <button type="button" class="ai-clear-btn" @click="clearConversation">
              重新开始
            </button>
          </div>
        </div>

        <div v-if="lastResult?.fallbackNotice" class="ai-fallback-note">
          {{ lastResult.fallbackNotice }}
        </div>

        <div v-if="loading" class="ai-loading-row">
          正在核对实时线路、到站时刻与空余座位…
        </div>

        <template v-else-if="lastResult">
          <!-- 确定性助手回复文案（纯文本插值防 XSS） -->
          <div class="ai-reply-bubble" :class="replyStatusClass">
            <p class="ai-reply-text">{{ lastResult.replyText }}</p>
          </div>

          <!-- 推荐行程卡片（最多 3 张，横向紧凑排列） -->
          <div v-if="lastResult.options?.length" class="ai-options-grid">
            <article
              v-for="(opt, idx) in lastResult.options"
              :key="opt.optionId"
              class="ai-opt-card"
              :class="{
                active: activeOptionId === opt.optionId,
                approx: opt.approximate
              }"
              @mouseenter="handlePreview(opt)"
              @click="handlePreview(opt)"
            >
              <div class="opt-head">
                <div class="opt-title-wrap">
                  <span class="opt-rank mono-num">{{ idx === 0 ? '推荐' : `备选${idx}` }}</span>
                  <strong class="opt-title">{{ opt.title }}</strong>
                </div>
                <span class="opt-price mono-num" :class="{ free: Number(opt.totalPrice) === 0 }">
                  {{ Number(opt.totalPrice) === 0 ? '免费' : formatMoney(opt.totalPrice) }}
                </span>
              </div>

              <div v-if="opt.tags?.length" class="opt-tags">
                <span
                  v-for="t in opt.tags"
                  :key="t"
                  class="flat-badge no-dot opt-tag"
                  :class="tagBadgeClass(t)"
                >
                  {{ t }}
                </span>
                <span class="opt-dur mono-num">全程约 {{ opt.totalDurationMin }} 分钟</span>
              </div>

              <p class="opt-reason">{{ opt.reason }}</p>

              <div v-if="opt.walkNote" class="opt-walk-note">
                步行提示：{{ opt.walkNote }}
              </div>

              <!-- 每一程明细与操作按钮（直达 1 程，换乘 2 程） -->
              <div class="opt-legs">
                <div
                  v-for="(leg, legIdx) in opt.legs"
                  :key="`${opt.optionId}-${leg.scheduleId}-${legIdx}`"
                  class="leg-row"
                >
                  <div class="leg-main">
                    <div class="leg-route-line">
                      <span v-if="opt.legs.length > 1" class="leg-step mono-num">第{{ legIdx + 1 }}程</span>
                      <span
                        class="route-code-pill"
                        :style="{ backgroundColor: routeColorOf(leg.routeId) }"
                      >
                        {{ leg.routeCode }}
                      </span>
                      <span class="leg-time mono-num">
                        {{ shortDate(leg.departDate) }} {{ shortHm(leg.boardDateTime) }}
                        →
                        <template v-if="leg.crossNight">次日 </template>{{ shortHm(leg.arriveDateTime) }}
                      </span>
                    </div>
                    <div class="leg-meta mono-num">
                      <span>{{ leg.originStopName }} → {{ leg.destStopName }}</span>
                      <span>· {{ leg.busPlate }}</span>
                      <span :class="{ 'low-seat': leg.remainingSeats <= 5 }">
                        · 余 {{ leg.remainingSeats }}/{{ leg.totalSeats }}
                      </span>
                    </div>
                    <div v-if="leg.seatReason" class="leg-seat-tip">
                      {{ leg.seatReason }}
                      <template v-if="leg.backupSeats?.length">
                        （备选：{{ leg.backupSeats.map((s) => s.seatNo).join(' / ') }}）
                      </template>
                    </div>
                    <div v-if="leg.originBoardingTip" class="leg-board-tip">
                      上车点：{{ leg.originBoardingTip }}
                    </div>
                  </div>

                  <div class="leg-actions">
                    <el-button
                      v-if="leg.canBook && leg.recommendedSeat"
                      type="primary"
                      size="small"
                      @click.stop="emit('quick-book', { leg, seat: leg.recommendedSeat })"
                    >
                      {{ opt.legs.length > 1 ? `订第${legIdx + 1}程` : '一键订' }} {{ leg.recommendedSeat.seatNo }}
                    </el-button>
                    <el-button
                      size="small"
                      plain
                      :disabled="!leg.canBook"
                      @click.stop="emit('open-seat-dialog', { leg, preselectSeatId: leg.recommendedSeat?.id || null })"
                    >
                      自选座位
                    </el-button>
                  </div>
                </div>
              </div>
            </article>
          </div>

          <!-- 快捷追问按钮 -->
          <div v-if="lastResult.quickReplies?.length" class="ai-quick-replies">
            <span class="qr-label">继续调整：</span>
            <button
              v-for="qr in lastResult.quickReplies"
              :key="qr"
              type="button"
              class="qr-chip"
              @click="submitQuery(qr)"
            >
              {{ qr }}
            </button>
          </div>
        </template>
      </div>
    </transition>
  </section>
</template>

<script setup>
import { computed, ref } from 'vue'
import { planAiTripApi } from '@/api/passenger'
import { formatMoney } from '@/utils/format'

const props = defineProps({
  routeColorMap: {
    type: Object,
    default: () => ({})
  }
})

const emit = defineEmits(['preview-option', 'clear-preview', 'quick-book', 'open-seat-dialog'])

const samplePrompts = [
  '明早 8 点半在信息工程学院有课，从西南门走，靠窗前排',
  '想去校医院，有没有免费的？',
  '明天从明德苑去综合训练馆怎么坐？'
]

const inputText = ref('')
const loading = ref(false)
const panelExpanded = ref(true)
const lastUserMessage = ref('')
const lastResult = ref(null)
const activeOptionId = ref('')
const history = ref([])

const hasConversation = computed(() => Boolean(lastUserMessage.value || lastResult.value))

const replyStatusClass = computed(() => {
  const st = lastResult.value?.status
  if (st === 'RECOMMENDED') return 'is-ok'
  if (st === 'ALTERNATIVE') return 'is-alt'
  if (st === 'NEED_CLARIFY') return 'is-clarify'
  return 'is-empty'
})

function routeColorOf(routeId) {
  return props.routeColorMap[routeId] || '#134E4A'
}

function shortDate(dateStr) {
  if (!dateStr) return ''
  return String(dateStr).slice(5)
}

function shortHm(dtStr) {
  if (!dtStr) return ''
  return String(dtStr).slice(11, 16)
}

function tagBadgeClass(tag) {
  if (tag === '免费' || tag === '全程免费' || tag === '直达') return 'success'
  if (tag === '余票紧张' || tag === '等待较长' || tag === '邻近站步行') return 'amber'
  if (tag === '1次换乘' || tag === '其他日期备选' || tag === '付费备选') return 'info'
  return 'neutral'
}

function handlePreview(opt) {
  activeOptionId.value = opt.optionId
  emit('preview-option', opt)
}

function clearConversation() {
  inputText.value = ''
  lastUserMessage.value = ''
  lastResult.value = null
  activeOptionId.value = ''
  history.value = []
  panelExpanded.value = false
  emit('clear-preview')
}

async function submitQuery(presetText) {
  const text = (presetText ?? inputText.value).trim()
  if (!text || loading.value) return

  inputText.value = ''
  lastUserMessage.value = text
  panelExpanded.value = true
  loading.value = true

  try {
    const res = await planAiTripApi({
      message: text,
      history: history.value.slice(-6)
    })
    lastResult.value = res
    history.value.push({ role: 'user', content: text })
    if (res?.replyText) {
      history.value.push({ role: 'assistant', content: res.replyText.slice(0, 300) })
    }
    if (history.value.length > 8) {
      history.value = history.value.slice(-8)
    }

    if (res?.options?.length) {
      activeOptionId.value = res.options[0].optionId
      emit('preview-option', res.options[0])
    } else {
      activeOptionId.value = ''
      emit('clear-preview')
    }
  } catch {
    // 全局 axios 拦截器已给出提示；保留用户输入方便重试
    if (!inputText.value) inputText.value = text
  } finally {
    loading.value = false
  }
}

async function refreshLastQuery() {
  if (!lastUserMessage.value || loading.value) return
  loading.value = true
  try {
    const prevHistory = history.value.slice(0, -2).slice(-6)
    const res = await planAiTripApi({
      message: lastUserMessage.value,
      history: prevHistory
    })
    lastResult.value = res
    if (res?.options?.length) {
      activeOptionId.value = res.options[0].optionId
      emit('preview-option', res.options[0])
    } else {
      activeOptionId.value = ''
      emit('clear-preview')
    }
  } catch {
    // 静默忽略刷新失败
  } finally {
    loading.value = false
  }
}

defineExpose({ refreshLastQuery })
</script>

<style scoped>
.ai-assistant {
  padding: 10px 12px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  border-color: var(--brand-pine-border);
  background-color: var(--bg-surface);
}

.ai-bar {
  display: flex;
  align-items: center;
  gap: 10px;
}

.ai-brand {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}

.ai-spark {
  width: 24px;
  height: 24px;
  border-radius: var(--radius-xs);
  background-color: var(--brand-pine-soft);
  border: 1px solid var(--brand-pine-border);
  color: var(--brand-pine);
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.ai-brand-name {
  font-size: 13.5px;
  font-weight: 700;
  color: var(--brand-pine);
  letter-spacing: 0.01em;
}

.ai-mode-pill {
  font-size: 10.5px;
  font-weight: 600;
  padding: 1px 6px;
  border-radius: var(--radius-pill);
  border: 1px solid transparent;
}

.ai-mode-pill.is-llm {
  color: var(--color-success);
  background-color: var(--color-success-bg);
  border-color: var(--color-success-border);
}

.ai-mode-pill.is-rule {
  color: var(--text-secondary);
  background-color: var(--bg-subtle);
  border-color: var(--border-color);
}

.ai-input {
  flex: 1;
  min-width: 180px;
}

.ai-bar-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}

.ai-sample-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  font-size: 12px;
}

.sample-label {
  color: var(--text-muted);
}

.sample-chip {
  border: 1px solid var(--border-color);
  background-color: var(--bg-subtle);
  color: var(--text-secondary);
  font-size: 11.5px;
  padding: 3px 9px;
  border-radius: var(--radius-pill);
  cursor: pointer;
  transition: border-color 0.16s ease, color 0.16s ease, background-color 0.16s ease;
}

.sample-chip:hover {
  border-color: var(--brand-pine-border);
  background-color: var(--brand-pine-soft);
  color: var(--brand-pine);
}

.ai-panel {
  border-top: 1px dashed var(--border-color);
  padding-top: 9px;
  display: flex;
  flex-direction: column;
  gap: 9px;
}

.ai-panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
}

.ai-head-left {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  font-size: 12px;
}

.ai-turn-tag {
  color: var(--text-secondary);
  font-weight: 500;
}

.ai-sep {
  color: var(--border-strong);
}

.intent-chip {
  font-size: 11px;
  font-weight: 600;
  padding: 1px 7px;
  border-radius: var(--radius-xs);
  background-color: var(--brand-pine-soft);
  color: var(--brand-pine);
  border: 1px solid var(--brand-pine-border);
}

.ai-clear-btn {
  border: none;
  background: transparent;
  color: var(--text-muted);
  font-size: 12px;
  cursor: pointer;
  padding: 2px 6px;
}

.ai-clear-btn:hover {
  color: var(--accent-amber-text);
}

.ai-fallback-note {
  font-size: 12px;
  color: var(--accent-amber-text);
  background-color: var(--accent-amber-soft);
  border: 1px solid var(--accent-amber-border);
  border-radius: var(--radius-xs);
  padding: 5px 10px;
}

.ai-loading-row {
  font-size: 12.5px;
  color: var(--text-muted);
  padding: 8px 2px;
}

.ai-reply-bubble {
  padding: 8px 12px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--border-color);
  background-color: var(--bg-subtle);
}

.ai-reply-bubble.is-ok {
  border-color: var(--brand-pine-border);
  background-color: var(--brand-pine-soft);
}

.ai-reply-bubble.is-alt {
  border-color: var(--accent-amber-border);
  background-color: var(--accent-amber-soft);
}

.ai-reply-text {
  margin: 0;
  font-size: 13px;
  line-height: 1.55;
  color: var(--text-primary);
}

.ai-options-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(310px, 1fr));
  gap: 9px;
}

.ai-opt-card {
  border: 1px solid var(--border-color);
  border-radius: var(--radius-sm);
  padding: 10px 11px;
  background-color: var(--bg-surface);
  display: flex;
  flex-direction: column;
  gap: 7px;
  cursor: pointer;
  transition: border-color 0.16s ease, box-shadow 0.16s ease, background-color 0.16s ease;
}

.ai-opt-card:hover {
  border-color: var(--brand-pine-border);
  background-color: var(--bg-hover);
}

.ai-opt-card.active {
  border-color: var(--brand-pine);
  box-shadow: 0 0 0 1px var(--brand-pine);
}

.opt-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 8px;
}

.opt-title-wrap {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.opt-rank {
  font-size: 10.5px;
  font-weight: 700;
  padding: 1px 6px;
  border-radius: var(--radius-xs);
  background-color: var(--brand-pine);
  color: #FFFFFF;
}

.ai-opt-card.approx .opt-rank {
  background-color: var(--accent-amber);
}

.opt-title {
  font-size: 13px;
  color: var(--text-primary);
}

.opt-price {
  font-size: 13.5px;
  font-weight: 700;
  color: var(--text-primary);
  flex-shrink: 0;
}

.opt-price.free {
  color: var(--color-success);
}

.opt-tags {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 5px;
}

.opt-tag {
  font-size: 10.5px;
  padding: 1px 6px;
}

.opt-dur {
  font-size: 11px;
  color: var(--text-muted);
  margin-left: auto;
}

.opt-reason {
  margin: 0;
  font-size: 12px;
  line-height: 1.45;
  color: var(--text-secondary);
}

.opt-walk-note {
  font-size: 11.5px;
  color: var(--accent-amber-text);
  background-color: var(--accent-amber-soft);
  border: 1px solid var(--accent-amber-border);
  border-radius: var(--radius-xs);
  padding: 4px 8px;
}

.opt-legs {
  display: flex;
  flex-direction: column;
  gap: 6px;
  border-top: 1px solid var(--divider-color);
  padding-top: 7px;
}

.leg-row {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
  padding: 6px 8px;
  border-radius: var(--radius-xs);
  background-color: var(--bg-subtle);
}

.leg-main {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 190px;
  flex: 1;
}

.leg-route-line {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.leg-step {
  font-size: 10.5px;
  font-weight: 700;
  color: var(--accent-amber-text);
}

.leg-time {
  font-size: 12.5px;
  font-weight: 700;
  color: var(--text-primary);
}

.leg-meta {
  font-size: 11.5px;
  color: var(--text-secondary);
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.low-seat {
  color: var(--accent-amber-text);
  font-weight: 600;
}

.leg-seat-tip {
  font-size: 11.5px;
  color: var(--brand-pine);
  font-weight: 500;
}

.leg-board-tip {
  font-size: 11px;
  color: var(--text-muted);
}

.leg-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}

.ai-quick-replies {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}

.qr-label {
  font-size: 11.5px;
  color: var(--text-muted);
}

.qr-chip {
  border: 1px solid var(--brand-pine-border);
  background-color: var(--bg-surface);
  color: var(--brand-pine);
  font-size: 11.5px;
  font-weight: 500;
  padding: 2px 9px;
  border-radius: var(--radius-pill);
  cursor: pointer;
  transition: background-color 0.15s ease, color 0.15s ease;
}

.qr-chip:hover {
  background-color: var(--brand-pine);
  color: #FFFFFF;
}

.ai-fold-enter-active,
.ai-fold-leave-active {
  transition: opacity 0.18s ease, transform 0.18s ease;
}

.ai-fold-enter-from,
.ai-fold-leave-to {
  opacity: 0;
  transform: translateY(-4px);
}

@media (max-width: 768px) {
  .ai-bar {
    flex-wrap: wrap;
  }
  .ai-bar-actions {
    width: 100%;
    justify-content: flex-end;
  }
}
</style>
