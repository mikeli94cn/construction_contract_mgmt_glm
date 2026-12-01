<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'

type TagType = 'primary' | 'success' | 'info' | 'warning' | 'danger'

/** `kind="user"` renders account statuses (ACTIVE / INACTIVE), `kind="project"` project
 * lifecycle statuses and `kind="partner"` partner lifecycle statuses. */
const props = withDefaults(defineProps<{ status: string; kind?: 'user' | 'project' | 'partner' }>(), {
  kind: 'user'
})

const { t, te } = useI18n()

const PROJECT_STATUS_TYPES: Record<string, TagType> = {
  ACTIVE: 'success',
  COMPLETED: 'primary',
  CANCELLED: 'danger'
}

const PARTNER_STATUS_TYPES: Record<string, TagType> = {
  ACTIVE: 'success',
  SUSPENDED: 'warning',
  BLACKLISTED: 'danger'
}

const label = computed(() => {
  const catalog = props.kind === 'project' ? 'projectStatus' : props.kind === 'partner' ? 'partnerStatus' : 'status'
  const key = `${catalog}.${props.status}`
  return te(key) ? t(key) : props.status
})

const tagType = computed<TagType>(() => {
  if (props.kind === 'project') {
    return PROJECT_STATUS_TYPES[props.status] ?? 'info'
  }
  if (props.kind === 'partner') {
    return PARTNER_STATUS_TYPES[props.status] ?? 'info'
  }
  return props.status === 'ACTIVE' ? 'success' : 'info'
})
</script>

<template>
  <el-tag :type="tagType" size="small">{{ label }}</el-tag>
</template>
