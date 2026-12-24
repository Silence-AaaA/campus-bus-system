<template>
  <div>
    <header class="hero">
      <div class="content-width">
        <h1>今天，去哪儿？</h1>
        <el-icon><Location /></el-icon> 河南科技学院 · 新乡校区
      </div>
    </header>
    <div class="content-width hall">
      <form class="surface finder" @submit.prevent="search()">
        <div class="field">
          <span><i></i>出发站</span>
          <el-select v-model="form.start" filterable clearable placeholder="全部出发站" aria-label="出发站">
            <el-option v-for="name in stations" :key="name" :value="name" />
          </el-select>
        </div>
        <el-button circle aria-label="交换出发站和到达站" @click="swap"><el-icon><Switch /></el-icon></el-button>
        <div class="field dest">
          <span><i></i>到达站</span>
          <el-select v-model="form.end" filterable clearable placeholder="全部到达站" aria-label="到达站">
            <el-option v-for="name in stations" :key="name" :value="name" />
          </el-select>
        </div>
        <div class="field date">
          <span><el-icon><Calendar /></el-icon>发车日期</span>
          <el-date-picker v-model="form.date" type="date" format="YYYY 年 MM 月 DD 日" value-format="YYYY-MM-DD" :clearable="false" aria-label="发车日期" />
        </div>
        <el-button type="primary" native-type="submit" class="search" :loading="loading" :icon="Search">查询班次</el-button>
      </form>

      <div class="workbench">
        <TripMap :title="matches.length ? '校园线路图' : '其他线路'" :trip="activeTrip" :overview-stops="overviewStops" selectable @station="setStation">
          <div class="line-tabs">
            <button v-for="line in routes" :key="line.id" :style="{ '--color': line.routeColor }" :title="line.routeName"
              :aria-pressed="line.id === activeTrip?.routeId" @click="chooseRoute(line)">{{ line.routeCode }}</button>
          </div>
        </TripMap>
        <section class="surface results" v-loading="loading">
          <div class="surface-head">
            <h2>可选班次 <small>{{ trips.length }} 班</small></h2>
            <el-checkbox v-model="onlyAvailable" @change="resetPage">仅看可订</el-checkbox>
            <el-button link :icon="Sort" @click="descending = !descending; resetPage()">{{ descending ? '晚到早' : '早到晚' }}</el-button>
          </div>
          <article v-for="trip in pageTrips" :key="trip.scheduleId" :class="{ active: trip === activeTrip }" @click="selectedId = trip.scheduleId">
            <button class="times" :aria-pressed="trip === activeTrip">
              <strong>{{ stopTime(trip, trip.originOffsetMin) }} <el-icon><Right /></el-icon> {{ stopTime(trip, trip.destOffsetMin) }}</strong>
              <small>{{ trip.routeCode }} · {{ trip.busPlate }} · {{ trip.rideDurationMin }} 分钟</small>
            </button>
            <div class="price">
              <b>{{ Number(trip.price) ? formatMoney(trip.price) : '免费' }}</b>
              <small :class="{ scarce: trip.remainingSeats <= 5 }">余 {{ trip.remainingSeats }} 座</small>
            </div>
            <el-button :type="trip === activeTrip ? 'primary' : 'default'" :disabled="!trip.canBook && !trip.alreadyBooked"
              @click="booking.open(trip)">{{ bookingLabel(trip) }}</el-button>
          </article>
          <el-empty v-if="!loading && !trips.length" :image-size="88" :description="emptyText">
            <el-button v-if="failed" @click="init">重新加载</el-button>
            <template v-else>
              <el-button @click="showAll">查看当日全部班次</el-button>
              <el-button type="primary" plain @click="$router.push('/passenger/assistant')">问出行助手</el-button>
            </template>
          </el-empty>
          <el-pagination v-if="trips.length > pageSize" v-model:current-page="page" :total="trips.length" :page-size="pageSize"
            layout="prev, pager, next" size="small" @current-change="selectedId = null" />
        </section>
      </div>
      <footer>班车始发前 15 分钟停止订票，沿途站点为预计到站时间。</footer>
    </div>
    <BookingDialog ref="booking" @booked="reload" @refresh="reload" />
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { Calendar, Location, Right, Search, Sort, Switch } from '@element-plus/icons-vue'
import { getCommonRoutesApi, getRouteStopsApi } from '@/api/common'
import { getDailySchedules } from '@/api/passenger'
import { bookingLabel, formatMoney, stopMinutes, stopTime, today } from '@/utils/format'
import BookingDialog from '@/components/BookingDialog.vue'
import TripMap from '@/components/TripMap.vue'

const form = reactive({ date: today(), start: '', end: '' })
const query = ref({ ...form })
const loading = ref(true)
const failed = ref(false)
const routes = ref([])
const schedules = ref([])
const booking = ref(null)
const selectedId = ref(null)
const onlyAvailable = ref(false)
const descending = ref(false)
const page = ref(1)
const pageSize = 6
const palette = ['#215ef5', '#7f55df', '#dc7526', '#2875b1']
const overviewStops = computed(() => routes.value.flatMap(route => route.stops))
const stations = computed(() => [...new Set(overviewStops.value.map(stop => stop.stopName))])
let request = 0
let loadedDate

function segment(line, start, end) {
  const stops = line.stops
  const from = start ? stops.findIndex(stop => stop.stopName === start) : 0
  const to = end ? stops.findIndex((stop, index) => index > from && stop.stopName === end) : stops.length - 1
  if ((start || end) && (from < 0 || to <= from || start === end)) return null
  const origin = stops[from]
  const dest = stops[to]
  const originOffsetMin = origin?.arriveOffsetMin ?? 0
  const destOffsetMin = dest?.arriveOffsetMin ?? line.durationMin
  return {
    ...line, routeId: line.id, originStopId: origin?.id, destStopId: dest?.id,
    originStopName: origin?.stopName || line.originCampus, destStopName: dest?.stopName || line.destCampus,
    originOffsetMin, destOffsetMin, rideDurationMin: destOffsetMin - originOffsetMin
  }
}

const matches = computed(() => {
  const { start, end, routeId } = query.value
  const lines = routes.value.filter(line => !routeId || line.id === routeId)
  return lines.map(line => segment(line, start, end)).filter(Boolean)
})
const trips = computed(() => {
  const byRoute = new Map(matches.value.map(line => [line.routeId, line]))
  const results = schedules.value.filter(row => byRoute.has(row.routeId) && (!onlyAvailable.value || row.canBook))
    .map(row => ({ ...byRoute.get(row.routeId), ...row, scheduleId: row.id }))
  results.sort((first, second) => stopMinutes(first, first.originOffsetMin) - stopMinutes(second, second.originOffsetMin) || first.id - second.id)
  return descending.value ? results.reverse() : results
})
const pageTrips = computed(() => trips.value.slice((page.value - 1) * pageSize, page.value * pageSize))
const activeTrip = computed(() => pageTrips.value.find(trip => trip.scheduleId === selectedId.value)
  || pageTrips.value[0] || matches.value[0] || (routes.value[0] && segment(routes.value[0])))
const emptyText = computed(() => {
  if (failed.value) return '班次加载失败'
  if (query.value.start && query.value.start === query.value.end) return '出发站和到达站不能相同'
  if (!matches.value.length) return '没有直达线路，可向出行助手查询换乘'
  return onlyAvailable.value ? '暂无可订班次' : '当日暂无班次'
})

function resetPage() {
  page.value = 1
  selectedId.value = null
}

function search(routeId) {
  query.value = { ...form, routeId }
  resetPage()
  reload(loadedDate === form.date)
}

function swap() {
  const start = form.start
  form.start = form.end
  form.end = start
  search()
}

function showAll() {
  form.start = form.end = ''
  onlyAvailable.value = false
  search()
}

function chooseRoute(line) {
  form.start = line.stops[0]?.stopName || ''
  form.end = line.stops.at(-1)?.stopName || ''
  search(line.id)
}

function setStation(field, stop) {
  const route = routes.value.find(line => line.id === activeTrip.value.routeId)
  const stops = route.stops
  form.start = field === 'start' ? stop.stopName : activeTrip.value.originStopName
  form.end = field === 'end' ? stop.stopName : activeTrip.value.destStopName
  if (!segment(route, form.start, form.end)) {
    if (field === 'start') form.end = stops.at(-1).stopName
    else form.start = stops[0].stopName
  }
  search(route.id)
}

async function reload(background = false) {
  const current = ++request
  const { date } = query.value
  loading.value = background !== true
  failed.value = false
  try {
    const data = await getDailySchedules(date)
    if (current !== request) return
    schedules.value = data
    loadedDate = date
    page.value = Math.min(page.value, Math.ceil(trips.value.length / pageSize) || 1)
  } catch {
    if (current !== request) return
    loadedDate = undefined
    schedules.value = []
    failed.value = true
  } finally {
    if (current === request) loading.value = false
  }
}

async function init() {
  loading.value = true
  try {
    const lines = await getCommonRoutesApi()
    routes.value = await Promise.all(lines.filter(line => line.status !== 0).map(async (line, index) => {
      const data = await getRouteStopsApi(line.id).catch(() => null)
      return { ...line, stops: data?.stops || [], routeColor: palette[index % palette.length] }
    }))
    if (routes.value[0]?.stops.length > 1) chooseRoute(routes.value[0])
    else showAll()
  } catch {
    failed.value = true
    loading.value = false
  }
}

onMounted(init)
</script>

<style scoped>
.hero { height: 154px; color: #3c5a81; background: linear-gradient(105deg,#e6f2ff 35%,#b4d9ff); position: relative; overflow: hidden; }
.hero::before { content: ''; position: absolute; inset: 0 max(0px, calc((100% - 1250px)/2)) 0 auto; width: min(790px, 80%); background: url('@/assets/campus-banner.svg') right center/100% 100% no-repeat; mask-image: linear-gradient(90deg, transparent, black 35%, black 93%, transparent); }
.hero .content-width { position: relative; padding-top: 27px; }
.hero h1 { margin: 0 0 4px; color: #0e244a; font-size: 31px; }
.hall { position: relative; margin-top: -30px; }
.finder { display: grid; grid-template-columns: 1fr auto 1fr 1fr auto; gap: 18px; padding: 19px 25px; align-items: center; box-shadow: 0 7px 25px #2647750a; }
.finder .el-button.is-circle:active { transform: none; }
.field { min-width: 0; }
.field > span { display: flex; align-items: center; gap: 7px; color: var(--text-muted); font-size: 13px; }
.field span > i:not(.el-icon) { width: 10px; height: 10px; border-radius: 50%; border: 3px solid var(--brand-primary); }
.dest span > i { border-color: #ed883d !important; }
.date { border-left: 1px solid var(--border-color); padding-left: 24px; }
.field :deep(.el-select__wrapper), .field :deep(.el-input__wrapper) { padding: 0; box-shadow: none; font-weight: 600; font-size: 16px; }
.field :deep(.el-input) { width: 100%; font-size: 16px; }
.field :deep(.el-input__prefix) { display: none; }
.field :deep(.el-input__inner) { font-weight: 600; }
.finder .search { width: 150px; height: 46px; font-size: 16px; border-radius: 11px; }
.workbench { display: grid; grid-template-columns: 1.22fr 1fr; gap: 20px; margin-top: 22px; --map-height: 313px; }
.line-tabs { display: flex; gap: 5px; overflow-x: auto; margin-left: auto; }
.line-tabs button, .times { border: none; background: none; cursor: pointer; color: inherit; }
.line-tabs button { padding: 6px 8px; border-radius: 7px; font-weight: 600; }
.line-tabs button::before { content: ''; display: inline-block; background: var(--color); width: 9px; height: 9px; border-radius: 50%; margin-right: 5px; }
.line-tabs button[aria-pressed=true] { color: var(--color); background: color-mix(in srgb, var(--color) 9%, white); }
.results { overflow: hidden; }
.results .surface-head { padding-block: 10px; }
.results .el-checkbox { margin: 0 0 0 auto; }
article { padding: 14px 20px; display: grid; align-items: center; gap: 12px; grid-template-columns: 1fr 70px auto; border-bottom: 1px solid var(--divider-color); cursor: pointer; }
article:last-child { border-bottom: 0; }
article:hover { background: var(--bg-hover); }
article.active { background: #f0f5ff; box-shadow: inset 3px 0 var(--brand-primary); }
.times { text-align: left; padding: 0; }
.times strong { display: flex; align-items: center; font: 700 22px/1.4 Arial, sans-serif; gap: 10px; font-variant-numeric: tabular-nums; }
.times i { color: #8796b0; font-size: 16px; }
small { display: block; font-size: 12px; color: var(--text-muted); font-weight: 400; margin-top: 3px; }
.price { font-size: 16px; }
.scarce { color: var(--accent-amber-text); }
.el-pagination { justify-content: center; padding: 12px; }
footer { padding: 18px; color: var(--text-muted); font-size: 13px; text-align: center; }
</style>
