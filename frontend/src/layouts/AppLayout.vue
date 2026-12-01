<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter, useRoute } from 'vue-router'
import { useAuthStore } from '../stores/auth'

const { t } = useI18n()
const router = useRouter()
const route = useRoute()
const auth = useAuthStore()

// Menu items for future phases are hidden until their modules ship.
const visibleMenu = computed(() => [
  { index: '/', label: t('menu.dashboard') },
  { index: '/projects', label: t('menu.projects') },
  { index: '/partners', label: t('menu.partners') },
  ...(auth.isAdmin ? [{ index: '/users', label: t('menu.users') }] : [])
])

function onMenuSelect(index: string): void {
  if (route.path !== index) router.push(index)
}

function signOut(): void {
  auth.logout()
  router.push('/login')
}
</script>

<template>
  <el-container style="height: 100%">
    <el-aside width="220px" style="background: #1f2937">
      <div style="color: #fff; font-weight: 600; padding: 20px 16px; font-size: 15px">
        {{ t('app.title') }}
      </div>
      <el-menu
        :default-active="route.path"
        background-color="#1f2937"
        text-color="#cbd5e1"
        active-text-color="#60a5fa"
        style="border-right: none"
        @select="onMenuSelect"
      >
        <el-menu-item v-for="item in visibleMenu" :key="item.index" :index="item.index">
          {{ item.label }}
        </el-menu-item>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header
        height="56px"
        style="
          background: #fff;
          display: flex;
          align-items: center;
          justify-content: flex-end;
          gap: 12px;
          border-bottom: 1px solid #e5e7eb;
        "
      >
        <span v-if="auth.user">{{ auth.user.fullName }} ({{ auth.user.username }})</span>
        <el-button text type="primary" @click="signOut">{{ t('common.logout') }}</el-button>
      </el-header>
      <el-main style="padding: 0">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>
