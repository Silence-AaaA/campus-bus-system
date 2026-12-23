<template>
  <div>
    <div class="page-header">
      <div class="page-title-group">
        <h2 class="page-title">个人中心</h2>
        <p class="page-subtitle">管理个人资料与登录密码。</p>
      </div>
    </div>

    <!-- 身份摘要横幅 -->
    <section class="identity-banner transit-enter">
      <div class="id-avatar">{{ avatarChar }}</div>
      <div class="id-main">
        <div class="id-name-row">
          <strong class="id-name">{{ auth.user?.name || '乘客' }}</strong>
          <span class="id-role-pill">{{ identityLabel }}</span>
        </div>
        <div class="id-sub mono-num">
          <span>学号/工号：{{ auth.user?.account || '-' }}</span>
          <span v-if="auth.user?.phone" class="id-sep">·</span>
          <span v-if="auth.user?.phone">手机：{{ auth.user?.phone }}</span>
          <span v-if="auth.user?.email" class="id-sep">·</span>
          <span v-if="auth.user?.email">邮箱：{{ auth.user?.email }}</span>
        </div>
      </div>
      <div class="id-deco mono-num" aria-hidden="true">CAMPUS PASS</div>
    </section>

    <div class="profile-grid">
      <section class="flat-card">
        <h3 class="card-section-title">
          <el-icon class="sec-icon"><User /></el-icon>
          <span>基本资料</span>
        </h3>
        <el-form ref="profileRef" :model="profileForm" :rules="profileRules" label-width="96px">
          <el-form-item label="学号 / 工号">
            <el-input :model-value="auth.user?.account" disabled class="mono-num" />
          </el-form-item>
          <el-form-item label="身份类型">
            <el-input :model-value="identityLabel" disabled />
          </el-form-item>
          <el-form-item label="QQ 邮箱">
            <el-input :model-value="auth.user?.email || '未绑定'" disabled class="mono-num" />
          </el-form-item>
          <el-form-item label="真实姓名" prop="name">
            <el-input v-model="profileForm.name" maxlength="32" placeholder="请输入真实姓名" />
          </el-form-item>
          <el-form-item label="性别" prop="gender">
            <el-radio-group v-model="profileForm.gender">
              <el-radio :value="1">男</el-radio>
              <el-radio :value="2">女</el-radio>
              <el-radio :value="0">保密</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="手机号" prop="phone">
            <el-input v-model="profileForm.phone" maxlength="11" placeholder="请输入 11 位手机号" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="savingProfile" @click="handleSaveProfile">
              保存资料
            </el-button>
          </el-form-item>
        </el-form>
      </section>

      <section class="flat-card">
        <h3 class="card-section-title">
          <el-icon class="sec-icon amber"><Lock /></el-icon>
          <span>账号安全 · 修改密码</span>
        </h3>
        <el-form ref="pwdRef" :model="pwdForm" :rules="pwdRules" label-width="96px">
          <el-form-item label="原密码" prop="oldPassword">
            <el-input v-model="pwdForm.oldPassword" type="password" show-password placeholder="请输入原密码" />
          </el-form-item>
          <el-form-item label="新密码" prop="newPassword">
            <el-input v-model="pwdForm.newPassword" type="password" show-password placeholder="6-64 位新密码" />
          </el-form-item>
          <el-form-item label="确认新密码" prop="confirmPassword">
            <el-input v-model="pwdForm.confirmPassword" type="password" show-password placeholder="请再次输入新密码" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="savingPwd" @click="handleSavePassword">
              更新密码
            </el-button>
          </el-form-item>
        </el-form>
      </section>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Lock, User } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { changePasswordApi, updateProfileApi } from '@/api/passenger'
import { IDENTITY_MAP } from '@/utils/format'

const auth = useAuthStore()
const profileRef = ref(null)
const pwdRef = ref(null)
const savingProfile = ref(false)
const savingPwd = ref(false)

const profileForm = reactive({
  name: '',
  gender: 0,
  phone: ''
})

const pwdForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})

const identityLabel = computed(() => IDENTITY_MAP[auth.user?.identityType] || '-')
const avatarChar = computed(() => (auth.user?.name || '乘').trim().slice(0, 1))

const profileRules = {
  name: [{ required: true, message: '请输入真实姓名', trigger: 'blur' }],
  phone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    { pattern: /^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }
  ]
}

const pwdRules = {
  oldPassword: [
    { required: true, message: '请输入原密码', trigger: 'blur' },
    { min: 6, max: 64, message: '长度须为 6-64 位', trigger: 'blur' }
  ],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 64, message: '长度须为 6-64 位', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请确认新密码', trigger: 'blur' },
    {
      validator: (_rule, val, cb) => {
        if (val !== pwdForm.newPassword) {
          cb(new Error('两次输入的新密码不一致'))
        } else {
          cb()
        }
      },
      trigger: 'blur'
    }
  ]
}

function syncProfile() {
  profileForm.name = auth.user?.name || ''
  profileForm.gender = auth.user?.gender ?? 0
  profileForm.phone = auth.user?.phone || ''
}

async function handleSaveProfile() {
  if (!profileRef.value) return
  const valid = await profileRef.value.validate().catch(() => false)
  if (!valid) return
  savingProfile.value = true
  try {
    const updated = await updateProfileApi({
      name: profileForm.name.trim(),
      gender: profileForm.gender,
      phone: profileForm.phone.trim()
    })
    auth.setUser(updated)
    syncProfile()
    ElMessage.success('个人资料已保存')
  } finally {
    savingProfile.value = false
  }
}

async function handleSavePassword() {
  if (!pwdRef.value) return
  const valid = await pwdRef.value.validate().catch(() => false)
  if (!valid) return
  savingPwd.value = true
  try {
    await changePasswordApi({
      oldPassword: pwdForm.oldPassword.trim(),
      newPassword: pwdForm.newPassword.trim(),
      confirmPassword: pwdForm.confirmPassword.trim()
    })
    ElMessage.success('密码修改成功')
    pwdForm.oldPassword = ''
    pwdForm.newPassword = ''
    pwdForm.confirmPassword = ''
    pwdRef.value.clearValidate()
  } finally {
    savingPwd.value = false
  }
}

onMounted(async () => {
  try {
    await auth.fetchMe()
  } catch {
    // interceptor handles error
  }
  syncProfile()
})
</script>

<style scoped>
.identity-banner {
  position: relative;
  display: flex;
  align-items: center;
  gap: 18px;
  padding: 22px 26px;
  margin-bottom: 20px;
  border-radius: var(--radius-lg);
  background:
    radial-gradient(circle at 92% 20%, rgba(232, 93, 4, 0.22), transparent 36%),
    linear-gradient(135deg, #165B56 0%, #134E4A 58%, #0D3835 100%);
  color: #FFFFFF;
  box-shadow: var(--shadow-md);
  overflow: hidden;
}

.id-avatar {
  width: 58px;
  height: 58px;
  border-radius: 16px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 24px;
  font-weight: 700;
  background: rgba(255, 255, 255, 0.16);
  border: 1.5px solid rgba(255, 255, 255, 0.28);
  flex-shrink: 0;
}

.id-main {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.id-name-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.id-name {
  font-size: 20px;
  font-weight: 700;
}

.id-role-pill {
  padding: 2px 10px;
  border-radius: var(--radius-pill);
  font-size: 11.5px;
  font-weight: 600;
  background-color: var(--accent-amber);
  color: #FFFFFF;
}

.id-sub {
  font-size: 13px;
  color: rgba(230, 245, 242, 0.85);
}

.id-sep {
  margin: 0 8px;
  opacity: 0.6;
}

.id-deco {
  margin-left: auto;
  font-size: 12px;
  letter-spacing: 0.2em;
  color: rgba(255, 255, 255, 0.22);
  font-weight: 700;
}

.profile-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 20px;
}

.card-section-title {
  margin: 0 0 20px;
  padding-bottom: 12px;
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 15.5px;
  font-weight: 700;
  border-bottom: 1px solid var(--divider-color);
  color: var(--text-primary);
}

.sec-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border-radius: 8px;
  background-color: var(--brand-pine-soft);
  color: var(--brand-pine);
  font-size: 15px;
}

.sec-icon.amber {
  background-color: var(--accent-amber-soft);
  color: var(--accent-amber-text);
}

@media (max-width: 900px) {
  .profile-grid {
    grid-template-columns: 1fr;
  }

  .id-deco {
    display: none;
  }
}
</style>
