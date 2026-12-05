<template>
  <el-container class="layout">
    <el-aside width="220px">
      <div class="logo">MQ Portal</div>
      <el-menu :default-active="$route.path" router background-color="#1f2d3d" text-color="#bfcbd9" active-text-color="#409eff">
        <el-menu-item index="/topics">
          <el-icon><Collection /></el-icon>
          <span>Topic 管理</span>
        </el-menu-item>
        <el-menu-item index="/consumers">
          <el-icon><UserFilled /></el-icon>
          <span>消费组管理</span>
        </el-menu-item>
        <el-menu-item index="/messages">
          <el-icon><Promotion /></el-icon>
          <span>消息中心</span>
        </el-menu-item>
        <el-menu-item index="/monitor">
          <el-icon><DataLine /></el-icon>
          <span>监控大盘</span>
        </el-menu-item>
        <el-menu-item index="/audit">
          <el-icon><Document /></el-icon>
          <span>审计日志</span>
        </el-menu-item>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header class="header">
        <span class="page-title">{{ $route.meta.title }}</span>
        <el-dropdown @command="onCommand">
          <span class="user-info">
            {{ auth.user?.displayName || auth.user?.username }}
            <el-tag size="small" :type="auth.isAdmin ? 'danger' : 'info'" style="margin-left: 6px">
              {{ auth.user?.role }}
            </el-tag>
          </span>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="logout">退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </el-header>
      <el-main>
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { Collection, DataLine, Document, Promotion, UserFilled } from '@element-plus/icons-vue'
import { useAuthStore } from '../stores/auth'

const router = useRouter()
const auth = useAuthStore()

function onCommand(command) {
  if (command === 'logout') {
    auth.logout()
    router.push('/login')
  }
}
</script>

<style scoped>
.layout {
  height: 100vh;
}
.el-aside {
  background-color: #1f2d3d;
}
.logo {
  color: #fff;
  font-size: 18px;
  font-weight: 600;
  text-align: center;
  line-height: 60px;
}
.el-menu {
  border-right: none;
}
.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid #e4e7ed;
  background: #fff;
}
.page-title {
  font-size: 16px;
  font-weight: 600;
}
.user-info {
  cursor: pointer;
  display: flex;
  align-items: center;
}
.el-main {
  background: #f0f2f5;
}
</style>
