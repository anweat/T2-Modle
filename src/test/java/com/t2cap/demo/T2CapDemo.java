package com.t2cap.demo;

import sun.misc.Unsafe;
import java.lang.reflect.Field;

/**
 * T²-Cap演示程序
 * 展示如何使用T²-Cap保护Unsafe操作
 */
public class T2CapDemo {
    
    public static void main(String[] args) throws Exception {
        System.out.println("========================================");
        System.out.println("  T²-Cap Security Demo");
        System.out.println("========================================\n");
        
        // 获取Unsafe实例
        Unsafe unsafe = getUnsafe();
        
        // 演示1: 正常的内存操作
        System.out.println("[Demo 1] 正常的内存操作");
        demonstrateNormalMemoryOps(unsafe);
        
        // 演示2: 多线程并发访问
        System.out.println("\n[Demo 2] 多线程并发访问");
        demonstrateConcurrentAccess(unsafe);
        
        // 演示3: 突发请求限流
        System.out.println("\n[Demo 3] 突发请求限流");
        demonstrateBurstProtection();
        
        System.out.println("\n========================================");
        System.out.println("  演示完成!");
        System.out.println("========================================");
    }
    
    /**
     * 获取Unsafe实例
     */
    private static Unsafe getUnsafe() throws Exception {
        Field f = Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return (Unsafe) f.get(null);
    }
    
    /**
     * 演示1: 正常的内存操作
     */
    private static void demonstrateNormalMemoryOps(Unsafe unsafe) {
        long address = 0;
        try {
            // 分配1KB内存
            address = unsafe.allocateMemory(1024);
            System.out.println("  ✓ 分配内存成功: 0x" + Long.toHexString(address));
            
            // 写入数据
            for (int i = 0; i < 10; i++) {
                unsafe.putByte(address + i, (byte) (i * 10));
            }
            System.out.println("  ✓ 写入数据成功");
            
            // 读取数据
            System.out.print("  ✓ 读取数据: [");
            for (int i = 0; i < 10; i++) {
                byte value = unsafe.getByte(address + i);
                System.out.print(value + (i < 9 ? ", " : ""));
            }
            System.out.println("]");
            
        } catch (SecurityException e) {
            System.err.println("  ✗ 安全检查失败: " + e.getMessage());
        } finally {
            if (address != 0) {
                unsafe.freeMemory(address);
                System.out.println("  ✓ 释放内存成功");
            }
        }
    }
    
    /**
     * 演示2: 多线程并发访问
     */
    private static void demonstrateConcurrentAccess(Unsafe unsafe) throws InterruptedException {
        int threadCount = 5;
        Thread[] threads = new Thread[threadCount];
        
        for (int i = 0; i < threadCount; i++) {
            final int threadId = i;
            threads[i] = new Thread(() -> {
                long address = 0;
                try {
                    address = unsafe.allocateMemory(64);
                    unsafe.putLong(address, threadId);
                    long value = unsafe.getLong(address);
                    System.out.println("  ✓ 线程 " + threadId + " 完成, 值=" + value);
                } catch (SecurityException e) {
                    System.err.println("  ✗ 线程 " + threadId + " 失败: " + e.getMessage());
                } finally {
                    if (address != 0) {
                        unsafe.freeMemory(address);
                    }
                }
            });
            threads[i].start();
        }
        
        // 等待所有线程完成
        for (Thread thread : threads) {
            thread.join();
        }
        
        System.out.println("  ✓ 所有线程执行完成");
    }
    
    /**
     * 演示3: 突发请求限流
     */
    private static void demonstrateBurstProtection() {
        System.out.println("  模拟突发请求...");
        
        int burstSize = 1000;
        int successCount = 0;
        int failureCount = 0;
        
        long startTime = System.currentTimeMillis();
        
        for (int i = 0; i < burstSize; i++) {
            try {
                // 模拟操作
                performProtectedOperation();
                successCount++;
            } catch (SecurityException e) {
                failureCount++;
            }
        }
        
        long duration = System.currentTimeMillis() - startTime;
        
        System.out.println("  ✓ 总请求: " + burstSize);
        System.out.println("  ✓ 成功: " + successCount);
        System.out.println("  ✓ 被限流: " + failureCount);
        System.out.println("  ✓ 耗时: " + duration + "ms");
        System.out.println("  ✓ QPS: " + (burstSize * 1000 / duration));
    }
    
    /**
     * 执行受保护的操作
     */
    private static void performProtectedOperation() {
        // 这里可以调用任何受T²-Cap保护的操作
        // 为了演示,我们只是模拟一个简单的操作
        Thread.yield();
    }
}
