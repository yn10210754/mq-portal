# 前端知识萃取笔记（mq-portal/ui）

> 定位：前端不是主线，这一页只沉淀**可迁移、面试能讲**的架构概念。
> 代码细节回 [ui/](../ui/) 里看，这里只讲"为什么"。

## 1. 拦截器模式（axios interceptor ≈ Servlet Filter / Spring 拦截器）

前端所有请求走一个 axios 实例（[ui/src/api/request.js](../ui/src/api/request.js)），两层拦截器：

- **请求拦截器**：统一注入 `Authorization: Bearer <token>`——等价于后端的 Filter 统一做认证，业务代码零感知
- **响应拦截器**：统一解包 `Result<T>`（code==0 才放行 data）、统一错误提示、401 清 token 跳登录、403 提示无权限

面试话术：「前后端各有一层统一出入口。后端 Filter/Interceptor 管认证和异常翻译，前端 axios 拦截器管 token 注入和错误归一，业务代码两边都不写重复逻辑。」

**一个踩过的坑**：消费组离线时 connections 接口返回 500 是**预期情况**不是错误。解法是请求配置加 `silent` 标记，拦截器看到就跳过全局提示，让调用方自己降级处理。全局规则 + 局部豁免，这个套路在后端同样适用。

## 2. 路由守卫（前端的第一道门，但不是安全边界）

`router.beforeEach`：无 token 访问受保护页 → 重定向 `/login?redirect=原路径`，登录后跳回。

要点：**前端守卫只是 UX，不是安全**。真正的权限边界永远在后端（Spring Security 的 401/403）。前端 `v-if="auth.isAdmin"` 隐藏按钮同理——只是体验优化，绕过前端直接调 API 依然会被后端拦住。面试被问"前端怎么做权限"时，先答这句再展开。

## 3. JWT 的无状态闭环

- 登录拿 token → 存 localStorage → 每次请求拦截器带上 → 后端 JwtAuthFilter 验签
- token 过期后端返回 401 → 拦截器清本地 token 跳登录
- 刷新页面不丢登录态（localStorage 持久化），代价是 XSS 可窃取——内部系统可接受，公网产品要权衡 httpOnly cookie 方案

## 4. 前后端契约：Result 包装与错误码语义

后端 `Result{code, message, data}` + `GlobalExceptionHandler`（@RestControllerAdvice）保证**任何错误都有结构化响应**；前端拦截器才有统一解包的资格。契约一旦稳定，前端页面就是纯组装。

错误码语义分三层（这个项目实际在用的）：
- HTTP 层：401 未认证 / 403 无权限 / 400 业务错误 / 500 系统错误
- 业务层：Result.code（0 成功）
- 中间件层：RocketMQ 的 CODE（如 208/206），后端翻译成 HTTP 语义再吐给前端

## 5. Vite dev proxy：开发态跨域的标准解

浏览器同源策略拦截 `localhost:5173 → localhost:8080`。解法不是后端开 CORS，而是 **dev server 代理**：`/api` 前缀的请求由 Vite 转发到 8080，浏览器视角是同源的。生产部署用 Nginx 反向代理同理。「代理解决跨域」比「CORS 头解决跨域」更接近生产实践。

## 附：Vue 侧只记三个模式（看懂即可）

1. **`computed` 派生状态**：列表过滤不写循环改数据，而是声明"过滤后的列表 = f(原始列表, 关键字)"，依赖变了自动重算
2. **`reactive` 表单 + 共用 dialog**：新建/编辑共用一个弹窗，`editing` 标志切提交分支；打开前必须 `Object.assign` 重置/回填（防止残留），回填是拷贝不是引用（否则弹窗里打字会实时改表格）
3. **命令式库用 `shallowRef` 持有**：ECharts 实例不能被 Vue 深度响应式代理（性能+怪异 bug），`shallowRef` 只追踪引用替换；组件卸载时手动 `dispose()`

## 面试串联话术（30 秒版）

「mq-portal 前端是 Vue3 + Element Plus，但架构上我更关注前后端的职责切分：鉴权是 JWT 无状态闭环，前端守卫只做体验、安全边界在后端；所有请求响应走双侧拦截器统一处理；错误码分 HTTP/业务/中间件三层语义；开发态跨域用 dev proxy 而不是 CORS。中间还踩过一个 RocketMQ 5.x msgId 双格式的坑，是通过官方 CLI 复现 + 读源码定位的。」
