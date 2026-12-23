<template>
  <div class="hall-page">
    <!-- 紧凑顶部：标题 + 三步向导 -->
    <div class="hall-head">
      <div class="head-title-wrap">
        <h2 class="page-title">校内班车路线与选座</h2>
      </div>

      <div class="wizard-steps" aria-label="购票步骤">
        <div
          class="w-step"
          :class="{ active: panelMode === 'routes', done: panelMode === 'times' }"
          @click="backToRoutes"
        >
          <span class="w-num mono-num">{{ panelMode === 'times' ? '✓' : '1' }}</span>
          <span>选路线</span>
        </div>
        <span class="w-line" :class="{ done: panelMode === 'times' }"></span>
        <div class="w-step" :class="{ active: panelMode === 'times' }">
          <span class="w-num mono-num">2</span>
          <span>选时间</span>
        </div>
        <span class="w-line"></span>
        <div class="w-step" :class="{ active: seatDialog.visible }">
          <span class="w-num mono-num">3</span>
          <span>选座位</span>
        </div>
      </div>
    </div>

    <!-- 一句话智能找车（LLM 语义预留 + 本地规则确定性引擎 + 地图联动） -->
    <AiTripAssistant
      ref="aiAssistantRef"
      :route-color-map="routeColorMap"
      @preview-option="handleAiPreviewOption"
      @clear-preview="clearAiPreview"
      @quick-book="handleAiQuickBook"
      @open-seat-dialog="handleAiOpenSeatDialog"
    />

    <!-- 起点 / 终点检索条 -->
    <section class="planner-bar flat-card">
      <div class="planner-field">
        <span class="pf-dot start" aria-hidden="true"></span>
        <span class="pf-label">起点</span>
        <el-select
          v-model="originKeyword"
          filterable
          allow-create
          default-first-option
          clearable
          placeholder="选择或输入出发站（如 西南门）"
          class="pf-select"
          @change="onPlannerChange"
        >
          <el-option
            v-for="name in allStopNames"
            :key="`o-${name}`"
            :label="name"
            :value="name"
          />
        </el-select>
      </div>

      <button type="button" class="swap-btn" title="对调起点与终点" @click="swapOriginDest">
        <el-icon><Switch /></el-icon>
      </button>

      <div class="planner-field">
        <span class="pf-dot end" aria-hidden="true"></span>
        <span class="pf-label">终点</span>
        <el-select
          v-model="destKeyword"
          filterable
          allow-create
          default-first-option
          clearable
          placeholder="选择或输入想去的地方（如 弘德楼）"
          class="pf-select"
          @change="onPlannerChange"
        >
          <el-option
            v-for="name in allStopNames"
            :key="`d-${name}`"
            :label="name"
            :value="name"
          />
        </el-select>
      </div>

      <div class="planner-actions">
        <el-button v-if="hasSearchFilter" @click="clearPlanner">清空条件</el-button>
        <el-button
          v-if="panelMode === 'routes'"
          type="primary"
          plain
          @click="showAllSchedules"
        >
          全部班次
        </el-button>
        <el-button
          v-else
          plain
          @click="backToRoutes"
        >
          返回选线
        </el-button>
      </div>
    </section>

    <!-- 仅在按起终点筛选时显示匹配结果条，平时留给地图更大视野 -->
    <div v-if="hasSearchFilter" class="match-hint-row">
      <span v-if="matchedCount > 0" class="match-pill success">
        已匹配 <strong>{{ matchedCount }}</strong> 条直达路线
        <span v-if="originKeyword && destKeyword">（{{ originKeyword }} → {{ destKeyword }}）</span>
      </span>
      <span v-else class="match-pill warning">
        暂未找到「{{ originKeyword || '任意起点' }} → {{ destKeyword || '任意终点' }}」的直达路线
      </span>
    </div>

    <!-- 一屏双栏主舞台：左高清街道大地图常驻不动，右面板原地切换「选线 ⇄ 选时间」 -->
    <section class="stage-grid">
      <div class="map-stage">
        <div ref="overviewMapEl" class="overview-map-canvas"></div>

        <div v-if="routesLoading" class="map-mask">正在加载河南科技学院校内路线…</div>

        <div v-if="tileFailed" class="map-tile-warn">
          高德地图瓦片暂不可用，请直接使用右侧列表选线与订票
        </div>

        <!-- 悬浮式线路色标图例（点击直接切线看时间） -->
        <div v-if="routeDetails.length > 0" class="map-route-legend">
          <button
            v-for="r in routeDetails"
            :key="`lg-${r.id}`"
            type="button"
            class="legend-route-btn"
            :class="{
              active: activeFocusRouteId === r.id,
              dimmed: isRouteDimmed(r.id)
            }"
            @click="selectRoute(r.id)"
          >
            <i
              class="legend-swatch"
              :style="{
                backgroundColor: r.color,
                borderStyle: r.isDashed ? 'dashed' : 'solid'
              }"
            ></i>
            <span class="mono-num">{{ r.routeCode }}</span>
          </button>
        </div>

        <div class="map-top-controls">
          <button
            type="button"
            class="map-reset-view"
            title="复位到全部路线视野"
            @click="resetMapFit"
          >
            <el-icon><Aim /></el-icon>
            <span>全局视角</span>
          </button>
        </div>
      </div>

      <!-- 右侧常驻独立面板：原地切换「选线 ⇄ 选时间」 -->
      <aside class="side-panel">
        <transition name="panel-slide" mode="out-in">
          <!-- 状态 1：选择路线 -->
          <div v-if="panelMode === 'routes'" key="routes" class="panel-inner">
            <div class="rp-head">
              <strong>校内全部路线</strong>
              <span class="rp-count mono-num">
                {{ hasSearchFilter ? `匹配 ${matchedCount} / ${routeDetails.length}` : `${routeDetails.length} 条在运` }}
              </span>
            </div>

            <div v-if="!routesLoading && routeDetails.length === 0" class="panel-empty">
              <el-empty description="暂无已启用线路" :image-size="68" />
            </div>

            <div v-else class="panel-scroll">
              <article
                v-for="r in sortedRouteDetails"
                :key="r.id"
                class="route-card"
                :class="{
                  matched: hasSearchFilter && r.matchInfo.matched,
                  dimmed: hasSearchFilter && !r.matchInfo.matched
                }"
                @mouseenter="hoveredRouteId = r.id"
                @mouseleave="hoveredRouteId = null"
                @click="selectRoute(r.id)"
              >
                <span class="rc-color-bar" :style="{ backgroundColor: r.color }"></span>
                <div class="rc-top">
                  <span class="route-code-pill" :style="{ backgroundColor: r.color }">{{ r.routeCode }}</span>
                  <strong class="rc-name">{{ r.routeName }}</strong>
                  <span v-if="hasSearchFilter && r.matchInfo.matched" class="flat-badge amber no-dot rc-tag">匹配</span>
                </div>

                <div class="rc-meta mono-num">
                  <span>{{ Number(r.basePrice) === 0 ? '免费接驳' : `参考 ${formatMoney(r.basePrice)}` }}</span>
                  <span class="rc-sep">·</span>
                  <span>约 {{ r.durationMin }} 分钟</span>
                  <span class="rc-sep">·</span>
                  <span>{{ r.stops.length }} 站</span>
                </div>

                <div class="rc-stops">
                  <template v-for="(s, idx) in r.stops" :key="s.id">
                    <span
                      class="rc-stop-chip"
                      :class="{
                        'is-origin': r.matchInfo.originStopId === s.id,
                        'is-dest': r.matchInfo.destStopId === s.id
                      }"
                    >
                      {{ s.stopName }}
                    </span>
                    <span v-if="idx < r.stops.length - 1" class="rc-arrow">→</span>
                  </template>
                </div>

                <div class="rc-footer">
                  <span v-if="hasSearchFilter && r.matchInfo.matched && r.matchInfo.etaDiff != null" class="rc-eta mono-num">
                    预计 {{ r.matchInfo.etaDiff }} 分钟
                  </span>
                  <span v-else class="rc-tip"></span>
                  <span class="rc-go" :style="{ color: r.color }">查看时刻 →</span>
                </div>
              </article>
            </div>

            <div class="panel-foot-bar">
              <button type="button" class="foot-link-btn" @click="showAllSchedules">
                <span>查看全部班次</span>
                <span>→</span>
              </button>
            </div>
          </div>

          <!-- 状态 2：原地选择出发时间与班次 -->
          <div v-else key="times" class="panel-inner">
            <div class="tp-head">
              <button type="button" class="back-btn" @click="backToRoutes">
                <el-icon><ArrowLeft /></el-icon>
                <span>换线</span>
              </button>

              <div v-if="selectedRoute" class="tp-route-info">
                <span class="route-code-pill" :style="{ backgroundColor: selectedRoute.color }">
                  {{ selectedRoute.routeCode }}
                </span>
                <div class="tp-route-copy">
                  <strong>{{ selectedRoute.originCampus }} → {{ selectedRoute.destCampus }}</strong>
                  <small class="mono-num">{{ selectedRoute.durationMin }} 分钟 · {{ selectedRoute.stops.length }} 站</small>
                </div>
              </div>
              <div v-else class="tp-route-info">
                <div class="tp-route-copy">
                  <strong>全部在售班次</strong>
                  <small class="mono-num">共 {{ total }} 班次</small>
                </div>
              </div>
            </div>

            <!-- 紧凑日期与筛选区 -->
            <div class="tp-filters">
              <div class="tp-dates" role="group" aria-label="快捷日期">
                <button
                  type="button"
                  class="date-chip"
                  :class="{ active: !query.departDate }"
                  @click="selectQuickDate('')"
                >
                  全部
                </button>
                <button
                  v-for="item in quickDates"
                  :key="item.value"
                  type="button"
                  class="date-chip"
                  :class="{ active: query.departDate === item.value }"
                  @click="selectQuickDate(item.value)"
                >
                  <span>{{ item.label }}</span>
                  <small class="mono-num">{{ item.short }}</small>
                </button>
              </div>

              <div class="tp-filter-row">
                <el-date-picker
                  v-model="query.departDate"
                  type="date"
                  value-format="YYYY-MM-DD"
                  placeholder="自选日期"
                  size="small"
                  clearable
                  style="width: 138px;"
                  @change="handleSearch"
                />
                <el-checkbox v-model="query.onlyAvailable" size="small" @change="handleSearch">
                  仅看有票
                </el-checkbox>
                <el-button link type="primary" size="small" style="margin-left: auto;" @click="handleSearch">
                  刷新
                </el-button>
              </div>
            </div>

            <!-- 班次时刻卡片滚动区 -->
            <div v-loading="loading" class="panel-scroll">
              <div v-if="!loading && rows.length === 0" class="panel-empty">
                <el-empty description="当前条件下暂无可选班次" :image-size="64">
                  <el-button type="primary" plain size="small" @click="handleResetFilters">
                    查看全部日期
                  </el-button>
                </el-empty>
              </div>

              <article
                v-for="(row, idx) in rows"
                :key="row.id"
                class="slot-card"
                :class="ticketCardClass(row)"
                :style="{ animationDelay: `${Math.min(idx * 30, 240)}ms` }"
              >
                <div class="sc-top">
                  <div class="sc-time-wrap">
                    <span class="sc-time mono-num">{{ formatTime(row.departTime) }}</span>
                    <div class="sc-date-col">
                      <span class="sc-date mono-num">{{ row.departDate }}</span>
                      <span v-if="isCrossNight(row)" class="sc-night">跨午夜</span>
                    </div>
                  </div>

                  <div class="sc-right-top">
                    <span v-if="Number(row.price) === 0" class="sc-free">免费</span>
                    <span v-else class="sc-price mono-num">{{ formatMoney(row.price) }}</span>

                    <span v-if="row.alreadyBooked" class="flat-badge info no-dot">已购</span>
                    <span v-else-if="row.isCutoff" class="flat-badge neutral no-dot">已截止</span>
                    <span v-else-if="row.remainingSeats === 0" class="flat-badge danger no-dot">售罄</span>
                    <span v-else-if="row.remainingSeats <= 5" class="flat-badge amber no-dot">紧张</span>
                    <span v-else-if="row.canBook" class="flat-badge success no-dot">可订</span>
                    <span v-else class="flat-badge neutral no-dot">不可订</span>
                  </div>
                </div>

                <!-- 全部班次态下补充线路名 -->
                <div v-if="!selectedRoute" class="sc-route-tag">
                  <span class="route-code-pill" :style="{ backgroundColor: routeColorOf(row.routeId) }">
                    {{ row.routeCode }}
                  </span>
                  <span class="sc-route-name">{{ row.routeName }}</span>
                </div>

                <div class="sc-mid">
                  <span class="sc-plate mono-num">{{ row.busPlate }}</span>
                  <div class="sc-meter">
                    <span class="sc-meter-txt mono-num" :class="seatCountClass(row)">
                      余 {{ row.remainingSeats }} / {{ row.totalSeats }}
                    </span>
                    <div class="mini-progress" style="width: 68px;">
                      <div
                        class="mini-progress-bar"
                        :class="seatBarClass(row)"
                        :style="{ width: `${seatPercent(row)}%` }"
                      ></div>
                    </div>
                  </div>
                </div>

                <div class="sc-actions">
                  <el-button link type="primary" size="small" @click="openRouteMap(row)">
                    <el-icon><MapLocation /></el-icon>
                    <span>到站时刻</span>
                  </el-button>
                  <el-button
                    type="primary"
                    size="small"
                    :disabled="!row.canBook"
                    @click="openSeatDialog(row)"
                  >
                    {{ row.alreadyBooked ? '已购该班次' : row.isCutoff ? '已过截止' : row.remainingSeats === 0 ? '已售罄' : '选座订票' }}
                  </el-button>
                </div>
              </article>
            </div>

            <!-- 底部轻量翻页（仅总条数 > pageSize 时出现） -->
            <div v-if="total > query.pageSize" class="panel-foot-bar pager">
              <el-pagination
                v-model:current-page="query.pageNum"
                :page-size="query.pageSize"
                :total="total"
                small
                layout="total, prev, pager, next"
                @current-change="loadSchedules"
              />
            </div>
            <div v-else class="panel-foot-bar tip">
              <span>发车前 15 分钟截止订票 · 同班次限购 1 座</span>
            </div>
          </div>
        </transition>
      </aside>
    </section>

    <!-- 线路地图与预计到站时刻弹窗 -->
    <RouteMapModal
      v-model:visible="mapState.visible"
      :route-id="mapState.routeId"
      :depart-date="mapState.departDate"
      :depart-time="mapState.departTime"
    />

    <!-- 2+2 选座订票弹窗（严格脱敏） -->
    <el-dialog
      v-model="seatDialog.visible"
      title="选座订票"
      width="560px"
      destroy-on-close
    >
      <div v-if="seatDialog.schedule" class="booking-summary">
        <div class="bs-left">
          <div class="bs-route">
            <span class="route-code-pill" :style="{ backgroundColor: routeColorOf(seatDialog.schedule.routeId) }">
              {{ seatDialog.schedule.routeCode }}
            </span>
            <strong>{{ seatDialog.schedule.originCampus }} → {{ seatDialog.schedule.destCampus }}</strong>
          </div>
          <div class="mono-num bs-meta">
            {{ seatDialog.schedule.departDate }} {{ formatTime(seatDialog.schedule.departTime) }}
            · {{ seatDialog.schedule.busPlate }}
          </div>
        </div>
        <div class="bs-price mono-num">
          {{ Number(seatDialog.schedule.price) === 0 ? '免费' : formatMoney(seatDialog.schedule.price) }}
        </div>
      </div>

      <div v-if="seatDialog.loading" class="state-loading-box">正在加载实时座位状态…</div>
      <SeatGrid
        v-else
        v-model="seatDialog.selectedSeatId"
        :seats="seatDialog.seats"
        mode="passenger"
      />

      <div v-if="selectedSeatObj" class="selected-banner">
        <span>已选座位</span>
        <strong class="mono-num sel-seat">{{ selectedSeatObj.seatNo }}</strong>
        <span class="sel-divider">·</span>
        <span>成交票价</span>
        <strong class="mono-num sel-price">{{ formatMoney(seatDialog.schedule?.price) }}</strong>
      </div>

      <template #footer>
        <el-button @click="seatDialog.visible = false">取消</el-button>
        <el-button
          type="primary"
          :disabled="!seatDialog.selectedSeatId"
          :loading="seatDialog.submitting"
          @click="confirmBook"
        >
          确认订票
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import L from 'leaflet'
import { ElMessageBox } from 'element-plus'
import { Aim, ArrowLeft, MapLocation, Switch } from '@element-plus/icons-vue'
import { getCommonRoutesApi, getRouteStopsApi } from '@/api/common'
import { createOrderApi, getPassengerSchedulesApi, getPassengerSeatsApi } from '@/api/passenger'
import { formatMoney, formatTime } from '@/utils/format'
import { attachCampusLandmarks, createAmapStreetLayer, HIST_CAMPUS_CENTER, resolveRoutePolyline } from '@/utils/mapTiles'
import RouteMapModal from '@/components/RouteMapModal.vue'
import SeatGrid from '@/components/SeatGrid.vue'
import AiTripAssistant from '@/components/AiTripAssistant.vue'

// 线路专属配色板（主绿、琥珀橙、湖青、靛青）
const ROUTE_PALETTE = ['#134E4A', '#E85D04', '#0E7490', '#4F46E5', '#15803D', '#B45309']

const router = useRouter()
const routesLoading = ref(false)
const rawRoutes = ref([])
const routeStopsMap = ref(new Map())
const tileFailed = ref(false)
const overviewMapEl = ref(null)

const originKeyword = ref('')
const destKeyword = ref('')
const selectedRouteId = ref(null)
const hoveredRouteId = ref(null)
const aiAssistantRef = ref(null)
const aiPreviewOption = ref(null)
// 右侧面板状态：'routes'（选线） | 'times'（原地选时间）
const panelMode = ref('routes')

const loading = ref(false)
const rows = ref([])
const total = ref(0)

const query = reactive({
  departDate: '',
  onlyAvailable: false,
  pageNum: 1,
  pageSize: 10
})

const mapState = reactive({
  visible: false,
  routeId: null,
  departDate: '',
  departTime: ''
})

const seatDialog = reactive({
  visible: false,
  loading: false,
  submitting: false,
  schedule: null,
  seats: [],
  selectedSeatId: null
})

let overviewMap = null
let routeLayerGroup = null
let tileErrCount = 0

function escapeHtml(text) {
  return String(text ?? '')
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#39;')
}

const hasSearchFilter = computed(() =>
  Boolean((originKeyword.value || '').trim() || (destKeyword.value || '').trim())
)

const allStopNames = computed(() => {
  const seen = new Set()
  for (const r of rawRoutes.value) {
    const stops = routeStopsMap.value.get(r.id) || []
    for (const s of stops) {
      if (s.stopName) seen.add(s.stopName)
    }
  }
  return Array.from(seen)
})

function matchRoute(stops, rawOrigin, rawDest) {
  const o = (rawOrigin || '').trim().toLowerCase()
  const d = (rawDest || '').trim().toLowerCase()
  if (!o && !d) {
    return { matched: true, originStopId: null, destStopId: null, etaDiff: null }
  }
  const hitOrigin = (s) => (s.stopName || '').toLowerCase().includes(o)
  const hitDest = (s) => (s.stopName || '').toLowerCase().includes(d)

  if (o && d) {
    for (const s1 of stops) {
      if (!hitOrigin(s1)) continue
      for (const s2 of stops) {
        if (hitDest(s2) && s2.stopOrder > s1.stopOrder) {
          return {
            matched: true,
            originStopId: s1.id,
            destStopId: s2.id,
            etaDiff: Math.max(0, Number(s2.arriveOffsetMin || 0) - Number(s1.arriveOffsetMin || 0))
          }
        }
      }
    }
    return { matched: false, originStopId: null, destStopId: null, etaDiff: null }
  }

  if (o) {
    const found = stops.find((s) => hitOrigin(s))
    return { matched: Boolean(found), originStopId: found?.id || null, destStopId: null, etaDiff: null }
  }

  const found = stops.find((s) => hitDest(s))
  return { matched: Boolean(found), originStopId: null, destStopId: found?.id || null, etaDiff: null }
}

const routeDetails = computed(() =>
  rawRoutes.value.map((r, idx) => {
    const stops = routeStopsMap.value.get(r.id) || []
    return {
      ...r,
      color: ROUTE_PALETTE[idx % ROUTE_PALETTE.length],
      isDashed: idx % 2 === 1,
      stops,
      matchInfo: matchRoute(stops, originKeyword.value, destKeyword.value)
    }
  })
)

const matchedCount = computed(() =>
  routeDetails.value.filter((r) => r.matchInfo.matched).length
)

const sortedRouteDetails = computed(() => {
  if (!hasSearchFilter.value) return routeDetails.value
  return [...routeDetails.value].sort((a, b) => Number(b.matchInfo.matched) - Number(a.matchInfo.matched))
})

const selectedRoute = computed(() =>
  routeDetails.value.find((r) => r.id === selectedRouteId.value) || null
)

const activeFocusRouteId = computed(() => hoveredRouteId.value ?? selectedRouteId.value)

const routeColorMap = computed(() => {
  const map = {}
  for (const r of routeDetails.value) {
    map[r.id] = r.color
  }
  return map
})

const aiPreviewRouteIds = computed(() => {
  const opt = aiPreviewOption.value
  if (!opt?.legs?.length) return new Set()
  return new Set(opt.legs.map((l) => l.routeId))
})

const aiStopRoleMap = computed(() => {
  const roleMap = new Map()
  const opt = aiPreviewOption.value
  if (!opt?.legs?.length) return roleMap
  const legs = opt.legs
  if (legs.length === 1) {
    roleMap.set(legs[0].originStopId, 'origin')
    roleMap.set(legs[0].destStopId, 'dest')
  } else {
    roleMap.set(legs[0].originStopId, 'origin')
    roleMap.set(legs[0].destStopId, 'transfer')
    roleMap.set(legs[1].originStopId, 'transfer')
    roleMap.set(legs[1].destStopId, 'dest')
  }
  return roleMap
})

const quickDates = computed(() => {
  const pad = (n) => String(n).padStart(2, '0')
  const labels = ['今天', '明天', '后天']
  return labels.map((label, offset) => {
    const d = new Date()
    d.setDate(d.getDate() + offset)
    const value = `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
    return { label, value, short: `${pad(d.getMonth() + 1)}-${pad(d.getDate())}` }
  })
})

const selectedSeatObj = computed(() =>
  seatDialog.seats.find((s) => s.id === seatDialog.selectedSeatId) || null
)

function routeColorOf(routeId) {
  return routeDetails.value.find((r) => r.id === routeId)?.color || '#134E4A'
}

function isRouteDimmed(routeId) {
  if (aiPreviewRouteIds.value.size > 0 && !hoveredRouteId.value) {
    return !aiPreviewRouteIds.value.has(routeId)
  }
  const focus = activeFocusRouteId.value
  if (focus) return focus !== routeId
  if (hasSearchFilter.value) {
    const target = routeDetails.value.find((r) => r.id === routeId)
    return Boolean(target && !target.matchInfo.matched)
  }
  return false
}

function initOverviewMap() {
  if (overviewMap || !overviewMapEl.value) return
  overviewMap = L.map(overviewMapEl.value, {
    center: HIST_CAMPUS_CENTER,
    zoom: 16,
    maxZoom: 19,
    minZoom: 11,
    zoomControl: true
  })

  createAmapStreetLayer(() => {
    tileErrCount += 1
    if (tileErrCount >= 2) tileFailed.value = true
  }).addTo(overviewMap)

  attachCampusLandmarks(overviewMap)
  routeLayerGroup = L.layerGroup().addTo(overviewMap)
}

function renderOverviewRoutes(fitMode = 'none') {
  if (!overviewMap || !routeLayerGroup) return
  routeLayerGroup.clearLayers()

  const focusId = activeFocusRouteId.value
  const focusBoundsPts = []
  const allBoundsPts = []
  const labeledStops = new Set()

  const ordered = [...routeDetails.value].sort((a, b) => {
    const score = (r) => {
      if (r.id === focusId) return 4
      if (aiPreviewRouteIds.value.has(r.id)) return 3
      if (hasSearchFilter.value && r.matchInfo.matched) return 2
      return 1
    }
    return score(a) - score(b)
  })

  // 标签按优先级确定归属，确保高亮/匹配线路优先显示
  const labelPriority = [...ordered].reverse()
  const labelOwner = new Map()
  for (const r of labelPriority) {
    if (isRouteDimmed(r.id)) continue
    for (const s of r.stops) {
      if (s.stopName && !labelOwner.has(s.stopName)) {
        labelOwner.set(s.stopName, r.id)
      }
    }
  }

  for (const r of ordered) {
    const pts = []
    for (const s of r.stops) {
      const lat = Number(s.latitude)
      const lng = Number(s.longitude)
      if (!Number.isNaN(lat) && !Number.isNaN(lng)) {
        pts.push({ pt: [lat, lng], stop: s })
        allBoundsPts.push([lat, lng])
      }
    }
    if (pts.length === 0) continue

    const latLngs = pts.map((p) => p.pt)
    const roadPath = resolveRoutePolyline(r.routeCode, latLngs)
    const isAiHit = aiPreviewRouteIds.value.has(r.id)
    const isFocused = r.id === focusId || isAiHit
    const isMatched = hasSearchFilter.value && r.matchInfo.matched
    const dimmed = isRouteDimmed(r.id)

    if (isFocused || (hasSearchFilter.value && isMatched && !focusId)) {
      focusBoundsPts.push(...roadPath)
    }

    if (roadPath.length >= 2) {
      if (!dimmed) {
        L.polyline(roadPath, {
          color: '#FFFFFF',
          weight: isFocused ? 10 : 7,
          opacity: isFocused ? 0.96 : 0.85,
          lineJoin: 'round',
          lineCap: 'round',
          interactive: false
        }).addTo(routeLayerGroup)
      }

      const mainLine = L.polyline(roadPath, {
        color: r.color,
        weight: isFocused ? 6 : isMatched && hasSearchFilter.value ? 5 : 4,
        opacity: dimmed ? 0.22 : isFocused ? 1 : 0.92,
        dashArray: !isFocused && r.isDashed ? '9 7' : null,
        lineJoin: 'round',
        lineCap: 'round'
      }).addTo(routeLayerGroup)

      mainLine.bindTooltip(
        `${escapeHtml(r.routeCode)} · ${escapeHtml(r.routeName)}（点击查看时间）`,
        { sticky: true }
      )
      mainLine.on('click', () => selectRoute(r.id))
      mainLine.on('mouseover', () => { hoveredRouteId.value = r.id })
      mainLine.on('mouseout', () => { if (hoveredRouteId.value === r.id) hoveredRouteId.value = null })
    }

    for (const item of pts) {
      const s = item.stop
      const aiRole = aiStopRoleMap.value.get(s.id)
      const isOriginPin = aiRole === 'origin' || (!aiPreviewOption.value && r.matchInfo.originStopId === s.id)
      const isTransferPin = aiRole === 'transfer'
      const isDestPin = aiRole === 'dest' || (!aiPreviewOption.value && r.matchInfo.destStopId === s.id)

      if (dimmed && !isOriginPin && !isDestPin && !isTransferPin) continue

      const typeCls = s.stopType === 'START' ? 'start' : s.stopType === 'END' ? 'end' : 'waypoint'
      let iconHtml = ''
      let size = 22
      if (isOriginPin || isDestPin || isTransferPin) {
        size = 28
        const pinCls = isOriginPin ? 'start' : isTransferPin ? 'waypoint' : 'end'
        const labelChar = isOriginPin ? '起' : isTransferPin ? '换' : '终'
        iconHtml = `<div class="stop-div-icon ${pinCls} match-pin">${labelChar}</div>`
      } else if (isFocused || (hasSearchFilter.value && isMatched)) {
        size = 26
        iconHtml = `<div class="stop-div-icon ${typeCls}">${s.stopOrder}</div>`
      } else {
        size = 13
        iconHtml = `<div style="width:13px;height:13px;border-radius:50%;background:${r.color};border:2.5px solid #fff;box-shadow:0 1px 5px rgba(17,34,31,.32);"></div>`
      }

      const icon = L.divIcon({
        className: '',
        html: iconHtml,
        iconSize: [size, size],
        iconAnchor: [size / 2, size / 2]
      })
      const marker = L.marker(item.pt, { icon }).addTo(routeLayerGroup)

      const labelKey = s.stopName || `${s.latitude},${s.longitude}`
      if (labelOwner.get(labelKey) === r.id && !labeledStops.has(labelKey)) {
        labeledStops.add(labelKey)
        const dir = s.stopName?.includes('西南门')
          ? 'bottom'
          : s.stopName?.includes('校医院')
            ? 'top'
            : s.stopName?.includes('明德苑')
              ? 'left'
              : 'top'
        const lblCls = isOriginPin
          ? 'stop-name-tooltip origin-lbl'
          : isDestPin
            ? 'stop-name-tooltip dest-lbl'
            : 'stop-name-tooltip'
        marker.bindTooltip(escapeHtml(s.stopName), {
          permanent: true,
          direction: dir,
          offset: dir === 'bottom' ? [0, 8] : dir === 'left' ? [-10, 0] : [0, -8],
          className: lblCls
        })
      }

      const tipDesc = s.boardingTip
        ? `<div style="margin-top:3px;color:#3D524E;font-size:12px;">${escapeHtml(s.boardingTip)}</div>`
        : ''
      marker.bindPopup(
        `<strong style="color:#11221F;">${escapeHtml(s.stopName)}</strong>` +
        `<div style="margin-top:2px;color:${r.color};font-size:12px;font-weight:600;">${escapeHtml(r.routeCode)} · ${escapeHtml(r.routeName)}（+${s.arriveOffsetMin}m）</div>` +
        tipDesc
      )
      marker.on('click', () => {
        if (selectedRouteId.value !== r.id || panelMode.value !== 'times') {
          selectRoute(r.id)
        }
      })
    }
  }

  if (fitMode === 'focus' && focusBoundsPts.length >= 2) {
    overviewMap.fitBounds(L.latLngBounds(focusBoundsPts), { padding: [52, 52], maxZoom: 17 })
  } else if (fitMode === 'all' && allBoundsPts.length >= 2) {
    overviewMap.fitBounds(L.latLngBounds(allBoundsPts), { padding: [46, 46], maxZoom: 17 })
  }
}

function resetMapFit() {
  hoveredRouteId.value = null
  aiPreviewOption.value = null
  renderOverviewRoutes('all')
}

function handleAiPreviewOption(opt) {
  hoveredRouteId.value = null
  aiPreviewOption.value = opt
  renderOverviewRoutes('focus')
}

function clearAiPreview() {
  if (!aiPreviewOption.value) return
  aiPreviewOption.value = null
  renderOverviewRoutes(selectedRouteId.value ? 'focus' : 'all')
}

function onPlannerChange() {
  aiPreviewOption.value = null
  // 变更起点/终点条件时，若正在看某条线但不匹配了就原地切回路线筛选列表
  if (hasSearchFilter.value) {
    if (selectedRouteId.value) {
      const stillValid = routeDetails.value.find((r) => r.id === selectedRouteId.value)?.matchInfo.matched
      if (!stillValid) {
        selectedRouteId.value = null
        panelMode.value = 'routes'
      }
    } else if (panelMode.value === 'times') {
      panelMode.value = 'routes'
    }
  }
  renderOverviewRoutes(hasSearchFilter.value ? 'focus' : 'all')
}

function swapOriginDest() {
  const tmp = originKeyword.value
  originKeyword.value = destKeyword.value
  destKeyword.value = tmp
  onPlannerChange()
}

function clearPlanner() {
  originKeyword.value = ''
  destKeyword.value = ''
  renderOverviewRoutes(selectedRouteId.value ? 'focus' : 'all')
}

// 关键改进：点击路线后页面完全不滚动，仅右侧面板原地切至发车时间表
async function selectRoute(routeId) {
  hoveredRouteId.value = null
  aiPreviewOption.value = null
  selectedRouteId.value = routeId
  panelMode.value = 'times'
  query.pageNum = 1
  renderOverviewRoutes('focus')
  await loadSchedules()
}

async function showAllSchedules() {
  hoveredRouteId.value = null
  aiPreviewOption.value = null
  selectedRouteId.value = null
  panelMode.value = 'times'
  query.pageNum = 1
  renderOverviewRoutes('all')
  await loadSchedules()
}

function backToRoutes() {
  hoveredRouteId.value = null
  aiPreviewOption.value = null
  selectedRouteId.value = null
  panelMode.value = 'routes'
  renderOverviewRoutes('all')
}

watch(hoveredRouteId, () => {
  renderOverviewRoutes('none')
})

function ticketCardClass(row) {
  if (row.alreadyBooked) return 'state-booked'
  if (!row.canBook) return 'state-disabled'
  if (row.remainingSeats <= 5) return 'state-urgent'
  return 'state-open'
}

function isCrossNight(row) {
  if (!row.departTime || !row.durationMin) return false
  const [hh, mm] = String(row.departTime).slice(0, 5).split(':').map(Number)
  if (Number.isNaN(hh) || Number.isNaN(mm)) return false
  return hh * 60 + mm + Number(row.durationMin) >= 1440
}

function seatPercent(row) {
  if (!row.totalSeats) return 0
  return Math.max(0, Math.min(100, Math.round((row.remainingSeats / row.totalSeats) * 100)))
}

function seatBarClass(row) {
  if (row.remainingSeats === 0) return 'danger'
  if (row.remainingSeats <= 5) return 'amber'
  return 'success'
}

function seatCountClass(row) {
  if (row.remainingSeats === 0) return 'sold-out'
  if (row.remainingSeats <= 5) return 'low-stock'
  return ''
}

function selectQuickDate(val) {
  query.departDate = val
  query.pageNum = 1
  loadSchedules()
}

async function loadAllRoutesAndStops() {
  routesLoading.value = true
  try {
    const routes = await getCommonRoutesApi()
    const enabled = (routes || []).filter((r) => r.status === 1 || r.status == null)
    rawRoutes.value = enabled
    const details = await Promise.all(
      enabled.map(async (r) => {
        try {
          const data = await getRouteStopsApi(r.id)
          return [r.id, Array.isArray(data?.stops) ? data.stops : []]
        } catch {
          return [r.id, []]
        }
      })
    )
    routeStopsMap.value = new Map(details)
  } finally {
    routesLoading.value = false
  }
}

async function loadSchedules() {
  loading.value = true
  try {
    const res = await getPassengerSchedulesApi({
      routeId: selectedRouteId.value || undefined,
      departDate: query.departDate || undefined,
      onlyAvailable: query.onlyAvailable || undefined,
      pageNum: query.pageNum,
      pageSize: query.pageSize
    })
    rows.value = res.list || []
    total.value = res.total || 0
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  query.pageNum = 1
  loadSchedules()
}

function handleResetFilters() {
  query.departDate = ''
  query.onlyAvailable = false
  query.pageNum = 1
  loadSchedules()
}

function openRouteMap(row) {
  mapState.routeId = row.routeId
  mapState.departDate = row.departDate
  mapState.departTime = row.departTime
  mapState.visible = true
}

async function openSeatDialog(row, preselectSeatId = null) {
  seatDialog.schedule = row
  seatDialog.selectedSeatId = null
  seatDialog.seats = []
  seatDialog.visible = true
  seatDialog.loading = true
  try {
    const seats = await getPassengerSeatsApi(row.id)
    seatDialog.seats = seats
    if (preselectSeatId) {
      const target = (seats || []).find((s) => s.id === preselectSeatId && s.seatStatus === 'AVAILABLE')
      if (target) {
        seatDialog.selectedSeatId = target.id
      }
    }
  } finally {
    seatDialog.loading = false
  }
}

function legToScheduleRow(leg) {
  return {
    id: leg.scheduleId,
    routeId: leg.routeId,
    routeCode: leg.routeCode,
    routeName: leg.routeName,
    originCampus: leg.originCampus || leg.originStopName,
    destCampus: leg.destCampus || leg.destStopName,
    durationMin: leg.routeDurationMin || leg.rideDurationMin,
    busPlate: leg.busPlate,
    departDate: leg.departDate,
    departTime: leg.departTime,
    price: leg.price,
    totalSeats: leg.totalSeats,
    remainingSeats: leg.remainingSeats,
    canBook: leg.canBook
  }
}

function handleAiOpenSeatDialog({ leg, preselectSeatId }) {
  openSeatDialog(legToScheduleRow(leg), preselectSeatId)
}

async function handleAiQuickBook({ leg, seat }) {
  const departTimeText = String(leg.boardDateTime || '').slice(11, 16) || formatTime(leg.departTime)
  const priceText = Number(leg.price) === 0 ? '免费' : formatMoney(leg.price)
  try {
    await ElMessageBox.confirm(
      `确认预订 ${leg.routeCode}（${leg.originStopName} → ${leg.destStopName}），${leg.departDate} ${departTimeText}，车牌 ${leg.busPlate}，座位 ${seat.seatNo}，票价 ${priceText}？`,
      '确认智能选座订票',
      {
        confirmButtonText: '确认订票',
        cancelButtonText: '再看看',
        type: 'info'
      }
    )
  } catch {
    return
  }

  try {
    const order = await createOrderApi({
      scheduleId: leg.scheduleId,
      seatId: seat.id
    })
    await Promise.all([
      panelMode.value === 'times' ? loadSchedules() : Promise.resolve(),
      aiAssistantRef.value?.refreshLastQuery?.()
    ])
    ElMessageBox.confirm(
      `订票成功！订单号：${order.orderNo}，座位：${order.seatNo}，成交票价：${formatMoney(order.amount)}。是否立即查看电子乘车凭证？`,
      '订票成功',
      {
        confirmButtonText: '查看我的凭证',
        cancelButtonText: '留在大厅',
        type: 'success'
      }
    )
      .then(() => {
        router.push('/passenger/orders')
      })
      .catch(() => {})
  } catch {
    await Promise.all([
      panelMode.value === 'times' ? loadSchedules() : Promise.resolve(),
      aiAssistantRef.value?.refreshLastQuery?.()
    ])
    await openSeatDialog(legToScheduleRow(leg), null)
  }
}

async function confirmBook() {
  if (!seatDialog.schedule || !seatDialog.selectedSeatId) return
  seatDialog.submitting = true
  try {
    const order = await createOrderApi({
      scheduleId: seatDialog.schedule.id,
      seatId: seatDialog.selectedSeatId
    })
    seatDialog.visible = false
    await Promise.all([
      panelMode.value === 'times' ? loadSchedules() : Promise.resolve(),
      aiAssistantRef.value?.refreshLastQuery?.()
    ])
    ElMessageBox.confirm(
      `订票成功！订单号：${order.orderNo}，座位：${order.seatNo}，成交票价：${formatMoney(order.amount)}。是否立即查看电子乘车凭证？`,
      '订票成功',
      {
        confirmButtonText: '查看我的凭证',
        cancelButtonText: '留在大厅',
        type: 'success'
      }
    )
      .then(() => {
        router.push('/passenger/orders')
      })
      .catch(() => {})
  } catch {
    try {
      seatDialog.selectedSeatId = null
      seatDialog.seats = await getPassengerSeatsApi(seatDialog.schedule.id)
    } catch {
      // ignore
    }
    await loadSchedules()
  } finally {
    seatDialog.submitting = false
  }
}

onMounted(async () => {
  await nextTick()
  initOverviewMap()
  await loadAllRoutesAndStops()
  renderOverviewRoutes('all')
  setTimeout(() => overviewMap?.invalidateSize(), 160)
})

onBeforeUnmount(() => {
  if (overviewMap) {
    overviewMap.remove()
    overviewMap = null
  }
  routeLayerGroup = null
})
</script>

<style scoped>
.hall-page {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.hall-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
}

.head-title-wrap {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 10px 14px;
}

.head-sub {
  font-size: 12.5px;
  color: var(--text-muted);
}

/* 三步向导指示条 */
.wizard-steps {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 5px 12px;
  border-radius: var(--radius-pill);
  background-color: var(--bg-surface);
  border: 1px solid var(--border-color);
  box-shadow: var(--shadow-xs);
}

.w-step {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12px;
  font-weight: 600;
  color: var(--text-muted);
  white-space: nowrap;
}

.w-step.done {
  cursor: pointer;
}

.w-num {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 19px;
  height: 19px;
  border-radius: 50%;
  background-color: var(--bg-subtle);
  color: var(--text-muted);
  font-size: 11px;
  font-weight: 700;
}

.w-step.active {
  color: var(--brand-pine);
}

.w-step.active .w-num {
  background-color: var(--brand-pine);
  color: #FFFFFF;
}

.w-step.done {
  color: var(--color-success);
}

.w-step.done .w-num {
  background-color: var(--color-success);
  color: #FFFFFF;
}

.w-line {
  width: 18px;
  height: 2px;
  border-radius: 999px;
  background-color: var(--border-color);
}

.w-line.done {
  background-color: var(--color-success);
}

/* 起点 / 终点检索条 */
.planner-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  padding: 10px 14px;
}

.planner-field {
  flex: 1;
  min-width: 210px;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 2px 6px 2px 12px;
  border-radius: 10px;
  background-color: var(--bg-canvas);
  border: 1px solid var(--border-color);
  transition: border-color 0.18s ease, box-shadow 0.18s ease;
}

.planner-field:focus-within {
  border-color: var(--brand-pine);
  box-shadow: 0 0 0 3px rgba(19, 78, 74, 0.1);
}

.pf-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
}

.pf-dot.start {
  background-color: #15803D;
}

.pf-dot.end {
  background-color: var(--accent-amber);
}

.pf-label {
  font-size: 12.5px;
  font-weight: 700;
  color: var(--text-secondary);
  white-space: nowrap;
}

.pf-select {
  flex: 1;
}

.pf-select :deep(.el-select__wrapper) {
  background: transparent;
  box-shadow: none !important;
  padding-left: 2px;
}

.swap-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border-radius: 50%;
  border: 1px solid var(--border-color);
  background-color: var(--bg-surface);
  color: var(--brand-pine);
  cursor: pointer;
  flex-shrink: 0;
  transition: transform 0.22s var(--ease-spring), border-color 0.18s ease, background-color 0.18s ease;
}

.swap-btn:hover {
  transform: rotate(180deg);
  border-color: var(--brand-pine);
  background-color: var(--brand-pine-soft);
}

.planner-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

/* 固定高度提示条 */
.match-hint-row {
  height: 26px;
  display: flex;
  align-items: center;
  overflow: hidden;
}

.match-pill {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 2px 11px;
  border-radius: var(--radius-pill);
  font-size: 12px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 100%;
  border: 1px solid transparent;
}

.match-pill.success {
  background-color: var(--color-success-bg);
  border-color: var(--color-success-border);
  color: var(--color-success);
}

.match-pill.warning {
  background-color: var(--color-warning-bg);
  border-color: var(--color-warning-border);
  color: var(--color-warning);
}

.match-pill.info {
  background-color: var(--brand-pine-soft);
  border-color: var(--brand-pine-border);
  color: var(--brand-pine);
}

.match-pill.neutral {
  background-color: var(--bg-surface);
  border-color: var(--border-color);
  color: var(--text-secondary);
}

/* 一屏双栏主舞台（左右严格等高） */
.stage-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.48fr) minmax(370px, 1fr);
  gap: 14px;
  height: clamp(520px, calc(100vh - 216px), 780px);
}

.map-stage {
  position: relative;
  height: 100%;
  border-radius: var(--radius-lg);
  overflow: hidden;
  border: 1px solid var(--border-color);
  background-color: #EEF2F5;
  box-shadow: var(--shadow-sm);
}

.overview-map-canvas {
  width: 100%;
  height: 100%;
}

.map-mask {
  position: absolute;
  inset: 0;
  z-index: 450;
  display: flex;
  align-items: center;
  justify-content: center;
  background-color: rgba(243, 245, 242, 0.85);
  color: var(--text-secondary);
  font-size: 13.5px;
  font-weight: 600;
}

.map-tile-warn {
  position: absolute;
  top: 12px;
  left: 50%;
  transform: translateX(-50%);
  z-index: 440;
  padding: 5px 12px;
  border-radius: var(--radius-pill);
  background-color: var(--color-warning-bg);
  border: 1px solid var(--color-warning-border);
  color: var(--color-warning);
  font-size: 12px;
  font-weight: 600;
  box-shadow: var(--shadow-sm);
}

.map-route-legend {
  position: absolute;
  left: 12px;
  bottom: 12px;
  z-index: 430;
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
  padding: 5px;
  border-radius: 11px;
  background-color: rgba(255, 255, 255, 0.94);
  backdrop-filter: blur(8px);
  border: 1px solid var(--border-color);
  box-shadow: var(--shadow-sm);
}

.legend-route-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 10px;
  border-radius: 7px;
  border: 1px solid transparent;
  background: transparent;
  color: var(--text-primary);
  font-size: 12px;
  font-weight: 700;
  cursor: pointer;
  transition: opacity 0.16s ease, background-color 0.16s ease, border-color 0.16s ease;
}

.legend-route-btn:hover {
  background-color: var(--bg-subtle);
}

.legend-route-btn.active {
  background-color: var(--brand-pine-soft);
  border-color: var(--brand-pine-border);
}

.legend-route-btn.dimmed {
  opacity: 0.42;
}

.legend-swatch {
  display: inline-block;
  width: 14px;
  height: 4px;
  border-radius: 999px;
}

.map-top-controls {
  position: absolute;
  right: 12px;
  top: 12px;
  z-index: 430;
}

.map-reset-view {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 6px 12px;
  border-radius: var(--radius-pill);
  background-color: rgba(255, 255, 255, 0.94);
  backdrop-filter: blur(8px);
  border: 1px solid var(--border-color);
  color: var(--brand-pine);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  box-shadow: var(--shadow-sm);
  transition: background-color 0.18s ease, border-color 0.18s ease;
}

.map-reset-view:hover {
  background-color: var(--brand-pine-soft);
  border-color: var(--brand-pine-border);
}

/* 右侧原地切换操作面板 */
.side-panel {
  height: 100%;
  background-color: var(--bg-surface);
  border: 1px solid var(--border-color);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-sm);
  overflow: hidden;
  display: flex;
  flex-direction: column;
}

.panel-inner {
  height: 100%;
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.rp-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 13px 16px;
  border-bottom: 1px solid var(--divider-color);
  background-color: #FAFBFB;
  font-size: 14px;
  color: var(--text-primary);
  flex-shrink: 0;
}

.rp-count {
  font-size: 12px;
  font-weight: 600;
  color: var(--brand-pine);
  background-color: var(--brand-pine-soft);
  padding: 2px 9px;
  border-radius: var(--radius-pill);
}

.panel-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.panel-empty {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
}

.panel-foot-bar {
  padding: 10px 14px;
  border-top: 1px solid var(--divider-color);
  background-color: #FAFBFB;
  flex-shrink: 0;
}

.panel-foot-bar.tip {
  text-align: center;
  font-size: 11.5px;
  color: var(--text-muted);
}

.panel-foot-bar.pager {
  display: flex;
  justify-content: center;
}

.foot-link-btn {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 12px;
  border-radius: var(--radius-sm);
  border: 1px dashed var(--border-strong);
  background-color: var(--bg-surface);
  color: var(--brand-pine);
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  transition: background-color 0.16s ease, border-color 0.16s ease;
}

.foot-link-btn:hover {
  background-color: var(--brand-pine-soft);
  border-color: var(--brand-pine);
}

/* 选线卡片 */
.route-card {
  position: relative;
  padding: 12px 14px 11px 16px;
  border-radius: var(--radius-md);
  border: 1px solid var(--border-color);
  background-color: var(--bg-surface);
  cursor: pointer;
  overflow: hidden;
  transition: transform 0.16s var(--ease-out), border-color 0.16s ease, box-shadow 0.16s ease, opacity 0.16s ease;
}

.route-card:hover {
  transform: translateY(-1px);
  border-color: var(--brand-pine-border);
  box-shadow: var(--shadow-sm);
}

.route-card.matched {
  border-color: var(--accent-amber-border);
  background: linear-gradient(135deg, #FFF9F4 0%, #FFFFFF 55%);
}

.route-card.dimmed {
  opacity: 0.44;
}

.rc-color-bar {
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 4px;
}

.rc-top {
  display: flex;
  align-items: center;
  gap: 8px;
}

.rc-name {
  font-size: 13.5px;
  color: var(--text-primary);
  flex: 1;
  min-width: 0;
}

.rc-tag {
  flex-shrink: 0;
}

.rc-meta {
  margin-top: 5px;
  font-size: 12px;
  color: var(--text-muted);
}

.rc-sep {
  margin: 0 5px;
  opacity: 0.6;
}

.rc-stops {
  margin-top: 8px;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px 5px;
}

.rc-stop-chip {
  font-size: 11.5px;
  padding: 1px 6px;
  border-radius: 5px;
  background-color: var(--bg-subtle);
  color: var(--text-secondary);
}

.rc-stop-chip.is-origin {
  background-color: var(--color-success-bg);
  color: var(--color-success);
  font-weight: 700;
}

.rc-stop-chip.is-dest {
  background-color: var(--accent-amber-soft);
  color: var(--accent-amber-text);
  font-weight: 700;
}

.rc-arrow {
  font-size: 11px;
  color: var(--text-muted);
}

.rc-footer {
  margin-top: 9px;
  padding-top: 7px;
  border-top: 1px dashed var(--divider-color);
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12px;
}

.rc-eta {
  font-weight: 700;
  color: var(--accent-amber-text);
}

.rc-tip {
  color: var(--text-muted);
}

.rc-go {
  font-weight: 700;
}

/* 选时间面板头与筛选 */
.tp-head {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 11px 14px;
  border-bottom: 1px solid var(--divider-color);
  background-color: #FAFBFB;
  flex-shrink: 0;
}

.back-btn {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 5px 10px;
  border-radius: var(--radius-pill);
  border: 1px solid var(--border-color);
  background-color: var(--bg-surface);
  color: var(--text-secondary);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  flex-shrink: 0;
  transition: color 0.16s ease, border-color 0.16s ease, background-color 0.16s ease;
}

.back-btn:hover {
  color: var(--brand-pine);
  border-color: var(--brand-pine);
  background-color: var(--brand-pine-soft);
}

.tp-route-info {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.tp-route-copy {
  display: flex;
  flex-direction: column;
  line-height: 1.25;
  min-width: 0;
}

.tp-route-copy strong {
  font-size: 13px;
  color: var(--text-primary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.tp-route-copy small {
  font-size: 11px;
  color: var(--text-muted);
}

.tp-filters {
  padding: 10px 12px;
  border-bottom: 1px solid var(--divider-color);
  display: flex;
  flex-direction: column;
  gap: 8px;
  flex-shrink: 0;
}

.tp-dates {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 6px;
}

.date-chip {
  display: inline-flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 5px 4px;
  border-radius: 9px;
  border: 1px solid var(--border-color);
  background-color: var(--bg-canvas);
  color: var(--text-secondary);
  font-size: 12px;
  font-weight: 600;
  line-height: 1.2;
  cursor: pointer;
  transition: border-color 0.16s ease, background-color 0.16s ease, color 0.16s ease;
}

.date-chip small {
  font-size: 10px;
  font-weight: 500;
  opacity: 0.78;
}

.date-chip:hover {
  border-color: var(--brand-pine);
  color: var(--brand-pine);
}

.date-chip.active {
  background-color: var(--brand-pine);
  border-color: var(--brand-pine);
  color: #FFFFFF;
}

.tp-filter-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

/* 紧凑班次时刻卡 */
.slot-card {
  padding: 12px 14px;
  border-radius: var(--radius-md);
  border: 1px solid var(--border-color);
  border-left: 3.5px solid var(--brand-pine);
  background-color: var(--bg-surface);
  display: flex;
  flex-direction: column;
  gap: 8px;
  box-shadow: var(--shadow-xs);
  transition: border-color 0.16s ease, box-shadow 0.16s ease, transform 0.16s ease;
  animation: transit-rise 0.28s var(--ease-out) both;
}

.slot-card:hover {
  transform: translateY(-1px);
  box-shadow: var(--shadow-sm);
  border-color: var(--brand-pine-border);
  border-left-color: var(--brand-pine);
}

.slot-card.state-urgent {
  border-left-color: var(--accent-amber);
}

.slot-card.state-booked {
  border-left-color: #0F766E;
  background: linear-gradient(90deg, #F5FBFA 0%, #FFFFFF 35%);
}

.slot-card.state-disabled {
  border-left-color: #CBD5D0;
  background-color: #FAFBF9;
  opacity: 0.76;
}

.slot-card.state-disabled:hover {
  transform: none;
  box-shadow: var(--shadow-xs);
  border-color: var(--border-color);
  border-left-color: #CBD5D0;
}

.sc-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.sc-time-wrap {
  display: flex;
  align-items: center;
  gap: 8px;
}

.sc-time {
  font-size: 24px;
  font-weight: 700;
  line-height: 1;
  color: var(--text-primary);
  letter-spacing: -0.02em;
}

.sc-date-col {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.sc-date {
  font-size: 11px;
  color: var(--text-muted);
}

.sc-night {
  display: inline-block;
  padding: 0 5px;
  border-radius: 4px;
  font-size: 10px;
  font-weight: 600;
  color: var(--accent-amber-text);
  background-color: var(--accent-amber-soft);
  border: 1px solid var(--accent-amber-border);
  width: fit-content;
}

.sc-right-top {
  display: flex;
  align-items: center;
  gap: 6px;
}

.sc-price {
  font-size: 16px;
  font-weight: 700;
  color: var(--brand-pine);
}

.sc-free {
  font-size: 13px;
  font-weight: 700;
  color: var(--color-success);
}

.sc-route-tag {
  display: flex;
  align-items: center;
  gap: 6px;
}

.sc-route-name {
  font-size: 12px;
  font-weight: 600;
  color: var(--text-secondary);
}

.sc-mid {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding-top: 6px;
  border-top: 1px dashed var(--divider-color);
}

.sc-plate {
  font-size: 11.5px;
  font-weight: 600;
  color: var(--text-secondary);
  padding: 1px 6px;
  border-radius: 5px;
  background-color: var(--bg-subtle);
}

.sc-meter {
  display: flex;
  align-items: center;
  gap: 8px;
}

.sc-meter-txt {
  font-size: 11.5px;
  font-weight: 600;
  color: var(--text-muted);
}

.sc-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.sold-out {
  color: var(--color-danger);
  font-weight: 700;
}

.low-stock {
  color: var(--accent-amber-text);
  font-weight: 700;
}

/* 右侧面板原地滑入切换动画 */
.panel-slide-enter-active,
.panel-slide-leave-active {
  transition: opacity 0.16s ease, transform 0.2s var(--ease-out);
}

.panel-slide-enter-from {
  opacity: 0;
  transform: translateX(14px);
}

.panel-slide-leave-to {
  opacity: 0;
  transform: translateX(-10px);
}

/* 选座弹窗摘要 */
.booking-summary {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 16px;
  margin-bottom: 14px;
  background-color: var(--bg-subtle);
  border: 1px solid var(--border-color);
  border-radius: var(--radius-md);
}

.bs-route {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  color: var(--text-primary);
}

.bs-meta {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-muted);
}

.bs-price {
  font-size: 20px;
  font-weight: 700;
  color: var(--brand-pine);
  white-space: nowrap;
}

.selected-banner {
  margin-top: 14px;
  padding: 10px 14px;
  border-radius: var(--radius-sm);
  background-color: var(--brand-pine-soft);
  border: 1px solid var(--brand-pine-border);
  color: var(--brand-pine);
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  font-size: 13.5px;
}

.sel-seat {
  padding: 1px 8px;
  border-radius: 5px;
  background-color: var(--brand-pine);
  color: #FFFFFF;
}

.sel-price {
  color: var(--accent-amber-text);
  font-size: 15px;
}

@media (max-width: 980px) {
  .stage-grid {
    grid-template-columns: 1fr;
    height: auto;
  }

  .map-stage {
    height: 360px;
  }

  .side-panel {
    height: 480px;
  }
}
</style>
