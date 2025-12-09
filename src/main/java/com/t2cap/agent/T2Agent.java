package com.t2cap.agent;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;

/**
 * T²-Cap安全模型的Java Agent入口
 * 实现『复制即过期、过期即沉默』的核心理念
 */
public class T2Agent {
    private static Instrumentation instrumentation;
    private static volatile boolean initialized = false;
    
    /**
     * JVM启动时调用的premain方法
     */
    public static void premain(String args, Instrumentation inst) {
        if (initialized) {
            return;
        }
        
        instrumentation = inst;
        initialize(args);
        
        System.out.println("╔════════════════════════════════════════════════════════╗");
        System.out.println("║  T²-Cap Security Agent Loaded                          ║");
        System.out.println("║  时间窗能力安全模型 - 权限资源化实现                      ║");
        System.out.println("╠════════════════════════════════════════════════════════╣");
        System.out.println("║  模式: " + (T2Config.HW_SHA_ENABLED ? "硬件加速(SHA-NI)" : "软件回退") + "              ║");
        System.out.println("║  时间窗: " + T2Config.WINDOW_SIZE_MS + "ms                           ║");
        System.out.println("║  降级阈值: " + T2Config.DOWNGRADE_THRESHOLD + "                      ║");
        System.out.println("╚════════════════════════════════════════════════════════╝");
        
        initialized = true;
    }
    
    /**
     * 运行时动态attach调用的agentmain方法
     */
    public static void agentmain(String args, Instrumentation inst) {
        premain(args, inst);
    }
    
    /**
     * 初始化Agent配置和转换器
     */
    private static void initialize(String args) {
        // 加载配置
        T2Config.load(args);
        
        // 初始化native层
        try {
            System.loadLibrary("t2core");
            T2Config.NATIVE_LOADED = true;
            System.out.println("[T²-Cap] Native库加载成功");
        } catch (UnsatisfiedLinkError e) {
            System.err.println("[T²-Cap] 警告: Native库加载失败, 使用纯Java模式");
            System.err.println("[T²-Cap] " + e.getMessage());
            T2Config.NATIVE_LOADED = false;
        }
        
        // 注册字节码转换器
        ClassFileTransformer transformer = new T2ClassTransformer();
        instrumentation.addTransformer(transformer, true);
        
        // 注册关闭钩子
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("[T²-Cap] Agent正在卸载...");
            printStatistics();
        }));
    }
    
    /**
     * 打印统计信息
     */
    private static void printStatistics() {
        System.out.println("╔════════════════════════════════════════════════════════╗");
        System.out.println("║  T²-Cap 运行统计                                       ║");
        System.out.println("╚════════════════════════════════════════════════════════╝");
        // 统计信息将在后续实现中添加
    }
    
    /**
     * 获取Instrumentation实例
     */
    public static Instrumentation getInstrumentation() {
        return instrumentation;
    }
}
