<template>
  <el-dialog
    :model-value="visible"
    :title="dialogTitle"
    width="960px"
    destroy-on-close
    @update:model-value="$emit('update:visible', $event)"
    @opened="handleOpened"
    @closed="destroyMap"
  >
    <div v-if="loading" class="state-loading-box">正在加载线路与站点信息…</div>
    <template v-else>
      <div v-if="routeInfo" class="route-summary-bar">
        <span class="route-code-pill">{{ routeInfo.routeCode }}</span>
        <strong class="summary-name">{{ routeInfo.routeName }}</strong>
        <span class="summary-route-chip">
          {{ routeInfo.originCampus }}
          <span class="route-arrow">→</span>
          {{ routeInfo.destCampus }}
        </span>
        <span class="summary-meta mono-num">预计车程 {{ routeInfo.durationMin }} 分钟</span>
        <span v-if="departDate && departTime" class="summary-meta depart-pill mono-num">
          发车 {{ departDate }} {{ formatTime(departTime) }}
        </span>
      </div>

      <div v-if="tileFailed" class="flat-alert warning" style="margin-bottom: 14px;">
        地图瓦片暂无法加载，仍可查看站点顺序与预计到站时刻。
      </div>

      <div class="map-modal-grid">
        <div class="map-pane">
          <div ref="mapEl" class="leaflet-canvas"></div>
          <CampusFinder @locate="locate" />
          <div v-if="stops.length === 0" class="map-empty-overlay">
            该线路暂未配置途经站点
          </div>
          <!-- 悬浮式图例胶囊 -->
          <div class="floating-legend">
            <span class="legend-item"><i class="legend-dot start"></i>起点</span>
            <span class="legend-item"><i class="legend-dot waypoint"></i>停靠</span>
            <span class="legend-item"><i class="legend-dot end"></i>终点</span>
            <span v-if="segments.some(part => part.via.length)" class="legend-item"><i class="legend-dot via"></i>不停靠</span>
            <span v-if="segments.some(part => part.schematic)">点线仅示站序</span>
          </div>
          <button class="reset-view" @click="fitRoute">查看全线</button>
        </div>

        <div class="timeline-pane">
          <div class="timeline-header">
            <span class="tl-title">站点导视时间轴</span>
            <span class="tl-count mono-num">{{ stops.length }} 站</span>
          </div>
          <div v-if="stops.length === 0" class="empty-timeline">暂无站点数据</div>
          <ul v-else class="timeline-list">
            <li
              v-for="(stop, index) in stops"
              :key="stop.id"
              class="timeline-item"
              :class="{ active: activeStopId === stop.id }"
              @click="focusStop(stop)"
            >
              <div class="tl-marker-col">
                <span class="tl-dot" :class="stopClass(stop.stopType)">{{ stop.stopOrder }}</span>
                <span class="tl-line"></span>
              </div>
              <div class="tl-content">
                <div class="tl-top-row">
                  <span class="tl-name">{{ stop.stopName }}</span>
                  <span class="flat-badge no-dot" :class="stopBadgeClass(stop.stopType)">
                    {{ stopLabel(stop.stopType) }}
                  </span>
                </div>
                <div class="tl-time-row mono-num">
                  <span
                    class="tl-time"
                    :class="{ nextday: isNextDayEta(stop.arriveOffsetMin) }"
                  >
                    {{ calcEtaText(departDate, departTime, stop.arriveOffsetMin) }}
                  </span>
                </div>
                <div v-if="stop.boardingTip" class="tl-tip">{{ stop.boardingTip }}</div>
                <div v-if="segments[index]?.via.length" class="tl-passing">
                  途经不停靠：<button v-for="place in segments[index].via" :key="place.name" @click.stop="locate(place)">{{ place.name }}</button>
                </div>
              </div>
            </li>
          </ul>
        </div>
      </div>
    </template>
    <template #footer>
      <el-button @click="$emit('update:visible', false)">关闭</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, onBeforeUnmount, ref } from 'vue'
import L from 'leaflet'
import { getRouteStopsApi } from '@/api/common'
import { calcEtaText, formatTime, STOP_TYPE_META } from '@/utils/format'
import { mapStop, routeSegments } from '@/utils/campusRoutes'
import { attachCampusLandmarks, createAmapStreetLayer, drawRoads, HIST_CAMPUS_CENTER, locatePlace, stopTooltip } from '@/utils/mapTiles'
import CampusFinder from './CampusFinder.vue'

const props = defineProps({
  visible: { type: Boolean, default: false },
  routeId: { type: [Number, String], default: null },
  departDate: { type: String, default: '' },
  departTime: { type: String, default: '' }
})

defineEmits(['update:visible'])

const loading = ref(false)
const routeInfo = ref(null)
const stops = ref([])
const segments = computed(() => routeSegments(routeInfo.value?.routeCode, stops.value))
const tileFailed = ref(false)
const activeStopId = ref(null)
const mapEl = ref(null)

let mapInstance = null
let routeBounds
let markersById = new Map()
let stopsById = new Map()
let errorCount = 0

const dialogTitle = computed(() => {
  if (!routeInfo.value) return '线路地图与站点时间轴'
  return `线路地图 · ${routeInfo.value.routeName}`
})

function escapeHtml(text) {
  return String(text ?? '')
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#39;')
}

function stopClass(type) {
  return STOP_TYPE_META[type]?.className || 'waypoint'
}

function stopLabel(type) {
  return STOP_TYPE_META[type]?.label || '途经'
}

function stopBadgeClass(type) {
  if (type === 'START') return 'success'
  if (type === 'END') return 'danger'
  return 'info'
}

function isNextDayEta(offsetMin) {
  return calcEtaText(props.departDate, props.departTime, offsetMin).startsWith('次日')
}

function buildMarkerIcon(stop, isActive) {
  const cls = stopClass(stop.stopType)
  return L.divIcon({
    className: '',
    html: `<div class="stop-div-icon ${cls}${isActive ? ' active' : ''}">${stop.stopOrder}</div>`,
    iconSize: [28, 28],
    iconAnchor: [14, 14]
  })
}

function updateActiveMarker(nextId) {
  if (activeStopId.value && markersById.has(activeStopId.value)) {
    const prevStop = stopsById.get(activeStopId.value)
    if (prevStop) markersById.get(activeStopId.value).setIcon(buildMarkerIcon(prevStop, false))
  }
  activeStopId.value = nextId
  if (nextId && markersById.has(nextId)) {
    const curStop = stopsById.get(nextId)
    if (curStop) markersById.get(nextId).setIcon(buildMarkerIcon(curStop, true))
  }
}

async function handleOpened() {
  if (!props.routeId) return
  loading.value = true
  tileFailed.value = false
  errorCount = 0
  activeStopId.value = null
  try {
    const data = await getRouteStopsApi(props.routeId)
    routeInfo.value = data
    stops.value = Array.isArray(data?.stops) ? data.stops.map(mapStop) : []
  } catch {
    routeInfo.value = null
    stops.value = []
  } finally {
    loading.value = false
  }
  requestAnimationFrame(() => {
    initMap()
  })
}

function initMap() {
  destroyMap()
  if (!mapEl.value) return

  mapInstance = L.map(mapEl.value, {
    center: HIST_CAMPUS_CENTER,
    zoomAnimation: false,
    zoom: 16,
    maxZoom: 19,
    minZoom: 11,
    zoomSnap: 0.25,
    zoomControl: false
  })
  L.control.zoom({ position: 'topright', zoomInTitle: '放大', zoomOutTitle: '缩小' }).addTo(mapInstance)

  createAmapStreetLayer(() => {
    errorCount += 1
    if (errorCount >= 2) {
      tileFailed.value = true
    }
  }).addTo(mapInstance)

  routeBounds = drawRoads(mapInstance, segments.value, '#215ef5')
  attachCampusLandmarks(mapInstance, () => stops.value)

  markersById = new Map()
  stopsById = new Map()
  for (const stop of stops.value) {
    if (stop.latitude == null || stop.longitude == null) continue
    const lat = Number(stop.latitude)
    const lng = Number(stop.longitude)
    if (Number.isNaN(lat) || Number.isNaN(lng)) continue
    const pt = [lat, lng]
    routeBounds.extend(pt)

    const eta = calcEtaText(props.departDate, props.departTime, stop.arriveOffsetMin)
    const tipHtml = stop.boardingTip
      ? `<div style="margin-top:4px;color:#40506b;font-size:12px;">${escapeHtml(stop.boardingTip)}</div>`
      : ''
    const marker = L.marker(pt, { icon: buildMarkerIcon(stop, false) })
      .addTo(mapInstance)
      .bindTooltip(escapeHtml(stop.stopName), stopTooltip(stop))
      .bindPopup(
        `<strong style="color:#13203a;">${stop.stopOrder}. ${escapeHtml(stop.stopName)}</strong>` +
        `<div style="margin-top:2px;color:#215ef5;font-weight:600;">${escapeHtml(eta)}</div>` +
        tipHtml
      )
    marker.on('click', () => {
      updateActiveMarker(stop.id)
    })
    markersById.set(stop.id, marker)
    stopsById.set(stop.id, stop)
  }

  fitRoute()

  setTimeout(() => {
    mapInstance?.invalidateSize()
  }, 120)
}

function fitRoute() {
  if (!mapInstance || !routeBounds?.isValid()) return
  mapInstance.closePopup()
  mapInstance.fitBounds(routeBounds, { padding: [68, 78], maxZoom: 17, animate: false })
}

function locate(place) {
  locatePlace(mapInstance, place, stops.value)
}

function focusStop(stop) {
  updateActiveMarker(stop.id)
  if (!mapInstance) return
  const lat = Number(stop.latitude)
  const lng = Number(stop.longitude)
  if (!Number.isNaN(lat) && !Number.isNaN(lng)) {
    mapInstance.setView([lat, lng], Math.max(mapInstance.getZoom(), 14))
  }
  const marker = markersById.get(stop.id)
  if (marker) {
    marker.openPopup()
  }
}

onBeforeUnmount(destroyMap)

function destroyMap() {
  if (mapInstance) {
    mapInstance.remove()
    mapInstance = null
  }
  markersById.clear()
  stopsById.clear()
}
</script>

<style scoped>
.route-summary-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px 12px;
  padding: 12px 16px;
  margin-bottom: 14px;
  background-color: var(--bg-subtle);
  border: 1px solid var(--border-color);
  border-radius: var(--radius-md);
}

.summary-name {
  font-size: 14.5px;
  color: var(--text-primary);
}

.summary-route-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 2px 10px;
  border-radius: var(--radius-pill);
  background-color: var(--bg-surface);
  border: 1px solid var(--border-color);
  font-size: 12.5px;
  color: var(--text-secondary);
}

.route-arrow {
  color: var(--accent-amber);
  font-weight: 700;
}

.summary-meta {
  font-size: 12.5px;
  color: var(--text-muted);
}

.depart-pill {
  margin-left: auto;
  padding: 3px 10px;
  border-radius: var(--radius-pill);
  background-color: var(--brand-blue-soft);
  border: 1px solid var(--brand-blue-border);
  color: var(--brand-blue);
  font-weight: 600;
}

.map-modal-grid {
  display: grid;
  grid-template-columns: 1fr 330px;
  gap: 16px;
  min-height: 440px;
}

.map-pane {
  position: relative;
  border: 1px solid var(--border-color);
  border-radius: var(--radius-md);
  overflow: hidden;
  background-color: #e9eef8;
  box-shadow: var(--shadow-xs);
}

.leaflet-canvas {
  height: 100%;
  min-height: 440px;
  width: 100%;
}

.map-empty-overlay {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--text-secondary);
  font-size: 13px;
  background-color: rgba(243, 245, 242, 0.88);
  z-index: 400;
  pointer-events: none;
}

.floating-legend {
  position: absolute;
  left: 12px;
  bottom: 12px;
  z-index: 420;
  display: inline-flex;
  align-items: center;
  gap: 12px;
  padding: 6px 12px;
  border-radius: var(--radius-pill);
  background-color: rgba(255, 255, 255, 0.92);
  backdrop-filter: blur(8px);
  border: 1px solid var(--border-color);
  box-shadow: var(--shadow-sm);
  font-size: 11.5px;
  color: var(--text-secondary);
}

.legend-item {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-weight: 500;
}

.legend-dot {
  display: inline-block;
  width: 9px;
  height: 9px;
  border-radius: 50%;
}

.legend-dot.start {
  background-color: #205bd8;
}

.legend-dot.waypoint {
  background-color: #385baf;
}

.legend-dot.end {
  background-color: #B91C1C;
}

.legend-dot.via { border: 2px solid var(--brand-blue); }
.reset-view { position: absolute; right: 12px; bottom: 28px; z-index: 500; padding: 6px 10px; border: none; background: white; border-radius: 7px; color: var(--brand-blue); cursor: pointer; box-shadow: var(--shadow-sm); }

.legend-divider {
  width: 1px;
  height: 12px;
  background-color: var(--border-strong);
}

.legend-coord {
  color: var(--text-muted);
}

.timeline-pane {
  display: flex;
  flex-direction: column;
  border: 1px solid var(--border-color);
  border-radius: var(--radius-md);
  background-color: #FFFFFF;
  max-height: 444px;
  overflow: hidden;
  box-shadow: var(--shadow-xs);
}

.timeline-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 16px;
  background-color: #f6f9ff;
  border-bottom: 1px solid var(--border-color);
}

.tl-title {
  font-size: 13.5px;
  font-weight: 700;
  color: var(--text-primary);
}

.tl-count {
  font-size: 11.5px;
  font-weight: 600;
  color: var(--brand-blue);
  background-color: var(--brand-blue-soft);
  padding: 1px 8px;
  border-radius: var(--radius-pill);
}

.empty-timeline {
  padding: 40px 14px;
  text-align: center;
  color: var(--text-muted);
  font-size: 13px;
}

.timeline-list {
  list-style: none;
  margin: 0;
  padding: 10px;
  overflow-y: auto;
  flex: 1;
}

.timeline-item {
  display: flex;
  gap: 12px;
  padding: 9px 10px;
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition: background-color 0.16s ease, border-color 0.16s ease;
}

.timeline-item:hover {
  background-color: var(--bg-hover);
}

.timeline-item.active {
  background-color: var(--brand-blue-soft);
  border-color: var(--brand-blue-border);
}

.tl-marker-col {
  display: flex;
  flex-direction: column;
  align-items: center;
  width: 24px;
  flex-shrink: 0;
}

.tl-dot {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-family: var(--font-mono);
  font-size: 11px;
  font-weight: 700;
  color: #FFFFFF;
  box-shadow: 0 2px 6px rgba(19, 32, 58, 0.18);
}

.tl-dot.start {
  background-color: #205bd8;
}

.tl-dot.waypoint {
  background-color: #385baf;
}

.tl-dot.end {
  background-color: #B91C1C;
}

.tl-line {
  width: 3px;
  flex: 1;
  min-height: 18px;
  background: linear-gradient(180deg, var(--brand-blue-border) 0%, #dce4ef 100%);
  border-radius: 999px;
  margin-top: 5px;
}

.timeline-item:last-child .tl-line {
  display: none;
}

.tl-content {
  flex: 1;
  min-width: 0;
}

.tl-top-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.tl-name {
  font-weight: 700;
  font-size: 13.5px;
  color: var(--text-primary);
}

.tl-time-row {
  margin-top: 3px;
}

.tl-time {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--brand-blue);
}

.tl-time.nextday {
  color: var(--accent-amber-text);
  background-color: var(--accent-amber-soft);
  border: 1px solid var(--accent-amber-border);
  padding: 0 6px;
  border-radius: 4px;
}

.tl-tip {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary);
}

.tl-passing {
  margin-top: 6px;
  font-size: 12px;
  color: var(--text-muted);
}
.tl-passing button { border: 0; padding: 0; margin-right: 6px; font: inherit; color: var(--brand-primary); background: none; cursor: pointer; }

@media (max-width: 900px) {
  .map-modal-grid {
    grid-template-columns: 1fr;
  }

  .leaflet-canvas {
    min-height: 300px;
  }
}
</style>
