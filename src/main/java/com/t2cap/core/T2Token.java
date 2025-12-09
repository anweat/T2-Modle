package com.t2cap.core;

import com.t2cap.agent.T2Config;

import java.util.concurrent.atomic.AtomicLong;

/**
 * T²-Cap Token管理器
 * 实现时间窗能力的token分配、验证和管理
 * 核心理念: 权限资源化 + 时间窗绑定 + 自毁MAC
 */
public class T2Token {
    
    // ThreadLocal存储当前线程的token
    private static final ThreadLocal<Long> CURRENT_TOKEN = new ThreadLocal<>();
    
    // Per-thread token池
    private static final ThreadLocal<TokenRing> TOKEN_RING = 
        ThreadLocal.withInitial(() -> new TokenRing(T2Config.TOKEN_POOL_SIZE));
    
    // 全局epoch,防止回滚攻击
    private static final AtomicLong GLOBAL_EPOCH = new AtomicLong(System.nanoTime());
    
    // 统计计数器
    private static final AtomicLong VALIDATION_COUNT = new AtomicLong(0);
    private static final AtomicLong VALIDATION_SUCCESS = new AtomicLong(0);
    private static final AtomicLong VALIDATION_FAILURE = new AtomicLong(0);
    
    /**
     * 获取当前线程的token
     */
    public static long getCurrentToken() {
        Long token = CURRENT_TOKEN.get();
        if (token == null || isTokenExpired(token)) {
            token = acquireToken();
            CURRENT_TOKEN.set(token);
        }
        return token;
    }
    
    /**
     * 验证token有效性
     * 这是核心方法,会被字节码插桩调用
     */
    public static boolean validateToken() {
        VALIDATION_COUNT.incrementAndGet();
        
        try {
            long token = getCurrentToken();
            
            // 快速路径: token为0表示无效
            if (T2Config.FAST_PATH_ENABLED && token == 0) {
                VALIDATION_FAILURE.incrementAndGet();
                return false;
            }
            
            // 检查时间窗
            long pageKey = extractPageKey(token);
            if (!TimeWindowManager.checkAndUpdate(pageKey)) {
                VALIDATION_FAILURE.incrementAndGet();
                return false;
            }
            
            // 如果native库已加载,调用native验证
            boolean valid;
            if (T2Config.NATIVE_LOADED) {
                valid = validateTokenNative(token, GLOBAL_EPOCH.get());
            } else {
                // 纯Java验证(简化版)
                valid = validateTokenJava(token);
            }
            
            if (valid) {
                VALIDATION_SUCCESS.incrementAndGet();
            } else {
                VALIDATION_FAILURE.incrementAndGet();
            }
            
            return valid;
            
        } catch (Exception e) {
            if (T2Config.DEBUG) {
                System.err.println("[T²-Cap] Token验证异常: " + e.getMessage());
                e.printStackTrace();
            }
            VALIDATION_FAILURE.incrementAndGet();
            return false;
        }
    }
    
    /**
     * 分配新token
     */
    private static long acquireToken() {
        TokenRing ring = TOKEN_RING.get();
        long seq = ring.allocate();
        
        if (seq == 0) {
            // Token池耗尽,触发降级
            System.err.println("[T²-Cap] 警告: Token池耗尽");
            return 0;
        }
        
        // 获取当前时间戳和窗口ID
        long timestamp = System.nanoTime();
        long windowId = timestamp / T2Config.WINDOW_SIZE_NS;
        
        // 组合token: 窗口ID(32位) + 序列号(24位) + 随机数(8位)
        long token = (windowId << 32) | ((seq & 0xFFFFFF) << 8) | (timestamp & 0xFF);
        
        return token;
    }
    
    /**
     * 检查token是否过期
     */
    private static boolean isTokenExpired(long token) {
        long tokenWindowId = token >> 32;
        long currentWindowId = System.nanoTime() / T2Config.WINDOW_SIZE_NS;
        
        // 如果窗口ID差异过大,认为已过期
        return Math.abs(currentWindowId - tokenWindowId) > 
               (T2Config.TOKEN_EXPIRY_MS / T2Config.WINDOW_SIZE_MS);
    }
    
    /**
     * 从token中提取页面键
     */
    private static long extractPageKey(long token) {
        return (token >> 32) & 0xFFFF;
    }
    
    /**
     * Java实现的token验证(无需native)
     */
    private static boolean validateTokenJava(long token) {
        // 基本的时间窗检查
        if (isTokenExpired(token)) {
            return false;
        }
        
        // 简化的MAC验证(实际应该使用加密哈希)
        long expectedHash = computeSimpleHash(token, GLOBAL_EPOCH.get());
        long tokenHash = token & 0xFF;
        
        return (expectedHash & 0xFF) == tokenHash;
    }
    
    /**
     * 简单哈希计算(用于纯Java模式)
     */
    private static long computeSimpleHash(long token, long epoch) {
        long hash = token;
        hash ^= epoch;
        hash ^= (hash >>> 33);
        hash *= 0xff51afd7ed558ccdL;
        hash ^= (hash >>> 33);
        return hash;
    }
    
    /**
     * 更新全局epoch
     */
    public static void updateEpoch() {
        GLOBAL_EPOCH.set(System.nanoTime());
        if (T2Config.NATIVE_LOADED) {
            updateEpochNative();
        }
    }
    
    /**
     * 获取验证统计信息
     */
    public static String getStatistics() {
        long total = VALIDATION_COUNT.get();
        long success = VALIDATION_SUCCESS.get();
        long failure = VALIDATION_FAILURE.get();
        
        double successRate = total > 0 ? (success * 100.0 / total) : 0;
        
        return String.format(
            "Total: %d, Success: %d (%.2f%%), Failure: %d",
            total, success, successRate, failure
        );
    }
    
    // ========== Native方法声明 ==========
    private static native boolean validateTokenNative(long token, long epoch);
    private static native void updateEpochNative();
    
    /**
     * Token环形缓冲区
     * 避免频繁内存分配
     */
    private static class TokenRing {
        private final long[] tokens;
        private final int capacity;
        private int head = 0;
        private int tail = 0;
        
        TokenRing(int capacity) {
            this.capacity = capacity;
            this.tokens = new long[capacity];
            
            // 预填充token序列号
            for (int i = 0; i < capacity; i++) {
                tokens[i] = generateSequence(i);
            }
            tail = capacity;
        }
        
        synchronized long allocate() {
            if (head == tail) {
                // 池已满,返回0表示失败
                return 0;
            }
            long seq = tokens[head % capacity];
            head++;
            return seq;
        }
        
        synchronized void release(long seq) {
            tokens[tail % capacity] = seq;
            tail++;
        }
        
        private long generateSequence(int index) {
            // 生成带随机性的序列号
            return System.nanoTime() ^ (index * 0x9E3779B97F4A7C15L);
        }
    }
}
