<template>
  <section class="surface route-map" :style="{ '--route-color': color }">
    <div class="surface-head">
      <h2><el-icon color="var(--brand-primary)"><MapLocation /></el-icon>{{ title }}</h2>
      <slot />
      <el-button link :disabled="!trip?.routeId" @click="expanded = true"><el-icon><FullScreen /></el-icon>展开</el-button>
    </div>
    <div class="map-frame">
      <div ref="canvas" class="canvas" aria-label="校园线路地图" />
      <CampusFinder @locate="locate" />
      <button class="fit" aria-label="复位地图" title="复位地图" @click="fit"><el-icon><Aim /></el-icon></button>
      <span v-if="tileFailed || segments.length" class="tile-note">{{ tileFailed ? '底图加载受限' : schematic ? '点线仅示站序' : '校内线路示意' }}</span>
    </div>
    <div v-if="trip" class="rail">
      <div class="rail-head">
        <strong>{{ trip.routeCode }} · {{ trip.departTime ? '预计到站' : '停靠站点' }}</strong>
        <span>{{ trip.busPlate }}　{{ trip.rideDurationMin ?? trip.durationMin }} 分钟</span>
      </div>
      <div v-if="points.length" class="stations">
        <button v-for="(stop, index) in points" :key="stop.id" :class="{ muted: outside(index), end: stop.id === trip.destStopId }"
          :aria-pressed="focus?.id === stop.id" @click="focusStop(stop)">
          <i></i>{{ stop.stopName.replace(/^(东|西)校区/, '') }}
          <b>{{ trip.departTime ? stopTime(trip, stop.arriveOffsetMin) : `第 ${index + 1} 站` }}</b>
        </button>
      </div>
      <p v-else>{{ loading ? '正在加载站点…' : '暂未获取到站点信息' }}</p>
      <div v-if="passing.length" class="passing">
        <span>途经不停靠</span>
        <button v-for="place in passing" :key="place.name" @click="locate(place)">{{ place.name }}</button>
      </div>
      <div v-if="focus || trip.originBoardingTip" class="tip">
        <el-icon><Location /></el-icon>
        <div>
          <strong>{{ focus?.stopName || trip.originStopName }} · {{ pointLabel }}</strong>
          <span v-if="trip.canBook && pointLabel === '上车点'" class="deadline">请在 {{ stopTime(trip, -15) }} 前完成订票。</span>
          <p>{{ focus ? focus.boardingTip : trip.originBoardingTip }}</p>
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
import { mapStop, routeSegments } from '@/utils/campusRoutes'
import { attachCampusLandmarks, createAmapStreetLayer, drawRoads, HIST_CAMPUS_CENTER, locatePlace, stopTooltip } from '@/utils/mapTiles'
import CampusFinder from './CampusFinder.vue'
import RouteMapModal from './RouteMapModal.vue'

const props = defineProps({
  trip: Object,
  overviewStops: Array,
  title: { type: String, default: '行程地图' },
  selectable: Boolean
})
defineEmits(['station'])
const canvas = ref(null)
const expanded = ref(false)
const tileFailed = ref(false)
const focus = ref(null)
const loading = ref(false)
const rawStops = ref([])
const points = computed(() => rawStops.value.map(mapStop))
const segments = computed(() => routeSegments(props.trip?.routeCode, points.value))
const schematic = computed(() => segments.value.some(section => section.schematic))
const from = computed(() => Math.max(0, points.value.findIndex(stop => stop.id === props.trip?.originStopId)))
const to = computed(() => {
  const index = points.value.findIndex(stop => stop.id === props.trip?.destStopId)
  return index < 0 ? points.value.length - 1 : index
})
const passing = computed(() => segments.value.slice(from.value, to.value).flatMap(section => section.via))
const color = computed(() => props.trip?.routeColor || '#215ef5')
const pointLabel = computed(() => {
  if (!focus.value || focus.value.id === props.trip.originStopId) return '上车点'
  return focus.value.id === props.trip.destStopId ? '下车点' : '站点信息'
})
let map, layers, bounds, observer, refreshLabels

watch([() => props.trip?.routeId, () => props.trip?.stops], async ([routeId, stops], _, cleanup) => {
  let cancelled = false
  cleanup(() => { cancelled = true })
  loading.value = Boolean(routeId && !stops)
  rawStops.value = stops || []
  if (!loading.value) return
  const data = await getRouteStopsApi(routeId).catch(() => null)
  if (!cancelled) {
    rawStops.value = data?.stops || []
    loading.value = false
  }
}, { immediate: true })

function outside(index) {
  return index < from.value || index > to.value
}

function locate(place) {
  locatePlace(map, place, points.value)
}

function focusStop(stop) {
  map.closePopup()
  focus.value = stop
  if (stop.latitude != null && stop.longitude != null) {
    map.panInside([stop.latitude, stop.longitude], { padding: [32, 45], animate: false })
  }
}

function fit() {
  map.closePopup()
  if (bounds?.isValid()) map.fitBounds(bounds, { paddingTopLeft: [42, 78], paddingBottomRight: [45, 50], maxZoom: 17, animate: false })
  else map.setView(HIST_CAMPUS_CENTER, 15)
}

function draw() {
  if (!map) return
  map.closePopup()
  layers.clearLayers()
  const trip = props.trip
  const nextBounds = drawRoads(layers, segments.value, color.value, from.value, to.value)
  for (const stop of (props.overviewStops || []).map(mapStop)) {
    if (stop.latitude != null && stop.longitude != null) nextBounds.extend([stop.latitude, stop.longitude])
  }
  points.value.forEach((stop, index) => {
    if (stop.latitude == null || stop.longitude == null) return
    const position = [stop.latitude, stop.longitude]
    nextBounds.extend(position)
    const start = stop.id === trip.originStopId
    const end = stop.id === trip.destStopId
    const marker = L.circleMarker(position, {
      radius: start || end ? 10 : 6, weight: 3, color: 'white', fillOpacity: 1,
      fillColor: end ? '#e7772e' : outside(index) ? '#99a9bf' : color.value
    }).addTo(layers)
    const label = document.createElement('span')
    label.textContent = (start ? '起 · ' : end ? '终 · ' : '') + stop.stopName.replace(/^(东|西)校区/, '')
    marker.bindTooltip(label, stopTooltip(stop))
    marker.on('click', () => focusStop(stop))
  })
  const needsFit = !bounds?.isValid() || !nextBounds.isValid() || !map.getBounds().contains(nextBounds)
    || (!props.overviewStops && !bounds.equals(nextBounds))
  bounds = nextBounds
  if (needsFit) fit()
  refreshLabels()
}

watch([points, () => props.overviewStops, () => props.trip?.routeCode, color,
  () => props.trip?.originStopId, () => props.trip?.destStopId], () => {
  focus.value = points.value.find(stop => stop.id === props.trip?.originStopId)
  draw()
}, { immediate: true })

onMounted(() => {
  map = L.map(canvas.value, {
    zoomControl: false, zoomAnimation: false, zoomSnap: 0.25, scrollWheelZoom: false
  }).setView(HIST_CAMPUS_CENTER, 15)
  L.control.zoom({ position: 'topright', zoomInTitle: '放大', zoomOutTitle: '缩小' }).addTo(map)
  createAmapStreetLayer(() => { tileFailed.value = true }).addTo(map)
  refreshLabels = attachCampusLandmarks(map, () => points.value)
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
.stations b { display: block; margin-top: 5px; font-size: 15px; line-height: 1.4; }
.passing { display: flex; align-items: center; flex-wrap: wrap; gap: 4px 9px; margin-top: 10px; color: var(--text-muted); font-size: 12px; }
.passing span { background: var(--bg-subtle); border-radius: 5px; padding: 2px 6px; }
.passing button { border: none; padding: 2px 0; background: none; font: inherit; color: var(--text-secondary); cursor: pointer; }
.passing button::before { content: ''; display: inline-block; border: 2px solid var(--route-color); border-radius: 50%; width: 8px; height: 8px; margin-right: 4px; }
.passing button:hover { color: var(--route-color); text-decoration: underline; }
.tip { display: flex; gap: 10px; margin-top: 14px; padding: 14px; border-radius: 10px; background: var(--bg-canvas); font-size: 13px; }
.tip .el-icon { color: var(--brand-primary); font-size: 18px; }
.deadline { display: inline-block; margin-left: 10px; color: var(--text-muted); }
.tip p { margin: 4px 0 0; }
.set-stop { margin-top: 6px; }
</style>
