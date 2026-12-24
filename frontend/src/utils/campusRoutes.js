const gate = [35.27994, 113.93155]
const hospital = [35.28048, 113.93198, '校医院']
const zero = [35.28202, 113.93585]
const canteen = [35.28026, 113.93673, '第一餐厅']
const gym = [35.27925, 113.93793, '综合训练馆']
const library = [35.27896, 113.94205]
const food = [35.27805, 113.94339]
const college = [35.27761, 113.94577]
const dorm = [35.28030, 113.95006]

const roadside = {
  西校区西南门: [[35.27995, 113.93135], gate],
  西校区校医院: [[35.28048, 113.93142], hospital],
  西校区零号楼: [[35.28215, 113.93610], zero],
  西校区第一餐厅: [[35.28062, 113.93668], canteen],
  西校区综合训练馆: [[35.27928, 113.93770], gym],
  西校区图书馆: [[35.27848, 113.94182], library],
  西校区食品学院: [[35.27825, 113.94352], food],
  东校区弘德楼: [[35.27722, 113.94595], college],
  东校区明德苑: [[35.28048, 113.95015], dorm]
}

const toHospital = [gate, [35.27994, 113.93198], hospital]
const hospitalRoad = [
  [35.28062, 113.93205], [35.28101, 113.93252], [35.28110, 113.93270],
  [35.28115, 113.93290], [35.28117, 113.93315], [35.28112, 113.93343],
  [35.28088, 113.93409], [35.28078, 113.93436]
]
const toZero = [
  ...toHospital, ...hospitalRoad, [35.28146, 113.93436], [35.28145, 113.93411],
  [35.28201, 113.93408, '西门'], [35.28204, 113.93431], [35.28198, 113.93437],
  [35.28195, 113.93447], [35.28198, 113.93454], [35.28202, 113.93458],
  [35.28202, 113.93532], [35.28194, 113.93534], [35.28191, 113.93544],
  [35.28194, 113.93552], [35.28202, 113.93558], zero
]
const toCanteen = [...hospitalRoad, [35.28026, 113.93530], canteen]
const toGym = [[35.28026, 113.93794], gym]
const futureRoad = [[35.27895, 113.93793], [35.27895, 113.93986], [35.27896, 113.94151]]
const toLibrary = [
  zero, [35.28181, 113.93592], [35.28142, 113.93640], [35.28116, 113.93661],
  [35.28109, 113.93653], [35.28100, 113.93650], [35.28088, 113.93653],
  [35.28082, 113.93662], [35.28079, 113.93673, '第一餐厅'], [35.28081, 113.93711],
  [35.28026, 113.93711], ...toGym, ...futureRoad, library
]
const toFood = [
  ...futureRoad, [35.27749, 113.94151], [35.27749, 113.94202, '启智广场南侧'],
  [35.27749, 113.94338], food
]
const crossing = [
  [35.27896, 113.94338], [35.27896, 113.94458], [35.27890, 113.94478],
  [35.27879, 113.94503, '东明大道口'], [35.27869, 113.94525], [35.27863, 113.94540]
]
const toCollege = [
  ...crossing, [35.27802, 113.94483], [35.27796, 113.94498], [35.27787, 113.94505],
  [35.27764, 113.94507], [35.27760, 113.94512], college
]
const toDorm = [
  ...crossing, [35.27877, 113.94551], [35.27879, 113.94644], [35.27887, 113.94661],
  [35.27895, 113.94666], [35.27889, 113.94876, '网球场南侧'], [35.27885, 113.94892],
  [35.27910, 113.94914], [35.27960, 113.94959], [35.28015, 113.94999], dorm
]

const routes = {
  R001: [toZero, toLibrary, [library, ...toCollege]],
  R002: [[food, ...toCollege].reverse(), [gym, ...toFood].reverse(), [...toHospital, ...toCanteen, ...toGym].reverse()],
  R003: [[food, ...toDorm].reverse(), [canteen, ...toGym, ...toFood].reverse(), [hospital, ...toCanteen].reverse()]
}

function matches(stop, position) {
  return Number(stop.latitude) === position[0] && Number(stop.longitude) === position[1]
}

export function mapStop(stop) {
  const pair = roadside[stop.stopName]
  if (!Array.isArray(pair) || !matches(stop, pair[0])) return stop
  return { ...stop, latitude: pair[1][0], longitude: pair[1][1] }
}

export function routeSegments(code, stops) {
  return stops.slice(1).map((end, index) => {
    const start = stops[index]
    const path = routes[code]?.find?.(segment => matches(start, segment[0]) && matches(end, segment.at(-1)))
    if (!path) {
      const coords = [start, end].filter(stop => stop.latitude != null && stop.longitude != null)
      return { schematic: true, points: coords.map(stop => [stop.latitude, stop.longitude]), via: [] }
    }
    const via = path.slice(1, -1).filter(point => point[2]).map(([lat, lng, name]) => ({ lat, lng, name }))
    return { points: path.map(([lat, lng]) => [lat, lng]), via }
  })
}
