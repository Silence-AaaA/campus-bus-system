import L from 'leaflet'
import { campusPlaces } from './campusPlaces'

export const HIST_CAMPUS_CENTER = [35.2798, 113.9406]
const placesByPriority = [...campusPlaces].sort((first, second) => first.zoom - second.zoom)

export function createAmapStreetLayer(onTileError) {
  const layer = L.tileLayer(
    'https://webrd0{s}.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scl={scale}&style=8&x={x}&y={y}&z={z}',
    {
      scale: tile => tile.z >= 17 ? 1 : 2,
      subdomains: ['1', '2', '3', '4'],
      maxNativeZoom: 18,
      maxZoom: 19,
      minZoom: 11,
      crossOrigin: true,
      attribution: '高德地图'
    }
  )
  layer.on('tileerror', onTileError)
  return layer
}

export function stopTooltip(stop) {
  const below = /西南门|校医院|弘德楼|食品学院|综合训练馆/.test(stop.stopName)
  return { permanent: true, direction: below ? 'bottom' : 'top', offset: [0, below ? 11 : -11], className: 'stop-name-tooltip' }
}

export function attachCampusLandmarks(map, getStops) {
  const layer = L.layerGroup().addTo(map)
  function refresh() {
    layer.clearLayers()
    const zoom = Math.round(map.getZoom())
    if (zoom < 14 || zoom >= 17) return
    const taken = []
    const reserve = (point, size) => taken.push(new L.Bounds(point.subtract(size), point.add(size)))
    const stops = getStops()
    for (const stop of stops) {
      if (stop.latitude == null || stop.longitude == null) continue
      const point = map.project([stop.latitude, stop.longitude])
      reserve(point, [12, 12])
      reserve(point.add([0, stopTooltip(stop).direction === 'bottom' ? 28 : -28]), [44, 13])
    }
    const roads = []
    map.eachLayer(line => {
      if (!(line instanceof L.Polyline) || line.options.color === 'white') return
      let previous
      for (const coord of line.getLatLngs()) {
        const point = map.project(coord)
        if (previous) roads.push([previous, point])
        previous = point
      }
    })
    for (const place of placesByPriority) {
      if (zoom < 15 && place.zoom > 15) continue
      if (stops.some(stop => stop.stopName.includes(place.name))) continue
      const anchor = map.project(place)
      const text = place.name.replace('号教学楼', '教').replace('号宿舍楼区', '号宿舍区').replace('号宿舍楼', '号宿舍').replace('学生餐厅', '餐厅')
      const halfSize = [text.length * 6 + 4, 10]
      const offset = [0, -12, 12].find(shift => {
        const point = anchor.add([0, shift])
        const area = new L.Bounds(point.subtract(halfSize), point.add(halfSize))
        return !taken.some(box => box.intersects(area)) && !roads.some(([start, end]) => L.LineUtil.clipSegment(start, end, area))
      })
      if (offset == null) continue
      reserve(anchor.add([0, offset]), halfSize)
      const label = document.createElement('span')
      label.className = 'campus-landmark'
      label.dataset.type = place.type
      label.textContent = text
      const icon = L.divIcon({ className: 'campus-landmark-wrap', html: label, iconSize: [0, 0], iconAnchor: [0, -offset] })
      L.marker(place, { icon, interactive: false, keyboard: false, zIndexOffset: -500 }).addTo(layer)
    }
  }
  map.on('zoomend', refresh)
  refresh()
  return refresh
}

export function drawRoads(layer, segments, color, from = 0, to = segments.length) {
  const bounds = L.latLngBounds([])
  segments.forEach(({ points, via, schematic }, index) => {
    points.forEach(point => bounds.extend(point))
    if (points.length < 2) return
    const active = index >= from && index < to
    const style = { interactive: false, smoothFactor: 0.3 }
    const lineColor = active ? color : '#94a3b8'
    L.polyline(points, { ...style, color: 'white', weight: 8, opacity: 0.9 }).addTo(layer)
    L.polyline(points, { ...style, color: lineColor, weight: active ? 5 : 4,
      dashArray: schematic ? '2 8' : active ? null : '5 6' }).addTo(layer)
    for (const place of via) {
      L.circleMarker(place, { color: lineColor, weight: 2, radius: 4, fillColor: 'white', fillOpacity: 1 })
        .bindTooltip(`${place.name} · 途经不停靠`, { direction: 'top' }).addTo(layer)
    }
  })
  return bounds
}

export function locatePlace(map, place, stops) {
  const content = document.createElement('div')
  const title = document.createElement('strong')
  title.textContent = place.name
  content.append(title)
  if (!place.type) {
    content.append(' · 途经不停靠')
  } else {
    const nearest = stops.filter(stop => stop.latitude != null && stop.longitude != null)
      .map(stop => ({ name: stop.stopName, distance: map.distance(place, [stop.latitude, stop.longitude]) }))
      .sort((first, second) => first.distance - second.distance)[0]
    if (nearest) {
      const meters = Math.max(10, Math.round(nearest.distance / 10) * 10)
      content.append(document.createElement('br'), `本线最近站：${nearest.name}（直线约 ${meters} 米）`)
    }
  }
  map.setView(place, 18, { animate: false })
  L.popup({ maxWidth: 300 }).setLatLng(place).setContent(content).openOn(map)
}
