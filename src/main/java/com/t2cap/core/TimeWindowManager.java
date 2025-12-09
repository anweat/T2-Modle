package com.t2cap.core;

import com.t2cap.agent.T2Config;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * T²-Cap时间窗管理器
 * 实现基于EWMA的确定性限流模型
 * 防止突发攻击,实现『动态权值』
 */
public class TimeWindowManager {
    
    // 页面键 -> 时间窗统计
    private static final ConcurrentHashMap<Long, PageStats> PAGE_STATS = 
        new ConcurrentHashMap<>(256);
    
    // 全局统计
    private static final AtomicLong TOTAL_REQUESTS = new AtomicLong(0);
    private static final AtomicLong TOTAL_DOWNGRADES = new AtomicLong(0);
    
    /**
     * 检查并更新时间窗
     * @param pageKey 页面键
     * @return true if allowed, false if should downgrade
     */
    public static boolean checkAndUpdate(long pageKey) {
        TOTAL_REQUESTS.incrementAndGet();
        
        PageStats stats = PAGE_STATS.computeIfAbsent(pageKey, k -> new PageStats());
        
        long now = System.nanoTime();
        long windowId = now / T2Config.WINDOW_SIZE_NS;
        
        // 检查是否需要切换时间窗
        long currentWindow = stats.currentWindow.get();
        if (windowId != currentWindow) {
            synchronized (stats) {
                // Double-check
                if (windowId != stats.currentWindow.get()) {
                    // 计算上个窗口的请求率
                    double ratio = calculateRatio(stats, now);
                    
                    // 更新EWMA
                    double oldEwma = stats.ewma.get();
                    double newEwma = T2Config.EWMA_ALPHA * ratio + 
                                    (1 - T2Config.EWMA_ALPHA) * oldEwma;
                    stats.ewma.set(newEwma);
                    
                    if (T2Config.DEBUG) {
                        System.out.printf("[T²-Cap] Window switch - Page: %d, Ratio: %.2f, EWMA: %.2f%n",
                            pageKey, ratio, newEwma);
                    }
                    
                    // 检查是否触发降级
                    if (newEwma > T2Config.DOWNGRADE_THRESHOLD) {
                        triggerDowngrade(pageKey, newEwma);
                        return false;
                    }
                    
                    // 重置窗口
                    stats.windowStartTime.set(now);
                    stats.requestCount.set(0);
                    stats.currentWindow.set(windowId);
                }
            }
        }
        
        // 递增请求计数
        stats.requestCount.incrementAndGet();
        return true;
    }
    
    /**
     * 计算时间窗内的请求率
     */
    private static double calculateRatio(PageStats stats, long now) {
        long elapsed = now - stats.windowStartTime.get();
        if (elapsed == 0) {
            return 0;
        }
        
        double requests = stats.requestCount.get();
        double seconds = elapsed / 1_000_000_000.0;
        
        return requests / seconds;
    }
    
    /**
     * 触发降级
     */
    private static void triggerDowngrade(long pageKey, double ewma) {
        TOTAL_DOWNGRADES.incrementAndGet();
        
        System.err.printf("[T²-Cap] DOWNGRADE - Page: %d, EWMA: %.2f (threshold: %.2f)%n",
            pageKey, ewma, T2Config.DOWNGRADE_THRESHOLD);
        
        // 可以在这里实现额外的降级策略
        // 例如: 通知监控系统、触发告警等
    }
    
    /**
     * 重置统计信息(主要用于测试)
     */
    public static void reset() {
        PAGE_STATS.clear();
        TOTAL_REQUESTS.set(0);
        TOTAL_DOWNGRADES.set(0);
    }
    
    /**
     * 获取统计信息
     */
    public static String getStatistics() {
        long total = TOTAL_REQUESTS.get();
        long downgrades = TOTAL_DOWNGRADES.get();
        double downgradeRate = total > 0 ? (downgrades * 100.0 / total) : 0;
        
        return String.format(
            "Requests: %d, Downgrades: %d (%.2f%%), Active Windows: %d",
            total, downgrades, downgradeRate, PAGE_STATS.size()
        );
    }
    
    /**
     * 获取指定页面的统计信息
     */
    public static String getPageStats(long pageKey) {
        PageStats stats = PAGE_STATS.get(pageKey);
        if (stats == null) {
            return "No stats for page: " + pageKey;
        }
        
        return String.format(
            "Page %d - Requests: %d, EWMA: %.2f",
            pageKey, stats.requestCount.get(), stats.ewma.get()
        );
    }
    
    /**
     * 时间窗统计数据
     */
    private static class PageStats {
        // 当前时间窗ID
        AtomicLong currentWindow = new AtomicLong(0);
        // 窗口开始时间
        AtomicLong windowStartTime = new AtomicLong(System.nanoTime());
        // 请求计数
        AtomicInteger requestCount = new AtomicInteger(0);
        // EWMA值
        AtomicReference<Double> ewma = new AtomicReference<>(0.0);
    }
}
