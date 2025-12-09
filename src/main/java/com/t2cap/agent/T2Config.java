package com.t2cap.agent;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.Properties;

/**
 * T²-Cap配置管理器
 * 管理时间窗、降级阈值等核心参数
 */
public class T2Config {
    
    // ========== 基础配置 ==========
    public static boolean DEBUG = false;
    public static boolean NATIVE_LOADED = false;
    public static boolean HW_SHA_ENABLED = false;
    
    // ========== 时间窗配置 ==========
    // 时间窗大小(毫秒)
    public static long WINDOW_SIZE_MS = 100;
    // 时间窗大小(纳秒)
    public static long WINDOW_SIZE_NS = WINDOW_SIZE_MS * 1_000_000;
    
    // ========== EWMA配置 ==========
    // EWMA平滑因子(0-1之间)
    public static double EWMA_ALPHA = 0.3;
    // 降级阈值
    public static double DOWNGRADE_THRESHOLD = 0.8;
    
    // ========== Token池配置 ==========
    // 每线程token池大小
    public static int TOKEN_POOL_SIZE = 1024;
    // Token过期时间(毫秒)
    public static long TOKEN_EXPIRY_MS = 5000;
    
    // ========== 性能配置 ==========
    // 是否启用快速路径优化
    public static boolean FAST_PATH_ENABLED = true;
    // 验证缓存大小
    public static int VALIDATION_CACHE_SIZE = 256;
    
    // ========== 监控配置 ==========
    // 是否启用性能监控
    public static boolean PERF_MONITOR_ENABLED = true;
    // 统计信息输出间隔(秒)
    public static int STATS_INTERVAL_SEC = 60;
    
    /**
     * 从参数字符串加载配置
     * 格式: key1=value1,key2=value2
     */
    public static void load(String args) {
        if (args == null || args.trim().isEmpty()) {
            return;
        }
        
        // 支持配置文件路径
        if (args.startsWith("config=")) {
            String configPath = args.substring(7);
            loadFromFile(configPath);
            return;
        }
        
        // 解析参数
        String[] pairs = args.split(",");
        for (String pair : pairs) {
            String[] kv = pair.split("=");
            if (kv.length == 2) {
                setProperty(kv[0].trim(), kv[1].trim());
            }
        }
        
        // 重新计算派生值
        WINDOW_SIZE_NS = WINDOW_SIZE_MS * 1_000_000;
    }
    
    /**
     * 从配置文件加载
     */
    private static void loadFromFile(String path) {
        Properties props = new Properties();
        try (FileInputStream fis = new FileInputStream(path)) {
            props.load(fis);
            
            for (String key : props.stringPropertyNames()) {
                setProperty(key, props.getProperty(key));
            }
            
            System.out.println("[T²-Cap] 配置已从文件加载: " + path);
        } catch (IOException e) {
            System.err.println("[T²-Cap] 配置文件加载失败: " + path);
            if (DEBUG) {
                e.printStackTrace();
            }
        }
    }
    
    /**
     * 设置单个配置属性
     */
    private static void setProperty(String key, String value) {
        try {
            switch (key) {
                case "debug":
                    DEBUG = Boolean.parseBoolean(value);
                    break;
                case "hw_sha":
                    HW_SHA_ENABLED = Boolean.parseBoolean(value);
                    break;
                case "window_size_ms":
                    WINDOW_SIZE_MS = Long.parseLong(value);
                    WINDOW_SIZE_NS = WINDOW_SIZE_MS * 1_000_000;
                    break;
                case "ewma_alpha":
                    EWMA_ALPHA = Double.parseDouble(value);
                    break;
                case "downgrade_threshold":
                    DOWNGRADE_THRESHOLD = Double.parseDouble(value);
                    break;
                case "token_pool_size":
                    TOKEN_POOL_SIZE = Integer.parseInt(value);
                    break;
                case "token_expiry_ms":
                    TOKEN_EXPIRY_MS = Long.parseLong(value);
                    break;
                case "fast_path":
                    FAST_PATH_ENABLED = Boolean.parseBoolean(value);
                    break;
                case "perf_monitor":
                    PERF_MONITOR_ENABLED = Boolean.parseBoolean(value);
                    break;
                case "stats_interval_sec":
                    STATS_INTERVAL_SEC = Integer.parseInt(value);
                    break;
                default:
                    System.err.println("[T²-Cap] 未知配置项: " + key);
            }
        } catch (Exception e) {
            System.err.println("[T²-Cap] 配置项解析失败: " + key + "=" + value);
        }
    }
    
    /**
     * 打印当前配置
     */
    public static void printConfig() {
        System.out.println("========== T²-Cap Configuration ==========");
        System.out.println("DEBUG: " + DEBUG);
        System.out.println("NATIVE_LOADED: " + NATIVE_LOADED);
        System.out.println("HW_SHA_ENABLED: " + HW_SHA_ENABLED);
        System.out.println("WINDOW_SIZE_MS: " + WINDOW_SIZE_MS);
        System.out.println("EWMA_ALPHA: " + EWMA_ALPHA);
        System.out.println("DOWNGRADE_THRESHOLD: " + DOWNGRADE_THRESHOLD);
        System.out.println("TOKEN_POOL_SIZE: " + TOKEN_POOL_SIZE);
        System.out.println("TOKEN_EXPIRY_MS: " + TOKEN_EXPIRY_MS);
        System.out.println("FAST_PATH_ENABLED: " + FAST_PATH_ENABLED);
        System.out.println("PERF_MONITOR_ENABLED: " + PERF_MONITOR_ENABLED);
        System.out.println("==========================================");
    }
}
