# Spring 代理机制与事务失效（面试核心）

> 来源：W4 面试准备 Day1 盲区补讲 + Day2 前讨论（2026-12-05/06）。
> 核心观点：**事务失效的原因不用背，从代理机制能推导出来。**

## 一、两种代理的实现机制

### JDK 动态代理：运行时生成"实现相同接口的新类"

```java
Proxy.newProxyInstance(loader, new Class[]{UserService.class}, handler)
// 生成 class $Proxy0 implements UserService
// 它不认识 UserServiceImpl，只是恰好实现了同一个接口（组合，转发调用）
```

- 能力边界：目标**必须实现接口**；代理类与实现类是平级关系，不是父子
- 典型坑：`(UserServiceImpl) proxy` → `ClassCastException`（拿到的是 `$Proxy0`）

### CGLIB：生成目标类的子类（ASM 写字节码）

```
class UserServiceImpl$$EnhancerByCGLIB extends UserServiceImpl
// 重写每个方法，插入增强逻辑后调 super.method()
```

- 能力边界：不需要接口，但**必须有继承** → `final` 类无法代理、`final` 方法无法被拦截
- "接口用 JDK、类用 CGLIB"的真正原因是**机制能力边界**，不是偏好

### Spring 的实际策略

- Spring Boot 2.x 之前：有接口用 JDK，没接口用 CGLIB
- **Spring Boot 2.x 起默认全部 CGLIB**（`proxyTargetClass=true`），避免"加了接口后代理方式悄悄变化"

### 共有盲区：代理会改变对象原本行为

与前端 Vue 的 `reactive`（JS Proxy，同一原理）对照记忆：ECharts 实例被递归代理后 `===` 身份比较失效；Java 侧 final 方法行为丢失、equals/hashCode 被拦截。**乱代理必出事，所以 Vue 用 shallowRef、Java 里 final 方法拦不到。**

## 二、事务失效原因（按机制分三类，可推导）

### 第一类：代理根本没生成

1. 对象不是 Spring 容器管理的——`new XxxService()` 出来的对象，注解无效
2. 类是 `final` 的 → CGLIB 无法生成子类，没有代理

### 第二类：代理在，但调用绕过了它

3. **自调用**：`this.methodB()` 的 this 是原始对象不是代理 → methodB 增强被绕过
   - 解法：self-injection（注入自身，调用走代理）；或拆到另一个 Bean；或 `AopContext.currentProxy()`（示例见文末附录）
4. 方法非 public：Spring 事务只拦截 **public** 方法，注解静默无效
5. 方法是 `final`：CGLIB 不能重写 → 静默无效（JDK 代理则因接口上看不到该方法）

### 第三类：拦截成功，但行为与预期不符

6. 异常被 try-catch 吃掉没外抛 → 事务管理器认为正常，**提交了**
7. 受检异常（IOException 等）→ 默认只对 RuntimeException/Error 回滚，需 `rollbackFor = Exception.class`
8. 多线程：事务上下文绑定 ThreadLocal，新线程完全不在事务中

## 三、面试答法（体现机制理解，而非背八股）

> 「事务失效我按机制分三类：代理没生成（非容器对象、final 类）、调用绕过代理（自调用、非 public、final 方法）、拦截了但语义不符（异常被吞、受检异常默认不回滚、多线程 ThreadLocal 隔离）。前两类都能从 JDK 组合转发 / CGLIB 继承重写这两个机制直接推出来。」

## 附录：自调用失效的三种解法（示例）

问题现场：批量方法内部直接调 `@Transactional` 方法，事务失效。

```java
@Service
public class OrderService {
    public void createBatch(List<Order> orders) {
        for (Order order : orders) {
            createOne(order);   // ⚠️ this.createOne()，没走代理，事务失效
        }
    }

    @Transactional
    public void createOne(Order order) { ... }
}
```

### 解法 1：self-injection（注入自己的代理）

```java
@Service
public class OrderService {
    private final OrderService self;

    // @Lazy 必须加：启动时自己还没创建完，延迟到首次使用，打破循环依赖
    public OrderService(@Lazy OrderService self) {
        this.self = self;
    }

    public void createBatch(List<Order> orders) {
        for (Order order : orders) {
            self.createOne(order);   // 通过代理对象调用，事务生效
        }
    }

    @Transactional
    public void createOne(Order order) { ... }
}
```

### 解法 2：拆到另一个 Bean（最推荐，架构上也更干净）

跨 Bean 调用天然走代理。自调用问题往往说明职责该拆了——批量编排和单条写入本来就是两件事。

```java
@Service
@RequiredArgsConstructor
public class OrderService {
    private final OrderWriter orderWriter;   // Lombok 为 final 字段生成构造器
                                             // 单构造器 Spring 自动注入，不用 @Autowired

    public void createBatch(List<Order> orders) {
        orders.forEach(orderWriter::createOne);  // 跨 Bean，必走代理
    }
}

@Service
@RequiredArgsConstructor
public class OrderWriter {
    private final OrderMapper orderMapper;

    @Transactional
    public void createOne(Order order) { ... }
}
```

### 解法 3：AopContext.currentProxy()（不改结构，但侵入代码）

```java
@Service
@EnableAspectJAutoProxy(exposeProxy = true)   // 必须显式开启
public class OrderService {
    public void createBatch(List<Order> orders) {
        OrderService proxy = (OrderService) AopContext.currentProxy();  // 从 ThreadLocal 取当前代理
        for (Order order : orders) {
            proxy.createOne(order);   // 走代理，事务生效
        }
    }

    @Transactional
    public void createOne(Order order) { ... }
}
```

原理：Spring 把当前代理放在 ThreadLocal；忘开 exposeProxy 会抛 IllegalStateException；业务代码与 AOP 框架强耦合。

### 取舍

**优先拆 Bean**（解法 2），同时解决设计与事务问题；小改动用 self-injection；AopContext 是逃生门，生产代码少用。

### 相关：为什么用 final + 构造器注入

- `@RequiredArgsConstructor`（Lombok）为所有 `final` 字段生成构造器，等价于项目里 AuthController 的手写构造器
- Spring 4.3+ 单构造器自动注入，`@Autowired` 可省
- final + 构造器 vs 字段注入：依赖不可变、脱离 Spring 可构造（单测友好）、IDE 可分析、循环依赖变成启动期报错
