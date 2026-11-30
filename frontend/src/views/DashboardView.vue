<script setup lang="ts">
import { useI18n } from 'vue-i18n'

const { t } = useI18n()
</script>

<template>
  <el-card class="page-card">
    <h2 style="margin-top: 0">{{ t('dashboard.welcome') }}</h2>
    <p style="color: #6b7280">{{ t('dashboard.hint') }}</p>
  </el-card>
</template>
