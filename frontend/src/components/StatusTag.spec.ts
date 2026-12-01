import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import StatusTag from './StatusTag.vue'
import { i18n } from '../i18n'

function render(props: { status: string; kind?: 'user' | 'project' | 'partner' }) {
  return mount(StatusTag, { props, global: { plugins: [i18n, ElementPlus] } })
}

describe('StatusTag', () => {
  it('renders localized user statuses with success styling for ACTIVE', () => {
    const wrapper = render({ status: 'ACTIVE' })

    expect(wrapper.text()).toBe('Active')
    expect(wrapper.find('.el-tag').classes()).toContain('el-tag--success')
  })

  it('renders project statuses from the project catalog', () => {
    const wrapper = render({ status: 'CANCELLED', kind: 'project' })

    expect(wrapper.text()).toBe('Cancelled')
    expect(wrapper.find('.el-tag').classes()).toContain('el-tag--danger')
  })

  it('renders partner statuses from the partner catalog', () => {
    const wrapper = render({ status: 'SUSPENDED', kind: 'partner' })

    expect(wrapper.text()).toBe('Suspended')
    expect(wrapper.find('.el-tag').classes()).toContain('el-tag--warning')
  })

  it('falls back to the raw status when the catalog has no entry', () => {
    const wrapper = render({ status: 'SOMETHING_NEW' })

    expect(wrapper.text()).toBe('SOMETHING_NEW')
    expect(wrapper.find('.el-tag').classes()).toContain('el-tag--info')
  })
})
