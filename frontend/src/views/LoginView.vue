<script setup lang="ts">
import { ref, reactive } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import type { ApiError } from '../api/http'

const { t } = useI18n()
const router = useRouter()
const route = useRoute()
const auth = useAuthStore()

const loading = ref(false)
const form = reactive({ username: '', password: '' })
const errorDetail = ref<string | null>(null)

async function onSubmit(): Promise<void> {
  loading.value = true
  errorDetail.value = null
  try {
    await auth.login(form.username.trim(), form.password)
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
    router.push(redirect)
  } catch (error) {
    const apiError = error as ApiError
    errorDetail.value =
      apiError.code === 'INVALID_CREDENTIALS' ? t('login.failed') : t(`errors.${apiError.code}`)
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div
    style="
      height: 100%;
      display: flex;
      align-items: center;
      justify-content: center;
      background: linear-gradient(135deg, #1f2937 0%, #374151 100%);
    "
  >
    <el-card style="width: 380px" shadow="always">
      <h2 style="margin: 0 0 8px">{{ t('login.title') }}</h2>
      <p style="color: #6b7280; margin: 0 0 20px; font-size: 13px">
        {{ t('app.title') }}
      </p>
      <el-form label-position="top" @submit.prevent="onSubmit">
        <el-form-item :label="t('login.username')">
          <el-input v-model="form.username" name="username" autofocus autocomplete="username" />
        </el-form-item>
        <el-form-item :label="t('login.password')">
          <el-input
            v-model="form.password"
            type="password"
            name="password"
            autocomplete="current-password"
            show-password
          />
        </el-form-item>
        <el-alert
          v-if="errorDetail"
          :title="errorDetail"
          type="error"
          show-icon
          :closable="false"
          style="margin-bottom: 16px"
        />
        <el-button type="primary" native-type="submit" :loading="loading" style="width: 100%">
          {{ t('login.submit') }}
        </el-button>
      </el-form>
    </el-card>
  </div>
</template>
