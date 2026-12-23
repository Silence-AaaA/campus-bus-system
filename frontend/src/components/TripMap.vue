<template>
  <section class="surface route-map" :style="{ '--route-color': color }">
    <div class="surface-head">
      <h2><el-icon color="var(--brand-primary)"><MapLocation /></el-icon>{{ title }}</h2>
      <slot />
      <el-button link :disabled="!trip?.routeId" @click="expanded = true"><el-icon><FullScreen /></el-icon>展开</el-button>
    </div>
    <div class="map-frame">
      <div ref="canvas" class="canvas" aria-label="校园线路地图" />
      <button class="fit" aria-label="复位地图" title="复位地图" @click="fit"><el-icon><Aim /></el-icon></button>
      <span v-if="tileFailed" class="tile-note">底图加载受限 · 线路示意</span>
    </div>
    <div v-if="trip" class="rail">
      <div class="rail-head">
        <strong>{{ trip.routeCode }} · {{ trip.departTime ? '预计到站' : '途经站点' }}</strong>
        <span>{{ trip.busPlate }}　{{ trip.rideDurationMin ?? trip.durationMin }} 分钟</span>
      </div>
      <div v-if="points.length" class="stations">
        <button v-for="(stop, index) in points" :key="stop.id" :class="{ muted: outside(stop), end: stop.id === trip.destStopId }"
          :aria-pressed="focus?.id === stop.id" @click="focusStop(stop)">
          <i></i>{{ stop.stopName.replace(/^(东|西)校区/, '') }}
          <b>{{ trip.departTime ? stopTime(trip, stop.arriveOffsetMin) : `第 ${index + 1} 站` }}</b>
        </button>
      </div>
      <p v-else>{{ loading ? '正在加载站点…' : '暂未获取到站点信息' }}</p>
      <div v-if="focus || trip.originBoardingTip" class="tip">
        <el-icon><Location /></el-icon>
        <div>
          <strong>{{ focus?.stopName || trip.originStopName }} · {{ pointLabel }}</strong>
          <p>{{ focus ? focus.boardingTip : trip.originBoardingTip }}</p>
          <p v-if="trip.canBook && pointLabel === '上车点'">请在 {{ stopTime(trip, -15) }} 前完成订票。</p>
          <div v-if="focus && selectable" class="set-stop">
            <el-button v-if="focus.id !== points.at(-1).id" link type="primary" @click="$emit('station', 'start', focus)">设为出发站</el-button>
            <el-button v-if="focus.id !== points[0].id" link type="primary" @click="$emit('station', 'end', focus)">设为到达站</el-button>
          </div>
        </div>
      </div>
    </div>
    <RouteMapModal v-if="trip" v-model:visible="expanded" :route-id="trip.routeId"
      :depart-date="trip.departDate" :depart-time="trip.departTime" />
  </section>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { Aim, FullScreen, Location, MapLocation } from '@element-plus/icons-vue'
import L from 'leaflet'
import { getRouteStopsApi } from '@/api/common'
import { stopTime } from '@/utils/format'
import { attachCampusLandmarks, createAmapStreetLayer, HIST_CAMPUS_CENTER, resolveRoutePolyline } from '@/utils/mapTiles'
import RouteMapModal from './RouteMapModal.vue'

const props = defineProps({
  trip: Object,
  title: { type: String, default: '行程地图' },
  selectable: Boolean
})
defineEmits(['station'])
const canvas = ref(null)
const expanded = ref(false)
const tileFailed = ref(false)
const focus = ref(null)
const loading = ref(false)
const points = ref([])
const color = computed(() => props.trip?.routeColor || '#215ef5')
const pointLabel = computed(() => {
  if (!focus.value || focus.value.id === props.trip.originStopId) return '上车点'
  return focus.value.id === props.trip.destStopId ? '下车点' : '站点信息'
})
let map, layers, bounds, observer

watch([() => props.trip?.routeId, () => props.trip?.stops], async ([routeId, stops], _, cleanup) => {
  let cancelled = false
  cleanup(() => { cancelled = true })
  loading.value = Boolean(routeId && !stops)
  points.value = stops || []
  if (!loading.value) return
  const data = await getRouteStopsApi(routeId).catch(() => null)
  if (!cancelled) {
    points.value = data?.stops || []
    loading.value = false
  }
}, { immediate: true })

function outside(stop) {
  return stop.arriveOffsetMin < props.trip.originOffsetMin || stop.arriveOffsetMin > props.trip.destOffsetMin
}

function focusStop(stop) {
  focus.value = stop
  if (stop.latitude != null && stop.longitude != null) map.panTo([stop.latitude, stop.longitude], { animate: false })
}

function fit() {
  if (bounds?.isValid()) map.fitBounds(bounds, { padding: [65, 52], maxZoom: 17, animate: false })
  else map.setView(HIST_CAMPUS_CENTER, 15)
}

function draw() {
  if (!map) return
  layers.clearLayers()
  const trip = props.trip
  const stops = points.value.filter(stop => stop.latitude != null && stop.longitude != null)
  const coords = stops.map(stop => L.latLng(stop.latitude, stop.longitude))
  const path = coords.length ? resolveRoutePolyline(trip.routeCode, coords).map(point => L.latLng(point)) : []
  bounds = L.latLngBounds([...path, ...coords])
  if (path.length > 1) {
    const nearest = point => path.reduce((best, pos, index) =>
      pos.distanceTo(point) < path[best].distanceTo(point) ? index : best, 0)
    const riding = coords.filter((_, index) => !outside(stops[index]))
    const section = riding.length > 1 ? path.slice(nearest(riding[0]), nearest(riding.at(-1)) + 1) : path
    L.polyline(path, { color: 'white', weight: 9 }).addTo(layers)
    L.polyline(path, { color: '#99a9bf', weight: 4, dashArray: '4 7' }).addTo(layers)
    L.polyline(section, { color: color.value, weight: 5 }).addTo(layers)
  }
  stops.forEach((stop, index) => {
    const start = stop.id === trip.originStopId
    const end = stop.id === trip.destStopId
    const marker = L.circleMarker(coords[index], {
      radius: start || end ? 10 : 6, weight: 3, color: 'white', fillOpacity: 1,
      fillColor: end ? '#e7772e' : outside(stop) ? '#99a9bf' : color.value
    }).addTo(layers)
    const label = document.createElement('span')
    label.textContent = (start ? '起 · ' : end ? '终 · ' : '') + stop.stopName.replace(/^(东|西)校区/, '')
    const below = stop.stopName.includes('西南门') || stop.stopName.includes('第一餐厅')
    marker.bindTooltip(label, { permanent: true, direction: below ? 'bottom' : 'top', offset: [0, below ? 11 : -11], className: 'stop-name-tooltip' })
    marker.on('click', () => focusStop(stop))
  })
  fit()
}

watch([points, () => props.trip], () => {
  focus.value = points.value.find(stop => stop.id === props.trip?.originStopId)
  draw()
}, { immediate: true })

onMounted(() => {
  map = L.map(canvas.value, {
    zoomControl: false, zoomAnimation: false, zoomSnap: 0.25, scrollWheelZoom: false
  }).setView(HIST_CAMPUS_CENTER, 15)
  L.control.zoom({ position: 'topright', zoomInTitle: '放大', zoomOutTitle: '缩小' }).addTo(map)
  createAmapStreetLayer(() => { tileFailed.value = true }).addTo(map)
  attachCampusLandmarks(map, true)
  layers = L.layerGroup().addTo(map)
  draw()
  observer = new ResizeObserver(() => {
    if (!map) return
    map.invalidateSize()
    fit()
  })
  observer.observe(canvas.value)
})
onBeforeUnmount(() => {
  observer?.disconnect()
  map?.remove()
  map = null
})
</script>

<style scoped>
.route-map { overflow: hidden; }
.map-frame { position: relative; isolation: isolate; }
.canvas { height: var(--map-height, 278px); background: radial-gradient(#c9d7e866 1px, transparent 1px) 0 0/12px 12px #edf3fb; }
.fit, .tile-note { position: absolute; z-index: 500; background: white; border-radius: 7px; }
.fit { top: 86px; right: 11px; border: 0; box-shadow: var(--shadow-sm); width: 32px; height: 32px; cursor: pointer; font-size: 18px; color: var(--text-secondary); }
.tile-note { bottom: 5px; left: 6px; padding: 2px 6px; color: var(--text-muted); font-size: 11px; }
.rail { padding: 17px 20px; }
.rail-head { display: flex; align-items: center; justify-content: space-between; }
.rail-head span, .rail p { color: var(--text-muted); font-size: 13px; }
.stations { display: flex; margin: 15px 0 0; overflow-x: auto; padding-bottom: 3px; }
.stations button { flex: 1 0 74px; position: relative; background: none; border: 0; font-size: 13px; color: var(--text-primary); cursor: pointer; }
.stations button:hover, .stations button[aria-pressed=true] { color: var(--route-color); }
.stations button.muted { opacity: .56; }
.stations button::before { content: ''; position: absolute; top: 5px; left: 0; right: 0; height: 3px; background: var(--route-color); opacity: .45; }
.stations button:first-child::before { left: 50%; }
.stations button:last-child::before { right: 50%; }
.stations i { display: block; position: relative; width: 11px; height: 11px; margin: 0 auto 8px; border-radius: 50%; border: 3px solid var(--route-color); background: white; }
.stations .end i { border-color: #e7772e; }
.stations b { display: block; margin-top: 5px; font-size: 15px; }
.tip { display: flex; gap: 10px; margin-top: 14px; padding: 14px; border-radius: 10px; background: var(--bg-canvas); font-size: 13px; }
.tip .el-icon { color: var(--brand-primary); font-size: 18px; }
.tip p { margin: 4px 0 0; }
.set-stop { margin-top: 6px; }
</style>
