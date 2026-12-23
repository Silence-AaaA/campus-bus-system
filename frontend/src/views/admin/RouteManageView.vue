<template>
  <div>
    <div class="page-header">
      <div class="page-title-group">
        <h2 class="page-title">线路管理</h2>
        <p class="page-subtitle">维护校内班车线路与途经站点。</p>
      </div>
      <el-button type="primary" @click="openRouteDialog()">
        <el-icon><Plus /></el-icon>
        <span>新增线路</span>
      </el-button>
    </div>

    <div class="filter-bar">
      <el-input
        v-model="query.keyword"
        placeholder="搜索编码 / 名称 / 校区"
        clearable
        style="width: 240px;"
        @keyup.enter="handleSearch"
      >
        <template #prefix>
          <el-icon><Search /></el-icon>
        </template>
      </el-input>
      <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 150px;">
        <el-option label="已启用" :value="1" />
        <el-option label="已停用" :value="0" />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="handleReset">重置</el-button>
    </div>

    <div class="table-card">
      <el-table v-loading="loading" :data="rows">
        <el-table-column label="编码" width="96">
          <template #default="{ row }">
            <span class="route-code-pill soft">{{ row.routeCode }}</span>
          </template>
        </el-table-column>
        <el-table-column label="线路名称" min-width="170">
          <template #default="{ row }">
            <strong class="route-name-txt">{{ row.routeName }}</strong>
          </template>
        </el-table-column>
        <el-table-column label="区间" min-width="175">
          <template #default="{ row }">
            <span class="campus-pair">
              <span>{{ row.originCampus }}</span>
              <span class="pair-arrow">→</span>
              <span>{{ row.destCampus }}</span>
            </span>
          </template>
        </el-table-column>
        <el-table-column label="预计车程" width="108" align="right">
          <template #default="{ row }">
            <span class="mono-num">{{ row.durationMin }} 分钟</span>
          </template>
        </el-table-column>
        <el-table-column label="参考票价" width="105" align="right">
          <template #default="{ row }">
            <span class="mono-num price-txt">{{ formatMoney(row.basePrice) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="站点数" width="84" align="center">
          <template #default="{ row }">
            <span class="mono-num stop-count-pill">{{ row.stopCount }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="112" align="center">
          <template #default="{ row }">
            <span class="flat-badge" :class="row.status === 1 ? 'success' : 'neutral'">
              {{ row.status === 1 ? '已启用' : '已停用' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="198" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openStopsDrawer(row)">站点与地图</el-button>
            <el-button link type="primary" @click="openRouteDialog(row)">编辑</el-button>
            <el-dropdown class="row-menu" trigger="click">
              <el-button link type="primary">更多</el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item @click="openPreviewMap(row)">预览线路</el-dropdown-item>
                  <el-dropdown-item @click="toggleStatus(row)">{{ row.status === 1 ? '停用线路' : '启用线路' }}</el-dropdown-item>
                  <el-dropdown-item @click="removeRoute(row)">删除线路</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-bar">
        <el-pagination
          v-model:current-page="query.pageNum"
          v-model:page-size="query.pageSize"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @current-change="loadData"
          @size-change="handleSizeChange"
        />
      </div>
    </div>

    <!-- 新增/编辑线路弹窗 -->
    <el-dialog
      v-model="routeDialog.visible"
      :title="routeDialog.id ? '编辑线路' : '新增线路'"
      width="490px"
      destroy-on-close
    >
      <el-form ref="routeFormRef" :model="routeDialog.form" :rules="routeRules" label-width="96px">
        <el-form-item label="线路编码" prop="routeCode">
          <el-input v-model="routeDialog.form.routeCode" placeholder="如 R005" maxlength="20" />
        </el-form-item>
        <el-form-item label="线路名称" prop="routeName">
          <el-input v-model="routeDialog.form.routeName" placeholder="如 西校区西南门—东校区弘德楼" maxlength="64" />
        </el-form-item>
        <el-form-item label="起点校区" prop="originCampus">
          <el-input v-model="routeDialog.form.originCampus" placeholder="如 西校区西南门" maxlength="32" />
        </el-form-item>
        <el-form-item label="终点校区" prop="destCampus">
          <el-input v-model="routeDialog.form.destCampus" placeholder="如 东校区弘德楼" maxlength="32" />
        </el-form-item>
        <el-form-item label="预计车程" prop="durationMin">
          <el-input-number v-model="routeDialog.form.durationMin" :min="1" :max="600" style="width: 100%;" />
        </el-form-item>
        <el-form-item label="参考票价" prop="basePrice">
          <el-input-number v-model="routeDialog.form.basePrice" :min="0" :precision="2" :step="0.5" style="width: 100%;" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="routeDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="routeDialog.submitting" @click="submitRoute">保存</el-button>
      </template>
    </el-dialog>

    <!-- 站点与高德地图点选抽屉 -->
    <el-drawer
      v-model="drawer.visible"
      :title="`站点与地图管理 · ${drawer.route?.routeCode || ''} ${drawer.route?.routeName || ''}`"
      size="90%"
      destroy-on-close
      @opened="onDrawerOpened"
      @closed="destroyPickerMap"
    >
      <div v-if="drawer.tileFailed" class="flat-alert warning" style="margin-bottom: 14px;">
        地图瓦片加载失败，可直接在右侧输入经纬度维护站点。
      </div>

      <div class="drawer-grid">
        <div class="picker-map-card">
          <div class="picker-map-head">
            <span class="map-head-title">地图选点</span>
            <span class="flat-badge info no-dot mono-num">车程上限 {{ drawer.route?.durationMin }} 分钟</span>
          </div>
          <div ref="pickerMapEl" class="picker-map-canvas"></div>
        </div>

        <div class="stops-side">
          <div class="flat-card" style="margin-bottom: 14px;">
            <div class="side-head">
              <strong>{{ stopForm.id ? '编辑站点' : '新增站点' }}</strong>
              <el-button v-if="stopForm.id" link type="primary" @click="resetStopForm">切换为新增</el-button>
            </div>
            <el-form ref="stopFormRef" :model="stopForm" :rules="stopRules" label-width="88px" size="small">
              <div class="two-col">
                <el-form-item label="顺序号" prop="stopOrder">
                  <el-input-number v-model="stopForm.stopOrder" :min="1" style="width: 100%;" />
                </el-form-item>
                <el-form-item label="站点类型" prop="stopType">
                  <el-select v-model="stopForm.stopType" style="width: 100%;">
                    <el-option label="起点 (START)" value="START" />
                    <el-option label="途经 (WAYPOINT)" value="WAYPOINT" />
                    <el-option label="终点 (END)" value="END" />
                  </el-select>
                </el-form-item>
              </div>
              <el-form-item label="站点名称" prop="stopName">
                <el-input v-model="stopForm.stopName" maxlength="64" placeholder="如 东校区弘德楼" />
              </el-form-item>
              <div class="two-col">
                <el-form-item label="经度" prop="longitude">
                  <el-input-number v-model="stopForm.longitude" :min="-180" :max="180" :precision="6" :step="0.0001" style="width: 100%;" />
                </el-form-item>
                <el-form-item label="纬度" prop="latitude">
                  <el-input-number v-model="stopForm.latitude" :min="-90" :max="90" :precision="6" :step="0.0001" style="width: 100%;" />
                </el-form-item>
              </div>
              <div class="two-col">
                <el-form-item label="预计分钟" prop="arriveOffsetMin">
                  <el-input-number v-model="stopForm.arriveOffsetMin" :min="0" :max="drawer.route?.durationMin || 600" style="width: 100%;" />
                </el-form-item>
                <el-form-item label="候车提示" prop="boardingTip">
                  <el-input v-model="stopForm.boardingTip" maxlength="120" placeholder="可选" />
                </el-form-item>
              </div>
              <div class="stop-form-actions">
                <el-button @click="resetStopForm">重置表单</el-button>
                <el-button type="primary" :loading="stopSubmitting" @click="submitStop">
                  {{ stopForm.id ? '保存修改' : '添加站点' }}
                </el-button>
              </div>
            </el-form>
          </div>

          <div class="flat-card" style="padding: 14px 16px;">
            <div class="side-head" style="margin-bottom: 10px;">
              <strong>已配置站点（{{ drawer.stops.length }} 个）</strong>
            </div>
            <el-table :data="drawer.stops" size="small" max-height="260" @row-click="editStop">
              <el-table-column label="序" prop="stopOrder" width="46" align="center" />
              <el-table-column label="站点名称" prop="stopName" min-width="120" />
              <el-table-column label="类型" width="76" align="center">
                <template #default="{ row }">
                  <span class="flat-badge no-dot" :class="row.stopType === 'START' ? 'success' : row.stopType === 'END' ? 'danger' : 'info'">
                    {{ STOP_TYPE_META[row.stopType]?.label || row.stopType }}
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="偏移" width="66" align="right">
                <template #default="{ row }">
                  <span class="mono-num">+{{ row.arriveOffsetMin }}m</span>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="96" align="center">
                <template #default="{ row }">
                  <el-button link type="primary" size="small" @click.stop="editStop(row)">编辑</el-button>
                  <el-button link type="danger" size="small" @click.stop="removeStop(row)">删</el-button>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </div>
      </div>
    </el-drawer>

    <RouteMapModal v-model:visible="previewMap.visible" :route-id="previewMap.routeId" />
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import L from 'leaflet'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Search } from '@element-plus/icons-vue'
import { getRouteStopsApi } from '@/api/common'
import {
  createRouteApi,
  createStopApi,
  deleteRouteApi,
  deleteStopApi,
  getAdminRoutesApi,
  updateRouteApi,
  updateRouteStatusApi,
  updateStopApi
} from '@/api/admin'
import { formatMoney, STOP_TYPE_META } from '@/utils/format'
import { attachCampusLandmarks, createAmapStreetLayer, HIST_CAMPUS_CENTER, resolveRoutePolyline } from '@/utils/mapTiles'
import RouteMapModal from '@/components/RouteMapModal.vue'

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const query = reactive({
  keyword: '',
  status: null,
  pageNum: 1,
  pageSize: 10
})

const routeFormRef = ref(null)
const routeDialog = reactive({
  visible: false,
  submitting: false,
  id: null,
  form: {
    routeCode: '',
    routeName: '',
    originCampus: '',
    destCampus: '',
    durationMin: 40,
    basePrice: 0
  }
})

const routeRules = {
  routeCode: [{ required: true, message: '请输入线路编码', trigger: 'blur' }],
  routeName: [{ required: true, message: '请输入线路名称', trigger: 'blur' }],
  originCampus: [{ required: true, message: '请输入起点校区', trigger: 'blur' }],
  destCampus: [
    { required: true, message: '请输入终点校区', trigger: 'blur' },
    {
      validator: (_r, val, cb) => {
        if (val && val.trim() === routeDialog.form.originCampus.trim()) {
          cb(new Error('终点校区不能与起点校区相同'))
        } else {
          cb()
        }
      },
      trigger: 'blur'
    }
  ],
  durationMin: [{ required: true, message: '请输入预计车程', trigger: 'change' }],
  basePrice: [{ required: true, message: '请输入参考票价', trigger: 'change' }]
}

const previewMap = reactive({
  visible: false,
  routeId: null
})

const drawer = reactive({
  visible: false,
  route: null,
  stops: [],
  tileFailed: false
})

const pickerMapEl = ref(null)
const stopFormRef = ref(null)
const stopSubmitting = ref(false)
const stopForm = reactive({
  id: null,
  stopOrder: 1,
  stopName: '',
  stopType: 'WAYPOINT',
  longitude: 113.938444,
  latitude: 35.280477,
  arriveOffsetMin: 0,
  boardingTip: ''
})

const stopRules = {
  stopOrder: [{ required: true, message: '必填', trigger: 'change' }],
  stopType: [{ required: true, message: '必填', trigger: 'change' }],
  stopName: [{ required: true, message: '请输入站点名称', trigger: 'blur' }],
  longitude: [{ required: true, message: '必填', trigger: 'change' }],
  latitude: [{ required: true, message: '必填', trigger: 'change' }],
  arriveOffsetMin: [{ required: true, message: '必填', trigger: 'change' }]
}

let pickerMap = null
let previewMarker = null
let stopLayerGroup = null
let tileErrors = 0

async function loadData() {
  loading.value = true
  try {
    const res = await getAdminRoutesApi({
      keyword: query.keyword.trim() || undefined,
      status: query.status ?? undefined,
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
  loadData()
}
function handleSizeChange() {
  query.pageNum = 1
  loadData()
}
function handleReset() {
  query.keyword = ''
  query.status = null
  query.pageNum = 1
  loadData()
}

function openRouteDialog(row = null) {
  if (row) {
    routeDialog.id = row.id
    Object.assign(routeDialog.form, {
      routeCode: row.routeCode,
      routeName: row.routeName,
      originCampus: row.originCampus,
      destCampus: row.destCampus,
      durationMin: row.durationMin,
      basePrice: Number(row.basePrice)
    })
  } else {
    routeDialog.id = null
    Object.assign(routeDialog.form, {
      routeCode: '',
      routeName: '',
      originCampus: '',
      destCampus: '',
      durationMin: 40,
      basePrice: 0
    })
  }
  routeDialog.visible = true
}

async function submitRoute() {
  if (!routeFormRef.value) return
  const valid = await routeFormRef.value.validate().catch(() => false)
  if (!valid) return
  routeDialog.submitting = true
  try {
    const payload = {
      ...routeDialog.form,
      routeCode: routeDialog.form.routeCode.trim(),
      routeName: routeDialog.form.routeName.trim(),
      originCampus: routeDialog.form.originCampus.trim(),
      destCampus: routeDialog.form.destCampus.trim()
    }
    if (routeDialog.id) {
      await updateRouteApi(routeDialog.id, payload)
      ElMessage.success('线路已更新')
    } else {
      await createRouteApi(payload)
      ElMessage.success('线路已新增，请配置站点后启用')
    }
    routeDialog.visible = false
    await loadData()
  } finally {
    routeDialog.submitting = false
  }
}

async function toggleStatus(row) {
  const next = row.status === 1 ? 0 : 1
  const text = next === 1 ? '启用' : '停用'
  await ElMessageBox.confirm(`确认${text}线路「${row.routeName}」？`, '提示', { type: 'warning' })
  await updateRouteStatusApi(row.id, next)
  ElMessage.success(`线路已${text}`)
  await loadData()
}

async function removeRoute(row) {
  await ElMessageBox.confirm(`确认软删除线路「${row.routeName}」？仅无未删除班次的线路允许删除。`, '删除确认', {
    type: 'warning'
  })
  await deleteRouteApi(row.id)
  ElMessage.success('线路已删除')
  await loadData()
}

function openPreviewMap(row) {
  previewMap.routeId = row.id
  previewMap.visible = true
}

async function openStopsDrawer(row) {
  drawer.route = row
  drawer.stops = []
  drawer.tileFailed = false
  drawer.visible = true
  await reloadStops()
  resetStopForm()
}

async function reloadStops() {
  if (!drawer.route) return
  const data = await getRouteStopsApi(drawer.route.id)
  drawer.stops = Array.isArray(data?.stops) ? data.stops : []
  renderPickerMarkers()
}

function onDrawerOpened() {
  tileErrors = 0
  initPickerMap()
}

function initPickerMap() {
  destroyPickerMap()
  if (!pickerMapEl.value) return
  pickerMap = L.map(pickerMapEl.value, {
    center: HIST_CAMPUS_CENTER,
    zoom: 16,
    maxZoom: 19,
    minZoom: 11
  })
  createAmapStreetLayer(() => {
    tileErrors += 1
    if (tileErrors >= 2) drawer.tileFailed = true
  }).addTo(pickerMap)

  attachCampusLandmarks(pickerMap)

  stopLayerGroup = L.layerGroup().addTo(pickerMap)
  pickerMap.on('click', (e) => {
    const lng = Number(e.latlng.lng.toFixed(6))
    const lat = Number(e.latlng.lat.toFixed(6))
    stopForm.longitude = lng
    stopForm.latitude = lat
    placePreviewMarker(lat, lng)
  })
  renderPickerMarkers()
  setTimeout(() => pickerMap?.invalidateSize(), 150)
}

function placePreviewMarker(lat, lng) {
  if (!pickerMap) return
  if (previewMarker) {
    previewMarker.setLatLng([lat, lng])
    return
  }
  const icon = L.divIcon({
    className: '',
    html: `<div class="stop-div-icon preview">+</div>`,
    iconSize: [28, 28],
    iconAnchor: [14, 14]
  })
  previewMarker = L.marker([lat, lng], { icon }).addTo(pickerMap)
}

function renderPickerMarkers() {
  if (!pickerMap || !stopLayerGroup) return
  stopLayerGroup.clearLayers()
  const latLngs = []
  for (const s of drawer.stops) {
    const lat = Number(s.latitude)
    const lng = Number(s.longitude)
    if (Number.isNaN(lat) || Number.isNaN(lng)) continue
    const pt = [lat, lng]
    latLngs.push(pt)
    const cls = STOP_TYPE_META[s.stopType]?.className || 'waypoint'
    const icon = L.divIcon({
      className: '',
      html: `<div class="stop-div-icon ${cls}">${s.stopOrder}</div>`,
      iconSize: [28, 28],
      iconAnchor: [14, 14]
    })
    L.marker(pt, { icon }).bindTooltip(`${s.stopOrder}. ${s.stopName}`, {
      permanent: true,
      direction: 'top',
      offset: [0, -10],
      className: 'stop-name-tooltip'
    }).addTo(stopLayerGroup)
  }
  if (latLngs.length >= 2) {
    const roadPath = resolveRoutePolyline(drawer.route?.routeCode, latLngs)
    L.polyline(roadPath, { color: '#FFFFFF', weight: 8, opacity: 0.92, lineJoin: 'round', lineCap: 'round' }).addTo(stopLayerGroup)
    L.polyline(roadPath, { color: '#215ef5', weight: 4.5, opacity: 0.96, lineJoin: 'round', lineCap: 'round' }).addTo(stopLayerGroup)
    pickerMap.fitBounds(L.latLngBounds(roadPath), { padding: [40, 40], maxZoom: 18 })
  } else if (latLngs.length === 1) {
    pickerMap.setView(latLngs[0], 17)
  }
}

function destroyPickerMap() {
  if (pickerMap) {
    pickerMap.remove()
    pickerMap = null
  }
  previewMarker = null
  stopLayerGroup = null
}

function resetStopForm() {
  const nextOrder = drawer.stops.length > 0
    ? Math.max(...drawer.stops.map((s) => s.stopOrder)) + 1
    : 1
  stopForm.id = null
  stopForm.stopOrder = nextOrder
  stopForm.stopName = ''
  stopForm.stopType = nextOrder === 1 ? 'START' : 'WAYPOINT'
  stopForm.arriveOffsetMin = nextOrder === 1 ? 0 : Math.min(10 * (nextOrder - 1), drawer.route?.durationMin || 0)
  stopForm.boardingTip = ''
  if (previewMarker && pickerMap) {
    pickerMap.removeLayer(previewMarker)
    previewMarker = null
  }
  stopFormRef.value?.clearValidate()
}

function editStop(row) {
  stopForm.id = row.id
  stopForm.stopOrder = row.stopOrder
  stopForm.stopName = row.stopName
  stopForm.stopType = row.stopType
  stopForm.longitude = Number(row.longitude)
  stopForm.latitude = Number(row.latitude)
  stopForm.arriveOffsetMin = row.arriveOffsetMin
  stopForm.boardingTip = row.boardingTip || ''
  placePreviewMarker(stopForm.latitude, stopForm.longitude)
  pickerMap?.setView([stopForm.latitude, stopForm.longitude], Math.max(pickerMap.getZoom(), 14))
}

async function submitStop() {
  if (!stopFormRef.value || !drawer.route) return
  const valid = await stopFormRef.value.validate().catch(() => false)
  if (!valid) return
  stopSubmitting.value = true
  try {
    const payload = {
      stopOrder: stopForm.stopOrder,
      stopName: stopForm.stopName.trim(),
      stopType: stopForm.stopType,
      longitude: stopForm.longitude,
      latitude: stopForm.latitude,
      arriveOffsetMin: stopForm.arriveOffsetMin,
      boardingTip: stopForm.boardingTip ? stopForm.boardingTip.trim() : null
    }
    if (stopForm.id) {
      await updateStopApi(drawer.route.id, stopForm.id, payload)
      ElMessage.success('站点已更新')
    } else {
      await createStopApi(drawer.route.id, payload)
      ElMessage.success('站点已添加')
    }
    await reloadStops()
    await loadData()
    resetStopForm()
  } finally {
    stopSubmitting.value = false
  }
}

async function removeStop(row) {
  await ElMessageBox.confirm(`确认删除站点「${row.stopName}」？`, '删除站点', { type: 'warning' })
  await deleteStopApi(drawer.route.id, row.id)
  ElMessage.success('站点已删除')
  await reloadStops()
  await loadData()
  if (stopForm.id === row.id) resetStopForm()
}

onMounted(loadData)
</script>

<style scoped>
.route-name-txt {
  color: var(--text-primary);
  font-weight: 600;
}

.campus-pair {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--text-secondary);
}

.pair-arrow {
  color: var(--accent-amber);
  font-weight: 700;
}

.price-txt {
  font-weight: 700;
  color: var(--brand-blue);
}

.stop-count-pill {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 26px;
  padding: 1px 8px;
  border-radius: var(--radius-pill);
  background-color: var(--bg-subtle);
  color: var(--text-secondary);
  font-size: 12.5px;
  font-weight: 600;
}

.drawer-grid {
  display: grid;
  grid-template-columns: 1.15fr 1fr;
  gap: 18px;
  min-height: 550px;
}

.picker-map-card {
  display: flex;
  flex-direction: column;
  border: 1px solid var(--border-color);
  border-radius: var(--radius-md);
  overflow: hidden;
  background-color: #e9eef8;
  box-shadow: var(--shadow-xs);
}

.picker-map-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  padding: 12px 16px;
  background-color: var(--bg-surface);
  border-bottom: 1px solid var(--border-color);
}

.map-head-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
}

.picker-map-canvas {
  flex: 1;
  min-height: 500px;
}

.stops-side {
  display: flex;
  flex-direction: column;
}

.side-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}

.hint-txt {
  font-size: 12px;
  color: var(--text-muted);
}

.two-col {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.stop-form-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding-top: 4px;
}
</style>
