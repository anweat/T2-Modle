/*
 * T²-Cap JNI接口实现
 * Java和Native之间的桥接层
 */

#include <jni.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "t2_core.h"

// 全局变量
static t2_config_t g_config;
static bool g_initialized = false;
static uint64_t g_global_epoch = 0;

/**
 * JNI_OnLoad - 库加载时调用
 */
JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void* reserved) {
    printf("[T2-Native] Loading T2-Cap native library...\n");
    
    // 初始化配置
    memset(&g_config, 0, sizeof(t2_config_t));
    g_config.hw_sha_available = t2_detect_hw_features();
    g_config.use_ewma = true;
    g_config.ewma_alpha = 0.3;
    g_config.window_size_ns = 100 * 1000000; // 100ms
    g_config.downgrade_threshold = 0.8;
    
    // 初始化核心
    if (t2_init(&g_config)) {
        g_initialized = true;
        g_global_epoch = t2_get_cycle_count();
        printf("[T2-Native] T2-Cap core initialized successfully\n");
        printf("[T2-Native] Hardware SHA: %s\n", 
               g_config.hw_sha_available ? "Available" : "Not Available");
        return JNI_VERSION_1_8;
    } else {
        fprintf(stderr, "[T2-Native] Failed to initialize T2-Cap core\n");
        return JNI_ERR;
    }
}

/**
 * JNI_OnUnload - 库卸载时调用
 */
JNIEXPORT void JNICALL JNI_OnUnload(JavaVM* vm, void* reserved) {
    printf("[T2-Native] Unloading T2-Cap native library...\n");
    
    if (g_initialized) {
        t2_cleanup();
        
        // 打印性能统计
        t2_perf_counters_t counters = t2_get_perf_counters();
        printf("[T2-Native] Performance Statistics:\n");
        printf("  Total Validations: %lu\n", counters.total_validations);
        printf("  Successful: %lu\n", counters.successful_validations);
        printf("  Failed: %lu\n", counters.failed_validations);
        printf("  Avg Cycles: %lu\n", counters.avg_cycles);
        
        g_initialized = false;
    }
}

/**
 * Java方法: T2Token.validateTokenNative
 */
JNIEXPORT jboolean JNICALL
Java_com_t2cap_core_T2Token_validateTokenNative(JNIEnv* env, jclass clazz,
                                                jlong token, jlong epoch) {
    if (!g_initialized) {
        return JNI_FALSE;
    }
    
    bool valid = t2_validate_token((uint64_t)token, (uint64_t)epoch);
    return valid ? JNI_TRUE : JNI_FALSE;
}

/**
 * Java方法: T2Token.updateEpochNative
 */
JNIEXPORT void JNICALL
Java_com_t2cap_core_T2Token_updateEpochNative(JNIEnv* env, jclass clazz) {
    if (!g_initialized) {
        return;
    }
    
    t2_update_epoch();
    g_global_epoch = t2_get_epoch();
}
