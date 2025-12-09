package com.t2cap.test;

import com.t2cap.core.T2Token;
import com.t2cap.core.TimeWindowManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T²-Cap基本功能测试
 */
public class T2TokenTest {
    
    @BeforeEach
    public void setUp() {
        TimeWindowManager.reset();
    }
    
    @Test
    public void testTokenGeneration() {
        long token1 = T2Token.getCurrentToken();
        assertNotEquals(0, token1, "Token should not be zero");
        
        long token2 = T2Token.getCurrentToken();
        assertEquals(token1, token2, "Same thread should get same token");
    }
    
    @Test
    public void testTokenValidation() {
        boolean valid = T2Token.validateToken();
        assertTrue(valid, "Token validation should succeed");
        
        String stats = T2Token.getStatistics();
        assertNotNull(stats);
        assertTrue(stats.contains("Total:"), "Statistics should contain total count");
    }
    
    @Test
    public void testTimeWindowCheck() {
        long pageKey = 12345L;
        
        // 第一次检查应该通过
        boolean allowed = TimeWindowManager.checkAndUpdate(pageKey);
        assertTrue(allowed, "First check should be allowed");
        
        // 获取统计信息
        String stats = TimeWindowManager.getStatistics();
        assertNotNull(stats);
        assertTrue(stats.contains("Requests:"), "Statistics should contain request count");
    }
    
    @Test
    public void testMultipleThreads() throws InterruptedException {
        int threadCount = 5;
        Thread[] threads = new Thread[threadCount];
        boolean[] results = new boolean[threadCount];
        
        for (int i = 0; i < threadCount; i++) {
            final int index = i;
            threads[i] = new Thread(() -> {
                results[index] = T2Token.validateToken();
            });
            threads[i].start();
        }
        
        for (Thread thread : threads) {
            thread.join();
        }
        
        // 所有线程都应该验证成功
        for (boolean result : results) {
            assertTrue(result, "All threads should validate successfully");
        }
    }
    
    @Test
    public void testEpochUpdate() {
        T2Token.updateEpoch();
        
        // 更新epoch后,token仍应有效
        boolean valid = T2Token.validateToken();
        assertTrue(valid, "Token should remain valid after epoch update");
    }
}
