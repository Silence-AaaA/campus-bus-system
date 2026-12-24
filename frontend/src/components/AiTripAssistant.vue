<template>
  <div>
    <div class="assistant">
      <section class="thread surface">
        <header class="surface-head">
          <h2><span class="spark"><SparkIcon /></span>校途出行助手</h2>
          <el-button link :icon="Plus" :disabled="loading || !turn" @click="reset">新对话</el-button>
        </header>
        <div ref="thread" class="talk" role="log" aria-label="出行对话">
          <div v-if="!turn && !loading" class="greeting">
            <h1>今天想去哪儿？</h1>
            <p>告诉我你在哪儿上车、几点要到，我来帮你挑班次。</p>
            <button v-for="example in examples" :key="example.text" @click="ask(example.text)">
              <el-icon><component :is="example.icon" /></el-icon>{{ example.text }}<el-icon><Right /></el-icon>
            </button>
          </div>
          <template v-for="(item, index) in turns" :key="index">
            <div class="question">{{ item.question }}</div>
            <div class="answer">
              <SparkIcon />
              <p><span v-for="(piece, part) in highlight(item.reply)" :key="part" :class="{ emphasis: part % 2 }">{{ piece }}</span></p>
            </div>
            <div v-if="item.trip" class="history-trip">
              <el-icon><Van /></el-icon><p>{{ item.trip }}</p>
            </div>
          </template>
          <template v-if="loading">
            <div class="question">{{ pending }}</div>
            <div class="answer"><SparkIcon />正在查询班车信息…</div>
          </template>
          <template v-if="!loading && leg">
            <div v-if="result.options.length > 1" class="choices plans">
              <button v-for="(item, index) in result.options" :key="item.optionId" :aria-pressed="optionIndex === index"
                @click="optionIndex = index; legIndex = 0">
                {{ index ? `备选 ${index}` : '首选' }} · {{ stopTime(item.legs[0], item.legs[0].originOffsetMin) }}
                {{ item.walkNote ? '含步行' : item.legs.length > 1 ? '换乘' : '直达' }}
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
                <el-button type="primary" size="large" :loading="checking" :disabled="!leg.canBook && !leg.alreadyBooked" @click="openBooking">
                  {{ bookingLabel(leg) }}
                </el-button>
              </div>
            </article>
          </template>
        </div>
        <div class="input-area">
          <div v-if="turn && !loading" class="choices">
            <button v-for="text in suggestions" :key="text" @click="ask(text)">{{ text }}</button>
          </div>
          <form @submit.prevent="ask(input)">
            <input ref="field" v-model="input" aria-label="出行需求" maxlength="300" autocomplete="off" :placeholder="requirements.length ? '继续追问，例如：那后天呢？' : '从哪里出发？想几点到？'" />
            <el-button type="primary" native-type="submit" :icon="Top" :loading="loading" :disabled="!input.trim()" aria-label="发送" />
          </form>
        </div>
      </section>
      <aside>
        <TripMap :trip="leg" :title="leg ? '行程地图' : '校园地图'" />
        <section class="surface needs">
          <h2><el-icon><Location /></el-icon>当前出行需求</h2>
          <div v-if="requirements.length" class="tags">
            <span v-for="text in requirements" :key="text">{{ text }}</span>
          </div>
          <p v-else>查到班次后，可以直接问「晚一班呢？」或「换成靠窗」。</p>
        </section>
      </aside>
    </div>
    <footer>班次、余票和座位以确认订票时为准</footer>
    <BookingDialog ref="booking" @booked="markBooked" @refresh="refreshLeg(leg)" />
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { Clock, Location, Plus, Right, Tickets, Top, Van } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { loadTripSession, saveTripSession } from '@/utils/tripSession'
import { getDailySchedules, getPassengerSeatsApi, planAiTripApi } from '@/api/passenger'
import { bookingLabel, formatMoney, stopMinutes, stopTime } from '@/utils/format'
import TripMap from './TripMap.vue'
import BookingDialog from './BookingDialog.vue'
import SparkIcon from './SparkIcon.vue'

const examples = [
  { icon: Location, text: '现在都有哪些站点？' },
  { icon: Clock, text: '明早 8:30 在弘德楼上课，从西南门走，想坐前排靠窗。' },
  { icon: Tickets, text: '明德苑到校医院有免费班车吗？' },
  { icon: Van, text: '明天从明德苑怎么去综合训练馆？' }
]
const auth = useAuthStore()
const userId = auth.user?.id
const saved = loadTripSession(userId)
const thread = ref(null)
const field = ref(null)
const input = ref('')
const pending = ref('')
const loading = computed(() => Boolean(pending.value))
const checking = ref(false)
const turns = ref(saved?.turns || [])
const turn = computed(() => turns.value.at(-1))
const result = ref(saved?.result || null)
const optionIndex = ref(saved?.optionIndex || 0)
const legIndex = ref(saved?.legIndex || 0)
const option = computed(() => result.value?.options?.[optionIndex.value])
const leg = computed(() => option.value?.legs[legIndex.value])
const transfer = computed(() => option.value?.legs.length > 1)
const seatNames = { FRONT: '前排', BACK: '后排', WINDOW: '靠窗', AISLE: '靠过道' }
const requirements = computed(() => {
  const intent = result.value?.intent
  if (!intent) return []
  const { originStopName, destStopName, departDate, departAfter, departBefore, arriveBefore } = intent
  const route = originStopName && destStopName ? `${originStopName} → ${destStopName}`
    : originStopName ? `从${originStopName}出发` : destStopName && `去${destStopName}`
  const departure = departAfter && departBefore ? `${departAfter}–${departBefore} 出发`
    : departAfter ? `${departAfter} 后出发` : departBefore && `${departBefore} 前出发`
  return [route, departDate, departure, arriveBefore && `${arriveBefore} 前到`, intent.preferFree && '优先免费',
    Object.keys(seatNames).filter(pref => intent.seatPrefs?.includes(pref)).map(pref => seatNames[pref]).join('')].filter(Boolean)
})
const seatHint = computed(() => {
  const current = leg.value
  const backups = current.backupSeats?.map(seat => seat.seatNo).join(' / ')
  return [current.seatReason, backups && `备选：${backups}`].filter(Boolean).join(' · ')
})
const booking = ref(null)
const suggestions = computed(() => {
  const replies = result.value?.quickReplies || []
  if (!leg.value) return replies
  const seat = leg.value.recommendedSeat
  const change = seat && ['B', 'C'].includes(seat.seatCol) ? '换成靠窗' : '换成靠过道'
  const later = /晚一|下一班/.test(turn.value?.question) ? '早一班呢？' : '晚一班呢？'
  return ['在哪儿上车？', change, ...(transfer.value ? [] : [later]), ...replies.filter(text => !/靠窗|过道/.test(text))].slice(0, 4)
})

watch([turns, result, optionIndex, legIndex], () => {
  if (auth.user?.id !== userId || !localStorage.getItem('campus_bus_token')) return
  saveTripSession(userId, {
    turns: turns.value.slice(-50), result: result.value, optionIndex: optionIndex.value, legIndex: legIndex.value
  })
}, { deep: true })

function scrollToLatest() {
  thread.value.scrollTop = thread.value.scrollHeight
}

watch([pending, optionIndex, legIndex], scrollToLatest, { flush: 'post' })
onMounted(() => {
  scrollToLatest()
  if (leg.value) refreshLeg(leg.value)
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
  field.value.focus()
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

async function refreshLeg(current) {
  const rows = await getDailySchedules(current.departDate, current.routeId).catch(() => null)
  if (!rows) return false
  const updated = rows.find(row => row.id === current.scheduleId)
  if (!updated || updated.busPlate !== current.busPlate) current.recommendedSeat = null
  Object.assign(current, updated || { canBook: false, alreadyBooked: false })
  return true
}

async function openBooking() {
  const current = leg.value
  checking.value = true
  const refreshed = await refreshLeg(current)
  checking.value = false
  if (!refreshed || current !== leg.value || loading.value) return
  if (!current.canBook && !current.alreadyBooked) {
    ElMessage.info('这班车已不可订，请换个班次。')
    return
  }
  booking.value.open(current)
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
  const intent = result.value.intent
  intent.seatPrefs = [...intent.seatPrefs.filter(value => value === 'FRONT' || value === 'BACK'), aisle ? 'AISLE' : 'WINDOW']
  if (!next) return `这班车没有${aisle ? '靠过道' : '靠窗'}的空座了，可以看看其他班次。`
  return `还是这班车，推荐 ${next.seatNo}（${seatPosition(next)}）。`
}

async function adjacentTrip(earlier) {
  const current = leg.value
  const rows = await getDailySchedules(current.departDate, current.routeId)
  const available = rows.filter(row => row.canBook && (!result.value.intent.preferFree || !Number(row.price)))
  const next = earlier ? available.filter(row => row.departTime < current.departTime).at(-1)
    : available.find(row => row.departTime > current.departTime)
  if (!next) return `这条线路当天没有更${earlier ? '早' : '晚'}的${result.value.intent.preferFree ? '免费' : ''}可订班次了。`
  const replacement = { ...current, ...next, scheduleId: next.id, recommendedSeat: null, backupSeats: [], seatReason: '' }
  const previous = current.recommendedSeat
  const prefs = result.value.intent.seatPrefs
  const aisle = prefs.includes('AISLE') || (!prefs.includes('WINDOW') && ['B', 'C'].includes(previous?.seatCol))
  await findSeat(replacement, aisle, previous?.seatRow || 1)
  if (!replacement.canBook) return '这班车刚刚售罄，请重新查询。'
  const arrival = stopTime(replacement, current.destOffsetMin)
  const deadline = result.value.intent?.arriveBefore
  let margin = ''
  if (deadline && (!result.value.intent.departDate || result.value.intent.departDate === current.departDate)) {
    const diff = stopMinutes(next, current.destOffsetMin) - stopMinutes({ departTime: deadline })
    const minutes = Math.abs(diff)
    const hours = Math.floor(minutes / 60)
    const duration = [hours && `${hours} 小时`, minutes % 60 && `${minutes % 60} 分钟`].filter(Boolean).join(' ')
    margin = diff ? `比 ${deadline.slice(0, 5)} ${diff > 0 ? '晚' : '早'} ${duration}。` : '刚好赶上，没留步行时间。'
  }
  result.value.options = [{ optionId: 'adjacent', legs: [replacement] }]
  optionIndex.value = legIndex.value = 0
  return `${earlier ? '上一班' : '下一班'}可订的车 ${stopTime(replacement, current.originOffsetMin)} 上车，预计 ${arrival} 到${current.destStopName}。${margin}`
}

async function getReply(question) {
  if (leg.value) {
    const followUp = question.replace(/[？?。！!，,\s]/g, '').replace(/^(请问|可以|能不能|能|有没有|我想|帮我)/, '')
    if (/^(?:(?:我|这班车)?(?:在|从)?哪[儿里站]?(?:上车|坐车|等车)|上车点(?:在哪[儿里]?)?)[呢吗]?$/.test(followUp)) {
      const current = leg.value
      const tip = current.originBoardingTip ? `，${current.originBoardingTip.replace(/。$/, '')}` : ''
      return `在${current.originStopName}上车${tip}。车牌是 ${current.busPlate}，预计 ${stopTime(current, current.originOffsetMin)} 到站。`
    }
    if (/^(?:换成|换个|换到|换|坐|选个|要)?(?:靠窗|靠?过道)(?:边)?的?(?:座位|位置)?[吗呢吧]?$/.test(followUp)) {
      return changeSeat(followUp.includes('过道'))
    }
    const adjacent = followUp.match(/^(?:换成|换|再)?([早晚上下])(?:一?班车?|一?点儿?|些)的?[吗呢吧]?$/)
    if (!transfer.value && adjacent) return adjacentTrip('早上'.includes(adjacent[1]))
  }
  const history = turns.value.slice(-4).flatMap(item => [
    { role: 'user', content: item.question }, { role: 'assistant', content: item.reply.slice(0, 500) }
  ])
  const data = await planAiTripApi({ message: question, history, context: result.value?.intent, selectedRouteId: leg.value?.routeId })
  result.value = data
  optionIndex.value = legIndex.value = 0
  return data.replyText
}

function tripSummary() {
  return option.value?.legs.map(part => {
    const board = stopTime(part, part.originOffsetMin)
    const arrival = stopTime(part, part.destOffsetMin)
    const seat = part.recommendedSeat ? ` · 推荐 ${part.recommendedSeat.seatNo}` : ''
    return `${part.departDate} · ${part.routeCode} · ${board} ${part.originStopName} → ${arrival} ${part.destStopName}${seat}`
  }).join('\n')
}

async function ask(value) {
  const question = value.trim()
  if (!question || loading.value) return
  const previous = tripSummary()
  pending.value = question
  input.value = ''
  field.value.focus()
  try {
    const reply = await getReply(question)
    if (turn.value && previous && previous !== tripSummary()) turn.value.trip = previous
    turns.value.push({ question, reply })
  } catch {
    if (!input.value) input.value = question
  } finally {
    pending.value = ''
  }
}
</script>

<style scoped>
.assistant { display: grid; grid-template-columns: 1.16fr 1fr; gap: 20px; height: clamp(540px, 100dvh - 148px, 880px); }
.thread, aside { min-height: 0; min-width: 0; display: flex; flex-direction: column; }
aside { gap: 16px; overflow: auto; }
aside :deep(.route-map) { flex: 1 0 auto; display: flex; flex-direction: column; --map-height: 100%; }
aside :deep(.map-frame) { flex: 1; min-height: 218px; }
aside :deep(.canvas) { position: absolute; inset: 0; }
.needs { padding: 16px 20px; }
.needs h2 { margin: 0 0 10px; display: flex; align-items: center; gap: 8px; font-size: 16px; }
.needs .el-icon, .greeting .el-icon { color: var(--brand-primary); font-size: 18px; }
.tags { display: flex; flex-wrap: wrap; gap: 7px; }
.tags span { border-radius: 6px; padding: 4px 9px; color: var(--brand-blue-dark); background: var(--brand-blue-soft); font-size: 13px; }
.needs p { color: var(--text-muted); }
.spark { display: grid; place-items: center; width: 32px; height: 32px; border-radius: 10px; color: white; background: linear-gradient(135deg,#71a8ff,#215ef5 60%,#8567ef); }
.greeting { margin: auto; color: var(--text-muted); width: min(100%, 450px); }
.greeting p { margin-bottom: 24px; }
.greeting button { width: 100%; display: flex; align-items: center; gap: 12px; margin-top: 10px; padding: 14px; border-radius: 12px; background: white; border: 1px solid var(--border-color); font: inherit; cursor: pointer; color: var(--text-secondary); text-align: left; }
.greeting button:hover { background: var(--bg-hover); border-color: var(--brand-primary-border); }
.greeting button .el-icon:last-child { margin-left: auto; color: var(--text-muted); }
h1 { color: var(--text-primary); font-size: 26px; margin: 0 0 6px; }
.talk { flex: 1; overflow-y: auto; overscroll-behavior: contain; padding: 20px 22px; display: flex; flex-direction: column; gap: 16px; overflow-wrap: anywhere; }
.talk > * { flex-shrink: 0; }
.question { align-self: end; max-width: 88%; background: var(--brand-primary-soft); color: #163d76; padding: 11px 16px; border-radius: 14px 4px 14px 14px; }
.answer { display: flex; gap: 10px; font-size: 15px; line-height: 1.8; }
.answer svg { flex: none; margin-top: 4px; color: var(--brand-primary); }
p { margin: 0; white-space: pre-wrap; }
.emphasis, .route { color: var(--brand-primary); font-weight: 650; }
.history-trip, .note, small, footer { color: var(--text-muted); font-size: 13px; }
.history-trip { display: flex; align-items: center; gap: 8px; margin: -6px 0 4px 28px; padding: 10px 12px; background: var(--bg-canvas); border-radius: 10px; }
.history-trip .el-icon { font-size: 17px; }
.plans { margin-left: 28px; margin-bottom: -6px; }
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
.input-area { border-top: 1px solid var(--divider-color); padding: 14px 22px 18px; display: flex; flex-direction: column; gap: 12px; }
.choices { display: flex; gap: 8px; flex-wrap: wrap; }
.choices button { padding: 6px 10px; border-radius: 16px; font-size: 13px; text-align: left; color: var(--text-secondary); border: 1px solid var(--border-color); background: white; cursor: pointer; }
.choices button:hover, .choices button[aria-pressed=true] { color: var(--brand-primary); border-color: var(--brand-primary-border); background: var(--brand-primary-soft); }
form { display: flex; gap: 10px; border: 1px solid #d4dceb; border-radius: 13px; padding: 8px 8px 8px 14px; box-shadow: var(--shadow-xs); }
form:focus-within { border-color: var(--brand-primary); }
form input { flex: 1; min-width: 0; font: inherit; border: none; outline: none; }
form .el-button { width: 36px; height: 36px; font-size: 20px; }
footer { text-align: center; margin-top: 10px; }
@media (max-width: 940px) {
  .assistant { grid-template-columns: 1fr; height: auto; }
  .thread { height: max(480px, 100dvh - 112px); }
  aside { flex-direction: column-reverse; }
  aside :deep(.map-frame) { min-height: 280px; }
}
@media (max-width: 560px) {
  .talk, .input-area { padding: 12px; }
  .history-trip, .plans, article { margin-left: 0; }
  article { padding: 12px; }
  .journey strong { font-size: 22px; }
  .bottom .el-button { font-size: 14px; padding-inline: 12px; }
}
</style>
