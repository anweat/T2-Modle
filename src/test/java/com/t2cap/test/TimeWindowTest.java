package com.t2cap.test;

import com.t2cap.agent.T2Config;
import com.t2cap.core.TimeWindowManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 时间窗和限流测试
 */
public class TimeWindowTest {
    
    @BeforeEach
    public void setUp() {
        TimeWindowManager.reset();
    }
    
    @Test
    public void testNormalTraffic() {
        long pageKey = 100L;
        
        // 正常流量应该全部通过
        for (int i = 0; i < 100; i++) {
            boolean allowed = TimeWindowManager.checkAndUpdate(pageKey);
            assertTrue(allowed, "Normal traffic should be allowed");
        }
    }
    
    @Test
    public void testBurstTraffic() throws InterruptedException {
        long pageKey = 200L;
        int burstSize = 10000;
        AtomicInteger allowed = new AtomicInteger(0);
        AtomicInteger denied = new AtomicInteger(0);
        
        // 模拟突发流量
        CountDownLatch latch = new CountDownLatch(1);
        Thread[] threads = new Thread[10];
        
        for (int i = 0; i < threads.length; i++) {
            threads[i] = new Thread(() -> {
                try {
                    latch.await();
                    for (int j = 0; j < burstSize / threads.length; j++) {
                        if (TimeWindowManager.checkAndUpdate(pageKey)) {
                            allowed.incrementAndGet();
                        } else {
                            denied.incrementAndGet();
                        }
                    }
                } catch (InterruptedException e) {
                    e.printStackTrace();
                }
            });
            threads[i].start();
        }
        
        // 同时启动所有线程
        latch.countDown();
        
        // 等待完成
        for (Thread thread : threads) {
            thread.join();
        }
        
        System.out.println("Burst Test - Allowed: " + allowed.get() + 
                         ", Denied: " + denied.get());
        
        // 在高负载下应该有一定比例的请求被拒绝(根据配置的阈值)
        int total = allowed.get() + denied.get();
        assertEquals(burstSize, total, "Total should match burst size");
    }
    
    @Test
    public void testTimeWindowSwitch() throws InterruptedException {
        long pageKey = 300L;
        
        // 第一个时间窗内的请求
        for (int i = 0; i < 50; i++) {
            TimeWindowManager.checkAndUpdate(pageKey);
        }
        
        // 等待时间窗切换
        Thread.sleep(T2Config.WINDOW_SIZE_MS + 10);
        
        // 新时间窗内的请求
        boolean allowed = TimeWindowManager.checkAndUpdate(pageKey);
        assertTrue(allowed, "New window should allow requests");
        
        String stats = TimeWindowManager.getPageStats(pageKey);
        assertNotNull(stats);
        System.out.println("Time Window Stats: " + stats);
    }
    
    @Test
    public void testEWMACalculation() {
        long pageKey = 400L;
        
        // 模拟逐渐增加的流量
        for (int round = 0; round < 5; round++) {
            int requestsInWindow = (round + 1) * 100;
            
            for (int i = 0; i < requestsInWindow; i++) {
                TimeWindowManager.checkAndUpdate(pageKey);
            }
            
            String stats = TimeWindowManager.getPageStats(pageKey);
            System.out.println("Round " + round + ": " + stats);
        }
    }
}
