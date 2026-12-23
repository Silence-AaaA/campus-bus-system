<template>
  <div>
    <div class="assistant" :class="{ single: !leg }">
      <section class="thread surface">
        <header class="surface-head">
          <h2><span class="spark"><SparkIcon /></span>校途出行助手</h2>
          <el-button link :icon="Plus" :disabled="loading" @click="reset">新对话</el-button>
        </header>
        <div v-if="!turn && !loading" class="greeting">
          <h1>今天想去哪儿？</h1>
          告诉我出发站、目的地和到达时间，我来帮你挑班次。
        </div>
        <div v-else class="talk" aria-live="polite">
          <details v-if="past.length" :key="turns.length + pending">
            <summary>查看前 {{ past.length }} 轮对话</summary>
            <template v-for="(item, index) in past" :key="index">
              <div class="question">{{ item.question }}</div>
              <p>{{ item.reply }}</p>
            </template>
          </details>
          <div class="question">{{ pending || turn.question }}</div>
          <div class="answer">
            <SparkIcon />
            <p v-if="loading">正在查找班次和余座…</p>
            <p v-else><span v-for="(piece, index) in highlight(turn.reply)" :key="index" :class="{ emphasis: index % 2 }">{{ piece }}</span></p>
          </div>
          <template v-if="!loading && leg">
            <div v-if="result.options.length > 1" class="choices">
              <button v-for="(item, index) in result.options" :key="item.optionId" :aria-pressed="optionIndex === index"
                @click="optionIndex = index; legIndex = 0">
                {{ index ? `备选 ${index}` : '首选' }} · {{ stopTime(item.legs[0], item.legs[0].originOffsetMin) }}
              </button>
            </div>
            <article>
              <div v-if="transfer || optionIndex || option.walkNote" class="note">{{ option.walkNote || option.reason }}</div>
              <template v-if="transfer">
                <div class="note">全程约 {{ option.totalDurationMin }} 分钟 · 合计 {{ formatMoney(option.totalPrice) }} · 两程需分别订票</div>
                <div class="choices legs">
                  <button v-for="(part, index) in option.legs" :key="part.scheduleId" :aria-pressed="legIndex === index" @click="legIndex = index">
                    第{{ index + 1 }}程 · {{ part.routeCode }}
                  </button>
                </div>
              </template>
              <div class="row">
                <span class="route"><el-icon><Van /></el-icon> {{ leg.routeCode }}</span>
                <small>{{ leg.departDate }}</small>
                <b>{{ Number(leg.price) ? formatMoney(leg.price) : '免费' }}</b>
              </div>
              <div class="journey">
                <div><strong>{{ stopTime(leg, leg.originOffsetMin) }}</strong>{{ leg.originStopName }}</div>
                <div class="duration">{{ leg.rideDurationMin }} 分钟<i></i>直达</div>
                <div><strong>{{ stopTime(leg, leg.destOffsetMin) }}</strong>{{ leg.destStopName }}</div>
              </div>
              <div class="row bottom">
                <div>
                  <el-tooltip v-if="leg.recommendedSeat && leg.canBook" placement="top" :content="seatHint">
                    <b>推荐 {{ leg.recommendedSeat.seatNo }} · {{ seatPosition(leg.recommendedSeat) }}</b>
                  </el-tooltip>
                  <small>余 {{ leg.remainingSeats }} 座　·　{{ leg.busPlate }}</small>
                </div>
                <el-button type="primary" size="large" :disabled="!leg.canBook && !leg.alreadyBooked" @click="booking.open(leg)">
                  {{ bookingLabel(leg) }}
                </el-button>
              </div>
            </article>
          </template>
        </div>
        <div class="input-area">
          <div v-if="!loading" class="choices">
            <button v-for="text in suggestions" :key="text" @click="ask(text)">{{ text }}</button>
          </div>
          <form @submit.prevent="ask(input)">
            <input v-model="input" aria-label="出行需求" maxlength="300" autocomplete="off" :placeholder="turn ? '继续追问，或告诉我新的出行需求…' : '从哪里出发？想几点到？'" />
            <el-button type="primary" native-type="submit" :icon="Top" :loading="loading" aria-label="发送" />
          </form>
        </div>
      </section>
      <TripMap v-if="leg" :trip="leg" />
    </div>
    <footer>{{ result?.fallbackNotice || '班次、余票和座位以确认订票时为准' }}</footer>
    <BookingDialog ref="booking" @booked="markBooked" @refresh="refreshLeg" />
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { Plus, Top, Van } from '@element-plus/icons-vue'
import { getDailySchedules, getPassengerSeatsApi, planAiTripApi } from '@/api/passenger'
import { bookingLabel, formatMoney, stopMinutes, stopTime } from '@/utils/format'
import TripMap from './TripMap.vue'
import BookingDialog from './BookingDialog.vue'
import SparkIcon from './SparkIcon.vue'

const examples = ['明早 8:30 在弘德楼上课，从西南门走，想坐前排靠窗。', '明德苑到校医院有免费班车吗？', '明天从明德苑怎么去综合训练馆？']
const input = ref('')
const pending = ref('')
const loading = computed(() => Boolean(pending.value))
const turns = ref([])
const turn = computed(() => turns.value.at(-1))
const past = computed(() => loading.value ? turns.value : turns.value.slice(0, -1))
const result = ref(null)
const optionIndex = ref(0)
const legIndex = ref(0)
const option = computed(() => result.value?.options?.[optionIndex.value])
const leg = computed(() => option.value?.legs[legIndex.value])
const transfer = computed(() => option.value?.legs.length > 1)
const seatHint = computed(() => {
  const current = leg.value
  const backups = current.backupSeats?.map(seat => seat.seatNo).join(' / ')
  return [current.seatReason, backups && `备选：${backups}`].filter(Boolean).join(' · ')
})
const booking = ref(null)
const suggestions = computed(() => {
  const replies = result.value?.quickReplies || []
  if (!leg.value) return replies.length ? replies : examples
  const seat = leg.value.recommendedSeat
  const change = seat && ['B', 'C'].includes(seat.seatCol) ? '换成靠窗' : '换成靠过道'
  const later = turn.value?.question === '晚一班呢？' ? '早一班呢？' : '晚一班呢？'
  return ['在哪儿上车？', change, ...(transfer.value ? [] : [later]), ...replies.filter(text => !/靠窗|过道/.test(text))]
})

function highlight(text) {
  return text.split(/(\d{1,2}:\d\d|\d+\s*分钟|R\d{3,})/g)
}

function seatPosition(seat) {
  const side = ['A', 'D'].includes(seat.seatCol) ? '靠窗' : '靠过道'
  return (seat.seatRow <= 2 ? '前排' : `第 ${seat.seatRow} 排`) + side
}

function reset() {
  turns.value = []
  result.value = null
  input.value = ''
  optionIndex.value = legIndex.value = 0
}

function markBooked(id) {
  for (const plan of result.value.options) {
    for (const part of plan.legs) {
      if (part.scheduleId !== id || part.alreadyBooked) continue
      part.alreadyBooked = true
      part.canBook = false
      part.remainingSeats = Math.max(0, part.remainingSeats - 1)
    }
  }
}

async function refreshLeg() {
  const current = leg.value
  current.recommendedSeat = null
  const rows = await getDailySchedules(current.departDate, current.routeId).catch(() => null)
  if (!rows) return
  const updated = rows.find(row => row.id === current.scheduleId)
  Object.assign(current, updated || { canBook: false })
}

async function findSeat(current, aisle, preferredRow) {
  const seats = await getPassengerSeatsApi(current.scheduleId)
  const available = seats.filter(seat => seat.seatStatus === 'AVAILABLE')
  current.remainingSeats = available.length
  if (!available.length) current.canBook = false
  if (!available.some(seat => seat.id === current.recommendedSeat?.id)) current.recommendedSeat = null
  const side = aisle ? ['B', 'C'] : ['A', 'D']
  const distance = seat => Math.abs(seat.seatRow - preferredRow)
  const matches = available.filter(seat => side.includes(seat.seatCol)).sort((first, second) => distance(first) - distance(second))
  current.backupSeats = matches.slice(1, 3)
  if (matches.length) {
    current.recommendedSeat = matches[0]
    current.seatReason = seatPosition(matches[0])
  }
  return matches[0]
}

async function changeSeat(aisle) {
  const current = leg.value
  if (!current.canBook) return '这班车目前不能选座，请换一个班次。'
  const next = await findSeat(current, aisle, current.recommendedSeat?.seatRow || 1)
  if (!next) return `这班车没有${aisle ? '靠过道' : '靠窗'}的空座了，可以看看其他班次。`
  return `发车时间不变，推荐 ${next.seatNo}（${seatPosition(next)}）。点「选座订票」可以查看座位图再确认。`
}

async function adjacentTrip(earlier) {
  const current = leg.value
  const rows = await getDailySchedules(current.departDate, current.routeId)
  const available = rows.filter(row => row.canBook)
  const next = earlier ? available.filter(row => row.departTime < current.departTime).at(-1)
    : available.find(row => row.departTime > current.departTime)
  if (!next) return `这条线路当天没有更${earlier ? '早' : '晚'}的可订班次了。`
  const replacement = { ...current, ...next, scheduleId: next.id, recommendedSeat: null, backupSeats: [], seatReason: '' }
  const previous = current.recommendedSeat
  await findSeat(replacement, ['B', 'C'].includes(previous?.seatCol), previous?.seatRow || 1)
  if (!replacement.canBook) return '这班车刚刚售罄，请重新查询。'
  const arrival = stopTime(replacement, current.destOffsetMin)
  const deadline = result.value.intent?.arriveBefore
  let margin = ''
  if (deadline && (!result.value.intent.departDate || result.value.intent.departDate === current.departDate)) {
    const diff = stopMinutes(next, current.destOffsetMin) - stopMinutes({ departTime: deadline })
    margin = diff ? `比 ${deadline.slice(0, 5)} ${diff > 0 ? '晚' : '早'} ${Math.abs(diff)} 分钟。` : '刚好赶上，没留步行时间。'
  }
  result.value.options = [{ optionId: 'adjacent', legs: [replacement] }]
  optionIndex.value = legIndex.value = 0
  return `${earlier ? '上一班' : '下一班'}可订的车 ${stopTime(replacement, current.originOffsetMin)} 上车，预计 ${arrival} 到${current.destStopName}。${margin}`
}

async function getReply(question) {
  if (leg.value) {
    if (/^在哪[儿里]?上车[？?]?$/.test(question)) {
      const current = leg.value
      return `在${current.originStopName}上车。${current.originBoardingTip || ''} 认准车牌 ${current.busPlate}，预计 ${stopTime(current, current.originOffsetMin)} 到站。`
    }
    if (/^换成靠(窗|过道)$/.test(question)) return changeSeat(question.includes('过道'))
    if (!transfer.value && /^[早晚]一班(呢)?[？?]?$/.test(question)) return adjacentTrip(question.startsWith('早'))
  }
  const history = turns.value.slice(-4).flatMap(item => [
    { role: 'user', content: item.question }, { role: 'assistant', content: item.reply.slice(0, 500) }
  ])
  const data = await planAiTripApi({ message: question, history })
  result.value = data
  optionIndex.value = legIndex.value = 0
  return data.replyText.replaceAll('左侧地图', '行程地图')
    .replace('点卡片可在行程地图高亮路线，确认没问题就能直接订。', '')
    .replace('点卡片可在行程地图联动预览。', '切换后可查看对应路线。')
}

async function ask(value) {
  const question = value.trim()
  if (!question || loading.value) return
  pending.value = question
  input.value = ''
  try {
    const reply = await getReply(question)
    turns.value.push({ question, reply })
  } catch {
    if (!input.value) input.value = question
  } finally {
    pending.value = ''
  }
}
</script>

<style scoped>
.assistant { display: grid; grid-template-columns: 1.16fr 1fr; gap: 20px; }
.single { grid-template-columns: 1fr; max-width: 700px; margin: 45px auto 0; }
.thread { display: flex; flex-direction: column; }
.spark { display: grid; place-items: center; width: 32px; height: 32px; border-radius: 10px; color: white; background: linear-gradient(135deg,#71a8ff,#215ef5 60%,#8567ef); }
.greeting { text-align: center; padding: 54px 10px 32px; color: var(--text-muted); }
h1 { color: var(--text-primary); font-size: 26px; margin: 0 0 6px; }
.talk { padding: 20px 22px 0; display: flex; flex-direction: column; gap: 16px; overflow-wrap: anywhere; }
.question { align-self: end; max-width: 88%; background: var(--brand-primary-soft); color: #163d76; padding: 11px 16px; border-radius: 14px 4px 14px 14px; }
.answer { display: flex; gap: 10px; font-size: 15px; line-height: 1.8; }
.answer svg { flex: none; margin-top: 4px; color: var(--brand-primary); }
p { margin: 0; white-space: pre-wrap; }
.emphasis, .route { color: var(--brand-primary); font-weight: 650; }
details, .note, small, footer { color: var(--text-muted); font-size: 13px; }
details .question { width: fit-content; margin: 14px 0 10px auto; }
summary { cursor: pointer; }
article { padding: 17px; border: 1px solid #d1def3; border-radius: 14px; background: linear-gradient(#f6f9ff, white); margin-left: 28px; }
.note, .legs { margin-bottom: 12px; }
.row, .route { display: flex; align-items: center; gap: 9px; }
.row > b, .bottom .el-button { margin-left: auto; font-size: 16px; }
.journey { display: grid; grid-template-columns: 1fr 27% 1fr; color: var(--text-secondary); padding: 16px 0; font-size: 13px; align-items: center; }
.journey strong { display: block; font: bold 28px/1.4 Arial, sans-serif; color: var(--text-primary); }
.journey div:last-child { text-align: right; }
.duration { text-align: center; font-size: 12px; }
.duration i { display: block; height: 1px; background: #a5b5cc; margin: 6px 0; }
.bottom { border-top: 1px dashed #d6dfed; padding-top: 13px; }
.bottom small { display: block; margin-top: 3px; }
.input-area { margin-top: auto; padding: 20px 22px 24px; display: flex; flex-direction: column; gap: 14px; }
.single .input-area { flex-direction: column-reverse; }
.choices { display: flex; gap: 8px; flex-wrap: wrap; }
.choices button { padding: 6px 11px; border-radius: 16px; font-size: 13px; text-align: left; color: var(--text-secondary); border: 1px solid var(--border-color); background: white; cursor: pointer; }
.choices button:hover, .choices button[aria-pressed=true] { color: var(--brand-primary); border-color: var(--brand-primary-border); background: var(--brand-primary-soft); }
form { display: flex; gap: 10px; border: 1px solid #d4dceb; border-radius: 13px; padding: 8px 8px 8px 14px; box-shadow: var(--shadow-xs); }
form:focus-within { border-color: var(--brand-primary); }
form input { flex: 1; min-width: 0; font: inherit; border: none; outline: none; }
form .el-button { width: 36px; height: 36px; font-size: 20px; }
footer { text-align: center; margin-top: 16px; }
</style>
