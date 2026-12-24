<template>
  <div class="campus-finder">
    <el-autocomplete v-model="query" aria-label="查找校园地点" placeholder="教学楼、宿舍、图书馆"
      :prefix-icon="Search" :debounce="0" :fetch-suggestions="suggest" value-key="name" clearable
      highlight-first-item @select="choose">
      <template #default="{ item }">
        <div class="place"><span>{{ item.name }}</span><small>{{ item.type }}</small></div>
      </template>
    </el-autocomplete>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { Search } from '@element-plus/icons-vue'
import { campusPlaces } from '@/utils/campusPlaces'

const emit = defineEmits(['locate'])
const query = ref('')

function suggest(text, done) {
  const keyword = text.trim().replaceAll('寝室', '宿舍').toLowerCase()
  done(campusPlaces.filter(place => `${place.name} ${place.type} ${place.aliases || ''}`.toLowerCase().includes(keyword)))
}

function choose(place) {
  query.value = ''
  emit('locate', place)
}
</script>

<style scoped>
.campus-finder { position: absolute; z-index: 500; top: 12px; left: 12px; width: min(205px, 72%); box-shadow: var(--shadow-sm); border-radius: 8px; }
.campus-finder :deep(.el-autocomplete) { width: 100%; }
.campus-finder :deep(input) { font-size: 13px; }
.place { display: flex; align-items: center; justify-content: space-between; gap: 6px; }
.place small { color: var(--text-muted); }
</style>
