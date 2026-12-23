import L from 'leaflet'

// 河南科技学院（华兰大道 655 号）西/东校区视觉中心（高德 GCJ-02）
export const HIST_CAMPUS_CENTER = [35.2798, 113.9406]

/**
 * 创建高德 512×512 超清无字标准街道底图
 * 关键说明：
 * - 高德官方只有在 scl=2 时才返回 512×512 高清瓦片（scale=2 参数无效）；
 * - 此时瓦片按同一 (x, y, z) 渲染 4 倍像素塞入 256×256 逻辑格，实现原生 Retina 超清街道与建筑轮廓；
 * - 为避免 scl=1 栅格中文文字发糊及快递/商铺等杂乱干扰，文字改为下方纯矢量 DOM 地标与站点铭牌层。
 */
export function createAmapStreetLayer(onTileError) {
  const layer = L.tileLayer(
    'https://webrd0{s}.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scl=2&style=8&x={x}&y={y}&z={z}',
    {
      subdomains: ['1', '2', '3', '4'],
      tileSize: 256,
      zoomOffset: 0,
      maxNativeZoom: 18,
      maxZoom: 19,
      minZoom: 11,
      crossOrigin: true,
      attribution: '高德地图'
    }
  )
  if (typeof onTileError === 'function') {
    layer.on('tileerror', onTileError)
  }
  return layer
}

/**
 * 河南科技学院（华兰大道 655 号）校园参照地标与主干道（高德 z=17 精确核定 GCJ-02）
 * 使用浏览器原生矢量字体渲染，在任何 2K/4K/Retina 屏幕上均锐利清晰。
 */
export const HIST_LANDMARKS = [
  // 道路名称
  { name: '华兰大道', lat: 35.28238, lng: 113.93195, kind: 'road' },
  { name: '学苑路', lat: 35.28178, lng: 113.93555, kind: 'road' },
  { name: '桃李路', lat: 35.28040, lng: 113.93515, kind: 'road' },
  { name: '勤俭路', lat: 35.27995, lng: 113.93785, kind: 'road' },
  { name: '未来大道', lat: 35.27898, lng: 113.93985, kind: 'road' },
  { name: '东明大道', lat: 35.28120, lng: 113.94575, kind: 'road' },
  { name: '新中大道', lat: 35.27845, lng: 113.93065, kind: 'road' },
  // 校区与核心建筑参照
  { name: '西门', lat: 35.28228, lng: 113.93368, kind: 'gate' },
  { name: '西北门', lat: 35.28365, lng: 113.94142, kind: 'gate' },
  { name: '第六学生餐厅', lat: 35.28162, lng: 113.93342, kind: 'poi' },
  { name: '河南科技学院田径场', lat: 35.28020, lng: 113.94035, kind: 'area' },
  { name: '第三学生餐厅', lat: 35.28168, lng: 113.94048, kind: 'poi' },
  { name: '启智广场', lat: 35.27788, lng: 113.94192, kind: 'poi' },
  { name: '新行政楼', lat: 35.27722, lng: 113.94185, kind: 'poi' },
  { name: '西校区', lat: 35.28115, lng: 113.93845, kind: 'campus' },
  { name: '新东校区', lat: 35.27915, lng: 113.94785, kind: 'campus' },
  { name: '网球场', lat: 35.28055, lng: 113.94885, kind: 'poi' },
  { name: 'B1 栋', lat: 35.27870, lng: 113.94658, kind: 'poi' }
]

/**
 * 在 Leaflet 地图上挂载纯矢量校园地标文字层（z >= 15 显示，缩放更小自动隐藏避免杂乱）
 */
export function attachCampusLandmarks(map, compact = false) {
  const layer = L.layerGroup()
  for (const item of HIST_LANDMARKS) {
    if (compact && !['campus', 'gate', 'poi'].includes(item.kind)) continue
    const icon = L.divIcon({
      className: 'campus-landmark-wrap',
      html: `<span class="campus-landmark ${item.kind}">${item.name}</span>`,
      iconSize: [0, 0],
      iconAnchor: [0, 0]
    })
    L.marker([item.lat, item.lng], {
      icon,
      interactive: false,
      keyboard: false,
      zIndexOffset: -500
    }).addTo(layer)
  }

  const syncVisibility = () => {
    if (map.getZoom() >= 15) {
      if (!map.hasLayer(layer)) layer.addTo(map)
    } else if (map.hasLayer(layer)) {
      map.removeLayer(layer)
    }
  }
  syncVisibility()
  map.on('zoomend', syncVisibility)
  return layer
}

/**
 * 校内线路精确沿路折线（GCJ-02，基于高德 z=17 路网与实图核定的道路拐点）
 * 仅用于地图连线贴合道路，不改变停靠站点；管理员新增线路自动回退为站点直连。
 */
export const ROUTE_ROAD_PATHS = {
  // R001：西校区西南门 → 校医院 → 第六餐厅/西门 → 零号楼 → 第一餐厅 → 勤俭路 → 未来大道 → 图书馆 → 东明大道口 → 东校区弘德楼
  R001: [
    [35.27995, 113.93135],
    [35.28048, 113.93142],
    [35.28102, 113.93245],
    [35.28168, 113.93320],
    [35.28222, 113.93368],
    [35.28222, 113.93610],
    [35.28160, 113.93680],
    [35.28062, 113.93668],
    [35.28062, 113.93772],
    [35.27888, 113.93772],
    [35.27888, 113.94182],
    [35.27848, 113.94182],
    [35.27848, 113.94285],
    [35.27888, 113.94485],
    [35.27888, 113.94700],
    [35.27722, 113.94700],
    [35.27722, 113.94595]
  ],
  // R002：东校区弘德楼 → 东明大道口 → 食品学院 → 启智广场 → 未来大道 → 综合训练馆 → 第一餐厅西 → 西南门
  R002: [
    [35.27722, 113.94595],
    [35.27722, 113.94700],
    [35.27888, 113.94700],
    [35.27888, 113.94485],
    [35.27825, 113.94352],
    [35.27848, 113.94285],
    [35.27790, 113.94192],
    [35.27888, 113.94182],
    [35.27888, 113.93772],
    [35.27928, 113.93770],
    [35.28048, 113.93772],
    [35.28048, 113.93250],
    [35.28048, 113.93142],
    [35.27995, 113.93135]
  ],
  // R003：东校区明德苑 → 网球场南路 → 东明大道口 → 食品学院 → 图书馆 → 未来大道 → 勤俭路 → 第一餐厅 → 桃李路 → 校医院
  R003: [
    [35.28048, 113.95015],
    [35.28048, 113.94895],
    [35.27888, 113.94895],
    [35.27888, 113.94485],
    [35.27825, 113.94352],
    [35.27848, 113.94182],
    [35.27888, 113.94182],
    [35.27888, 113.93772],
    [35.28062, 113.93772],
    [35.28062, 113.93668],
    [35.28048, 113.93300],
    [35.28048, 113.93142]
  ]
}

/**
 * 获取某条线路用于绘制地图折线的坐标序列
 */
export function resolveRoutePolyline(routeCode, stopLatLngs) {
  const custom = ROUTE_ROAD_PATHS[routeCode]
  if (Array.isArray(custom) && custom.length >= 2) {
    return custom
  }
  return stopLatLngs
}
