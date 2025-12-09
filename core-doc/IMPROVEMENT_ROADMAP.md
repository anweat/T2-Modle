# T²-Cap 改进路线图

---

## 📌 核心理念回顾

T²-Cap 安全模型追求:

- 🎯 **权限资源化**: Token 作为能力载体
- ⏰ **时间窗绑定**: 时间维度的访问控制
- 🔒 **自毁 MAC**: 防复制验证机制
- 🔌 **端口绑定**: 网络资源强绑定
- 🛡️ **多级看门狗**: 多层防护机制
- ⚡ **硅层原子失效链**: 硬件级不可逆失效
- 🔇 **『复制即过期、过期即沉默』**: 核心安全目标

---

## 🔴 高优先级改进 (核心理念实现)

### 1. 硅层原子失效链 ⚡

**当前问题**:

- Token 失效是软件层面的,可以通过内存修改恢复
- 缺少硬件级别的不可逆保证

**理论基础**:

```
硅层失效 = CPU原子指令 + 硬件时间戳 + 不可回退标志

失效链条:
Token创建 → RDTSC记录 → 原子标志位=1 → 使用验证
                                    ↓
                              超时/攻击检测
                                    ↓
                          LOCK CMPXCHG标志位→0
                                    ↓
                            【永久失效,不可恢复】
```

**实现方案**:

#### Native 层 (C 代码)

```c
// src/native/include/t2_atomic.h

#ifndef T2_ATOMIC_H
#define T2_ATOMIC_H

#include <stdint.h>
#include <stdbool.h>

// 原子Token结构(64字节缓存行对齐)
typedef struct __attribute__((aligned(64))) {
    volatile uint64_t token_value;      // Token值
    volatile uint8_t  valid_flag;       // 有效标志 (1=有效, 0=失效)
    volatile uint8_t  generation;       // 代数,防ABA
    uint64_t hardware_timestamp;        // RDTSC时间戳
    uint32_t thread_id;                 // 绑定线程ID
    uint32_t process_id;                // 绑定进程ID
    uint8_t  mac[32];                   // SHA-256 MAC
    uint8_t  padding[14];               // 填充到64字节
} atomic_token_t;

// 创建原子Token
atomic_token_t* create_atomic_token(uint64_t token_value);

// 原子失效(不可逆)
bool atomic_invalidate(atomic_token_t* token);

// 验证原子Token
bool verify_atomic_token(atomic_token_t* token);

// 检测硬件超时
bool is_hardware_timeout(atomic_token_t* token, uint64_t timeout_cycles);

#endif // T2_ATOMIC_H
```

```c
// src/native/core/t2_atomic.c

#include "t2_atomic.h"
#include <stdlib.h>
#include <string.h>

#ifdef _WIN32
#include <windows.h>
#include <intrin.h>
#else
#include <x86intrin.h>
#include <unistd.h>
#endif

// 获取CPU周期计数(硬件时间戳)
static inline uint64_t get_hardware_cycles(void) {
#ifdef __x86_64__
    return __rdtsc();
#else
    // ARM等其他架构的替代方案
    return 0;
#endif
}

// 获取线程ID
static inline uint32_t get_thread_id(void) {
#ifdef _WIN32
    return GetCurrentThreadId();
#else
    return (uint32_t)pthread_self();
#endif
}

// 获取进程ID
static inline uint32_t get_process_id(void) {
#ifdef _WIN32
    return GetCurrentProcessId();
#else
    return getpid();
#endif
}

// 创建原子Token
atomic_token_t* create_atomic_token(uint64_t token_value) {
    // 使用aligned_alloc确保缓存行对齐
    atomic_token_t* token = aligned_alloc(64, sizeof(atomic_token_t));
    if (!token) return NULL;

    memset(token, 0, sizeof(atomic_token_t));

    token->token_value = token_value;
    token->valid_flag = 1;  // 初始有效
    token->generation = 1;
    token->hardware_timestamp = get_hardware_cycles();
    token->thread_id = get_thread_id();
    token->process_id = get_process_id();

    return token;
}

// 原子失效(使用CPU原子指令,确保不可逆)
bool atomic_invalidate(atomic_token_t* token) {
    if (!token) return false;

    // 使用原子比较交换: 如果valid_flag==1,则设为0
    // 这是硬件级别的原子操作,不可被中断
#ifdef _WIN32
    return InterlockedCompareExchange8(&token->valid_flag, 0, 1) == 1;
#else
    return __sync_bool_compare_and_swap(&token->valid_flag, 1, 0);
#endif
}

// 验证原子Token
bool verify_atomic_token(atomic_token_t* token) {
    if (!token) return false;

    // 1. 检查原子标志位
    if (token->valid_flag == 0) {
        // 已失效,永不可恢复
        return false;
    }

    // 2. 检查线程绑定
    if (token->thread_id != get_thread_id()) {
        atomic_invalidate(token);  // 跨线程使用,立即失效
        return false;
    }

    // 3. 检查进程绑定
    if (token->process_id != get_process_id()) {
        atomic_invalidate(token);  // 跨进程使用,立即失效
        return false;
    }

    // 4. 检查硬件超时
    if (is_hardware_timeout(token, 100000000ULL)) {  // 100ms的CPU周期
        atomic_invalidate(token);  // 超时失效
        return false;
    }

    return true;
}

// 检测硬件超时
bool is_hardware_timeout(atomic_token_t* token, uint64_t timeout_cycles) {
    uint64_t current_cycles = get_hardware_cycles();
    uint64_t elapsed = current_cycles - token->hardware_timestamp;
    return elapsed > timeout_cycles;
}
```

#### Java 层集成

```java
// src/main/java/com/t2cap/core/AtomicToken.java

package com.t2cap.core;

/**
 * 硅层原子Token
 * 基于CPU原子指令实现不可逆失效
 */
public class AtomicToken {

    // Native指针(指向atomic_token_t)
    private long nativePtr;

    // 构造函数
    private AtomicToken(long nativePtr) {
        this.nativePtr = nativePtr;
    }

    /**
     * 创建原子Token
     */
    public static AtomicToken create(long tokenValue) {
        long ptr = createNative(tokenValue);
        if (ptr == 0) {
            throw new OutOfMemoryError("Failed to allocate atomic token");
        }

        AtomicToken token = new AtomicToken(ptr);

        // 注册清理器,确保native内存释放
        Cleaner.create(token, new TokenCleaner(ptr));

        return token;
    }

    /**
     * 验证Token(调用native验证)
     */
    public boolean verify() {
        if (nativePtr == 0) {
            return false;
        }
        return verifyNative(nativePtr);
    }

    /**
     * 使Token失效(不可逆)
     */
    public void invalidate() {
        if (nativePtr != 0) {
            invalidateNative(nativePtr);
        }
    }

    // Native方法
    private static native long createNative(long tokenValue);
    private static native boolean verifyNative(long nativePtr);
    private static native void invalidateNative(long nativePtr);
    private static native void destroyNative(long nativePtr);

    // 清理器
    private static class TokenCleaner implements Runnable {
        private final long ptr;

        TokenCleaner(long ptr) {
            this.ptr = ptr;
        }

        @Override
        public void run() {
            destroyNative(ptr);
        }
    }
}
```

**学习要点**:

- ✅ CPU 原子指令: `LOCK CMPXCHG`, `__sync_bool_compare_and_swap`
- ✅ 内存对齐: `__attribute__((aligned(64)))`, 缓存行优化
- ✅ RDTSC 指令: 硬件时间戳计数器
- ✅ JNI 生命周期: Direct Buffer, Cleaner 机制

---

### 2. 复制检测与"即沉默"机制 🔇

**当前问题**:

- 无法检测 Token 被复制到其他线程/进程
- Token 失效后仍可能被尝试使用

**理论基础**:

```
复制检测模型:
1. 并发使用检测: 同一Token在多个线程同时使用
2. 时序异常检测: Token使用的时间序列不连续
3. 位置异常检测: Token在不同进程/机器出现

检测到复制 → 立即沉默(永久拉黑) → 告警 → 审计日志
```

**实现方案**:

```java
// src/main/java/com/t2cap/core/TokenCopyDetector.java

package com.t2cap.core;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Token复制检测器
 * 实现『复制即沉默』机制
 */
public class TokenCopyDetector {

    // Token使用跟踪
    private static final ConcurrentHashMap<Long, UsageTracker> TOKEN_USAGE =
        new ConcurrentHashMap<>();

    // 永久沉默的Token黑名单
    private static final ConcurrentHashMap<Long, SilenceRecord> SILENCED_TOKENS =
        new ConcurrentHashMap<>();

    /**
     * 检测并验证Token
     * @return true if valid, false if copied or silenced
     */
    public static boolean detectAndValidate(long token) {
        // 1. 检查是否已被沉默
        if (isSilenced(token)) {
            return false;  // 沉默的Token永不响应
        }

        // 2. 获取或创建跟踪器
        UsageTracker tracker = TOKEN_USAGE.computeIfAbsent(
            token, k -> new UsageTracker()
        );

        // 3. 检测并发使用(复制的强证据)
        if (tracker.detectConcurrentUsage()) {
            silenceToken(token, "Concurrent usage detected");
            return false;
        }

        // 4. 检测时序异常
        if (tracker.detectTemporalAnomaly()) {
            silenceToken(token, "Temporal anomaly detected");
            return false;
        }

        // 5. 检测跨进程使用
        if (tracker.detectCrossProcess()) {
            silenceToken(token, "Cross-process usage detected");
            return false;
        }

        // 6. 更新使用记录
        tracker.recordUsage();

        return true;
    }

    /**
     * 检查Token是否已被沉默
     */
    private static boolean isSilenced(long token) {
        return SILENCED_TOKENS.containsKey(token);
    }

    /**
     * 使Token永久沉默
     */
    private static void silenceToken(long token, String reason) {
        SilenceRecord record = new SilenceRecord(
            token,
            System.nanoTime(),
            Thread.currentThread().getId(),
            reason
        );

        SILENCED_TOKENS.put(token, record);

        // 移除跟踪器,释放内存
        TOKEN_USAGE.remove(token);

        // 记录安全事件
        SecurityAuditLog.logCopyDetection(record);

        // 触发全局epoch更新,使相关Token族失效
        T2Token.updateEpoch();

        System.err.printf(
            "[T²-Cap] 🔇 TOKEN SILENCED - Token: 0x%X, Reason: %s%n",
            token, reason
        );
    }

    /**
     * Token使用跟踪器
     */
    private static class UsageTracker {
        private final AtomicLong lastThreadId = new AtomicLong(-1);
        private final AtomicInteger concurrentCount = new AtomicInteger(0);
        private final AtomicLong lastAccessTime = new AtomicLong(0);
        private final long processId = ProcessHandle.current().pid();

        /**
         * 检测并发使用
         */
        boolean detectConcurrentUsage() {
            long currentThreadId = Thread.currentThread().getId();
            long lastThread = lastThreadId.get();

            if (lastThread != -1 && lastThread != currentThreadId) {
                // 不同线程使用同一Token
                int count = concurrentCount.incrementAndGet();

                if (count > 1) {
                    // 并发访问,可能是复制
                    return true;
                }
            }

            return false;
        }

        /**
         * 检测时序异常
         */
        boolean detectTemporalAnomaly() {
            long now = System.nanoTime();
            long lastAccess = lastAccessTime.get();

            if (lastAccess == 0) {
                return false;  // 首次访问
            }

            long gap = now - lastAccess;

            // 时间间隔异常短(< 1微秒),可能是复制后的并发访问
            if (gap < 1000) {
                return true;
            }

            // 时间回退(系统时间被修改或跨机器)
            if (gap < 0) {
                return true;
            }

            return false;
        }

        /**
         * 检测跨进程使用
         */
        boolean detectCrossProcess() {
            long currentPid = ProcessHandle.current().pid();
            return currentPid != processId;
        }

        /**
         * 记录使用
         */
        void recordUsage() {
            lastThreadId.set(Thread.currentThread().getId());
            lastAccessTime.set(System.nanoTime());
            concurrentCount.set(0);  // 重置并发计数
        }
    }

    /**
     * 沉默记录
     */
    private static class SilenceRecord {
        final long token;
        final long timestamp;
        final long threadId;
        final String reason;

        SilenceRecord(long token, long timestamp, long threadId, String reason) {
            this.token = token;
            this.timestamp = timestamp;
            this.threadId = threadId;
            this.reason = reason;
        }
    }
}
```

**学习要点**:

- ✅ 并发检测算法
- ✅ ConcurrentHashMap 原理
- ✅ AtomicLong/AtomicInteger 用法
- ✅ 时序分析技术

---

### 3. 端口-Token 强绑定 🔌

**当前问题**:

- Socket/ServerSocket 创建后没有 Token 绑定
- 端口可以被其他线程复用

**实现方案**:

```java
// src/main/java/com/t2cap/core/PortTokenBinding.java

package com.t2cap.core;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 端口-Token绑定管理器
 * 实现网络资源的能力绑定
 */
public class PortTokenBinding {

    // 端口 -> Token绑定表
    private static final ConcurrentHashMap<PortKey, Long> PORT_BINDINGS =
        new ConcurrentHashMap<>();

    // Token -> 端口反向索引
    private static final ConcurrentHashMap<Long, PortKey> TOKEN_PORTS =
        new ConcurrentHashMap<>();

    /**
     * 绑定端口到Token
     */
    public static void bindPort(String host, int port, long token) {
        PortKey key = new PortKey(host, port);

        // 检查端口是否已被绑定
        Long existingToken = PORT_BINDINGS.get(key);
        if (existingToken != null && existingToken != token) {
            throw new SecurityException(
                String.format("Port %s:%d already bound to different token", host, port)
            );
        }

        PORT_BINDINGS.put(key, token);
        TOKEN_PORTS.put(token, key);

        if (T2Config.DEBUG) {
            System.out.printf(
                "[T²-Cap] Port bound: %s:%d -> Token 0x%X%n",
                host, port, token
            );
        }
    }

    /**
     * 验证端口访问
     */
    public static boolean validatePortAccess(String host, int port, long token) {
        PortKey key = new PortKey(host, port);
        Long boundToken = PORT_BINDINGS.get(key);

        if (boundToken == null) {
            // 端口未绑定,允许访问(首次绑定)
            return true;
        }

        // 验证Token匹配
        return boundToken.equals(token);
    }

    /**
     * 解绑端口
     */
    public static void unbindPort(String host, int port) {
        PortKey key = new PortKey(host, port);
        Long token = PORT_BINDINGS.remove(key);

        if (token != null) {
            TOKEN_PORTS.remove(token);
        }
    }

    /**
     * Token失效时清理所有绑定
     */
    public static void cleanupToken(long token) {
        PortKey port = TOKEN_PORTS.remove(token);
        if (port != null) {
            PORT_BINDINGS.remove(port);
        }
    }

    /**
     * 端口键(host + port)
     */
    private static class PortKey {
        final String host;
        final int port;

        PortKey(String host, int port) {
            this.host = host != null ? host : "0.0.0.0";
            this.port = port;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof PortKey)) return false;
            PortKey that = (PortKey) o;
            return port == that.port && host.equals(that.host);
        }

        @Override
        public int hashCode() {
            return 31 * host.hashCode() + port;
        }
    }
}
```

**字节码插桩增强**:

```java
// src/main/java/com/t2cap/agent/T2ClassVisitor.java

// 在TARGET_METHODS中添加Socket相关方法
static {

    // Socket端口绑定方法
    TARGET_METHODS.put("java/net/Socket", Arrays.asList(
        "bind",      // bind(SocketAddress)
        "connect"    // connect(SocketAddress)
    ));

    // ServerSocket端口绑定
    TARGET_METHODS.put("java/net/ServerSocket", Arrays.asList(
        "bind",      // bind(SocketAddress)
        "<init>"     // 构造函数
    ));
}
```

**学习要点**:

- ✅ Socket 编程基础
- ✅ SocketAddress 解析
- ✅ 端口绑定生命周期

---

### 4. 多级看门狗机制 🛡️

**当前问题**:

- 只有 Token 验证和时间窗检查两级
- 缺少调用栈、频率、配额等检查

**实现方案**:

```java
// src/main/java/com/t2cap/core/MultiLevelWatchdog.java

package com.t2cap.core;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 多级看门狗系统
 * 实现5层纵深防御
 */
public class MultiLevelWatchdog {

    // Level 1: Token有效性看门狗
    public static boolean level1_TokenValidity(long token) {
        return token != 0 && T2Token.validateToken();
    }

    // Level 2: 时间窗看门狗
    public static boolean level2_TimeWindow(long pageKey) {
        return TimeWindowManager.checkAndUpdate(pageKey);
    }

    // Level 3: 调用栈深度看门狗
    private static final int MAX_STACK_DEPTH = 100;

    public static boolean level3_StackDepth() {
        StackTraceElement[] stack = Thread.currentThread().getStackTrace();

        if (stack.length > MAX_STACK_DEPTH) {
            System.err.printf(
                "[T²-Cap] Stack depth exceeded: %d > %d%n",
                stack.length, MAX_STACK_DEPTH
            );
            return false;
        }

        return true;
    }

    // Level 4: 调用频率看门狗(per-thread)
    private static final ThreadLocal<RateLimiter> CALL_RATE_LIMITER =
        ThreadLocal.withInitial(() -> new RateLimiter(10000)); // 10k calls/sec

    public static boolean level4_CallFrequency() {
        RateLimiter limiter = CALL_RATE_LIMITER.get();

        if (!limiter.tryAcquire()) {
            System.err.println("[T²-Cap] Call frequency limit exceeded");
            return false;
        }

        return true;
    }

    // Level 5: 全局资源配额看门狗
    private static final AtomicLong GLOBAL_MEMORY_ALLOCATED = new AtomicLong(0);
    private static final long MAX_GLOBAL_MEMORY = 1024L * 1024 * 1024; // 1GB

    public static boolean level5_GlobalQuota(long size) {
        long total = GLOBAL_MEMORY_ALLOCATED.addAndGet(size);

        if (total > MAX_GLOBAL_MEMORY) {
            GLOBAL_MEMORY_ALLOCATED.addAndGet(-size); // 回滚
            System.err.printf(
                "[T²-Cap] Global memory quota exceeded: %d > %d%n",
                total, MAX_GLOBAL_MEMORY
            );
            return false;
        }

        return true;
    }

    public static void releaseGlobalQuota(long size) {
        GLOBAL_MEMORY_ALLOCATED.addAndGet(-size);
    }

    /**
     * 综合检查(所有级别)
     */
    public static boolean checkAll(long token, long pageKey, long resourceSize) {
        // 级联检查,任何一级失败则拒绝
        return level1_TokenValidity(token)
            && level2_TimeWindow(pageKey)
            && level3_StackDepth()
            && level4_CallFrequency()
            && level5_GlobalQuota(resourceSize);
    }

    /**
     * 简单的令牌桶限流器
     */
    private static class RateLimiter {
        private final long maxRate;        // 最大速率(每秒)
        private final long intervalNs;     // 时间间隔(纳秒)
        private long lastRefillTime;       // 上次填充时间
        private long availableTokens;      // 可用令牌数

        RateLimiter(long maxRate) {
            this.maxRate = maxRate;
            this.intervalNs = 1_000_000_000L / maxRate;
            this.lastRefillTime = System.nanoTime();
            this.availableTokens = maxRate;
        }

        synchronized boolean tryAcquire() {
            long now = System.nanoTime();
            long elapsed = now - lastRefillTime;

            // 补充令牌
            long tokensToAdd = elapsed / intervalNs;
            if (tokensToAdd > 0) {
                availableTokens = Math.min(maxRate, availableTokens + tokensToAdd);
                lastRefillTime = now;
            }

            // 尝试获取令牌
            if (availableTokens > 0) {
                availableTokens--;
                return true;
            }

            return false;
        }
    }
}
```

**集成到 T2MethodVisitor**:

```java
// src/main/java/com/t2cap/agent/T2MethodVisitor.java

private void insertTokenValidation() {
    // 调用多级看门狗
    mv.visitMethodInsn(
        Opcodes.INVOKESTATIC,
        "com/t2cap/core/MultiLevelWatchdog",
        "checkAll",
        "(JJJ)Z",
        false
    );

}
```

**学习要点**:

- ✅ 令牌桶算法
- ✅ 线程本地变量
- ✅ 调用栈分析
- ✅ 资源配额管理

---

## 🟡 中优先级改进 (功能增强)

### 5. Token 代数(Generation)机制

**问题**: 防止 Token 回收后的 ABA 问题

```java
// src/main/java/com/t2cap/core/TokenGeneration.java

public class TokenGeneration {
    // 全局代数计数器(每次epoch更新时递增)
    private static final AtomicInteger GLOBAL_GENERATION = new AtomicInteger(0);

    /**
     * Token结构:
     * [63-56] Generation (8位)
     * [55-24] WindowID (32位)
     * [23-0]  Sequence (24位)
     */
    public static long createTokenWithGeneration(long windowId, long seq) {
        int gen = GLOBAL_GENERATION.get() & 0xFF;
        return ((long)gen << 56) | (windowId << 24) | (seq & 0xFFFFFF);
    }

    public static boolean validateGeneration(long token) {
        int tokenGen = (int)((token >> 56) & 0xFF);
        int currentGen = GLOBAL_GENERATION.get() & 0xFF;

        // 允许当前代和前一代的Token
        return tokenGen == currentGen || tokenGen == ((currentGen - 1) & 0xFF);
    }

    public static void incrementGeneration() {
        GLOBAL_GENERATION.incrementAndGet();
    }
}
```

### 6. 自适应 EWMA 参数

**问题**: 固定 α 值无法适应不同攻击模式

```java
// src/main/java/com/t2cap/core/AdaptiveEWMA.java

public class AdaptiveEWMA {

    /**
     * 根据流量方差动态调整α值
     */
    public static double calculateAdaptiveAlpha(PageStats stats) {
        double variance = stats.calculateVariance();

        if (variance > 1000) {
            // 高方差(突发/攻击) -> 高α(快速响应)
            return 0.7;
        } else if (variance < 10) {
            // 低方差(稳定) -> 低α(避免误报)
            return 0.1;
        } else {
            // 中等方差 -> 默认α
            return 0.3;
        }
    }

    /**
     * 检测攻击模式
     */
    public static AttackPattern detectPattern(List<Long> requestTimes) {
        if (isBurstPattern(requestTimes)) {
            return AttackPattern.BURST;
        } else if (isSlowDripPattern(requestTimes)) {
            return AttackPattern.SLOW_DRIP;
        } else if (isPulsePattern(requestTimes)) {
            return AttackPattern.PULSE;
        }

        return AttackPattern.NORMAL;
    }

    enum AttackPattern {
        NORMAL,      // 正常流量
        BURST,       // 突发攻击
        SLOW_DRIP,   // 慢速渗透
        PULSE        // 脉冲攻击
    }
}
```

### 7. 安全审计日志

```java
// src/main/java/com/t2cap/core/SecurityAuditLog.java

public class SecurityAuditLog {

    private static final Logger AUDIT_LOGGER =
        Logger.getLogger("T2Cap.Security.Audit");

    /**
     * 记录复制检测事件
     */
    public static void logCopyDetection(SilenceRecord record) {
        AuditEvent event = new AuditEvent(
            EventType.TOKEN_COPY_DETECTED,
            Severity.CRITICAL,
            record.token,
            record.reason,
            captureContext()
        );

        AUDIT_LOGGER.severe(event.toJson());

        // 触发实时告警
        alertSecurityTeam(event);
    }

    /**
     * 捕获上下文信息
     */
    private static Context captureContext() {
        return new Context(
            Thread.currentThread().getId(),
            Thread.currentThread().getName(),
            Thread.currentThread().getStackTrace(),
            System.getProperty("user.name"),
            System.getProperty("os.name")
        );
    }
}
```

### 8. 跨进程隔离增强

```java
// 在Token中嵌入进程ID
private static long acquireToken() {
    long processId = ProcessHandle.current().pid() & 0xFFFF;
    long windowId = timestamp / T2Config.WINDOW_SIZE_NS;
    long seq = ring.allocate();

    // Token结构: ProcessID(16位) + WindowID(32位) + Seq(16位)
    return (processId << 48) | (windowId << 16) | seq;
}
```

---

## 🟢 低优先级改进 (工程优化)

### 9. 配置热更新(JMX)

```java
// src/main/java/com/t2cap/core/T2ConfigMBean.java

public interface T2ConfigMBean {
    long getWindowSizeMs();
    void setWindowSizeMs(long ms);

    double getDowngradeThreshold();
    void setDowngradeThreshold(double threshold);

    double getEwmaAlpha();
    void setEwmaAlpha(double alpha);
}

// 实现类注册到JMX
MBeanServer mbs = ManagementFactory.getPlatformMBeanServer();
ObjectName name = new ObjectName("com.t2cap:type=Config");
mbs.registerMBean(new T2ConfigImpl(), name);
```

### 10. 精细化性能监控

```java
// 使用Histogram记录延迟分布
import org.HdrHistogram.Histogram;

public class DetailedPerfMonitor {
    private static final Histogram LATENCY_HISTOGRAM =
        new Histogram(3600000000000L, 3);

    public static void recordLatency(long nanos) {
        LATENCY_HISTOGRAM.recordValue(nanos);
    }

    public static void printPercentiles() {
        System.out.printf("P50: %d ns%n",
            LATENCY_HISTOGRAM.getValueAtPercentile(50));
        System.out.printf("P90: %d ns%n",
            LATENCY_HISTOGRAM.getValueAtPercentile(90));
        System.out.printf("P99: %d ns%n",
            LATENCY_HISTOGRAM.getValueAtPercentile(99));
    }
}
```

---



---

### 测试策略

```java
// 为每个改进编写测试
@Test
public void testAtomicTokenInvalidation() {
    AtomicToken token = AtomicToken.create(12345L);
    assertTrue(token.verify());

    token.invalidate();
    assertFalse(token.verify()); // 不可逆失效
}

@Test
public void testCopyDetection() {
    long token = T2Token.getCurrentToken();

    // 在另一个线程使用同一Token
    Thread t = new Thread(() -> {
        boolean valid = TokenCopyDetector.detectAndValidate(token);
        assertFalse(valid); // 应该被检测为复制
    });
    t.start();
    t.join();
}
```

---
**记住核心目标**:

> 『**复制即过期、过期即沉默**』


---

