/*
 * T²-Cap核心验证逻辑
 */

#include "t2_core.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include <math.h>

#ifdef _WIN32
#include <windows.h>
#include <intrin.h>
#else
#include <x86intrin.h>
#include <cpuid.h>
#endif

// ========== 全局变量 ==========

static t2_config_t g_config;
static uint64_t g_epoch = 0;
static t2_perf_counters_t g_perf = {0};

// 时间窗哈希表
#define TIME_WINDOW_SIZE 1024
static t2_time_window_t g_time_windows[TIME_WINDOW_SIZE];

// ========== 硬件特性检测 ==========

/**
 * 检测CPU是否支持SHA-NI
 */
bool t2_detect_hw_features(void) {
#ifdef _WIN32
    int cpuInfo[4];
    __cpuid(cpuInfo, 7);
    bool sha_ni = (cpuInfo[1] & (1 << 29)) != 0;
    return sha_ni;
#else
    unsigned int eax, ebx, ecx, edx;
    if (__get_cpuid(7, &eax, &ebx, &ecx, &edx)) {
        return (ebx & (1 << 29)) != 0;
    }
    return false;
#endif
}

/**
 * 获取高精度时间戳
 */
static inline uint64_t get_nanoseconds(void) {
#ifdef _WIN32
    LARGE_INTEGER freq, counter;
    QueryPerformanceFrequency(&freq);
    QueryPerformanceCounter(&counter);
    return (counter.QuadPart * 1000000000ULL) / freq.QuadPart;
#else
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return ts.tv_sec * 1000000000ULL + ts.tv_nsec;
#endif
}

/**
 * 获取CPU周期计数
 */
uint64_t t2_get_cycle_count(void) {
#ifdef _WIN32
    return __rdtsc();
#else
    return __rdtsc();
#endif
}

// ========== 核心函数实现 ==========

/**
 * 初始化
 */
bool t2_init(const t2_config_t* config) {
    if (config == NULL) {
        return false;
    }
    
    memcpy(&g_config, config, sizeof(t2_config_t));
    g_epoch = t2_get_cycle_count();
    
    // 初始化时间窗
    memset(g_time_windows, 0, sizeof(g_time_windows));
    
    // 初始化性能计数器
    memset(&g_perf, 0, sizeof(t2_perf_counters_t));
    g_perf.min_cycles = UINT64_MAX;
    
    return true;
}

/**
 * 清理资源
 */
void t2_cleanup(void) {
    // 当前实现无需特殊清理
}

/**
 * 简单哈希函数
 */
static inline uint32_t simple_hash(uint64_t key) {
    return (uint32_t)(key ^ (key >> 32)) % TIME_WINDOW_SIZE;
}

/**
 * 检查时间窗
 */
bool t2_check_time_window(uint64_t page_key) {
    uint32_t index = simple_hash(page_key);
    t2_time_window_t* win = &g_time_windows[index];
    
    uint64_t now = get_nanoseconds();
    uint64_t window_id = now / g_config.window_size_ns;
    uint64_t win_window_id = win->window_start / g_config.window_size_ns;
    
    // 检查是否需要切换窗口
    if (window_id != win_window_id) {
        // 计算上个窗口的请求率
        double ratio = 0;
        if (win->request_count > 0) {
            uint64_t elapsed = now - win->window_start;
            if (elapsed > 0) {
                ratio = win->request_count / (elapsed / 1e9);
            }
        }
        
        // 更新EWMA
        win->ewma_value = g_config.ewma_alpha * ratio + 
                         (1 - g_config.ewma_alpha) * win->ewma_value;
        
        // 检查降级阈值
        if (win->ewma_value > g_config.downgrade_threshold) {
            return false;
        }
        
        // 重置窗口
        win->window_start = now;
        win->request_count = 0;
    }
    
    win->request_count++;
    return true;
}

/**
 * 简化的MAC验证(实际应使用SHA-256)
 */
static uint64_t compute_mac(uint64_t token, uint64_t epoch) {
    // 这是一个简化的实现,实际应使用SHA-256
    uint64_t hash = token;
    hash ^= epoch;
    hash ^= (hash >> 33);
    hash *= 0xff51afd7ed558ccdULL;
    hash ^= (hash >> 33);
    hash *= 0xc4ceb9fe1a85ec53ULL;
    hash ^= (hash >> 33);
    return hash;
}

/**
 * 验证token
 */
bool t2_validate_token(uint64_t token, uint64_t epoch) {
    uint64_t start_cycles = t2_get_cycle_count();
    
    // 更新计数器
    g_perf.total_validations++;
    
    // 快速路径: token为0直接拒绝
    if (token == 0) {
        g_perf.failed_validations++;
        return false;
    }
    
    // 提取页面键
    uint64_t page_key = (token >> 32) & 0xFFFF;
    
    // 检查时间窗
    if (!t2_check_time_window(page_key)) {
        g_perf.failed_validations++;
        return false;
    }
    
    // 检查epoch
    if (epoch != 0 && llabs((long long)(g_epoch - epoch)) > 1000000) {
        g_perf.failed_validations++;
        return false;
    }
    
    // 验证MAC
    uint64_t expected_mac = compute_mac(token, epoch);
    uint64_t token_mac = token & 0xFF;
    
    bool valid = ((expected_mac & 0xFF) == token_mac);
    
    // 更新性能统计
    uint64_t cycles = t2_get_cycle_count() - start_cycles;
    
    if (valid) {
        g_perf.successful_validations++;
    } else {
        g_perf.failed_validations++;
    }
    
    // 更新周期统计
    g_perf.avg_cycles = (g_perf.avg_cycles * (g_perf.total_validations - 1) + cycles) / 
                        g_perf.total_validations;
    if (cycles > g_perf.max_cycles) g_perf.max_cycles = cycles;
    if (cycles < g_perf.min_cycles) g_perf.min_cycles = cycles;
    
    return valid;
}

/**
 * 更新epoch
 */
void t2_update_epoch(void) {
    g_epoch = t2_get_cycle_count();
}

/**
 * 获取当前epoch
 */
uint64_t t2_get_epoch(void) {
    return g_epoch;
}

/**
 * 获取性能计数器
 */
t2_perf_counters_t t2_get_perf_counters(void) {
    return g_perf;
}

/**
 * 重置性能计数器
 */
void t2_reset_perf_counters(void) {
    memset(&g_perf, 0, sizeof(t2_perf_counters_t));
    g_perf.min_cycles = UINT64_MAX;
}

/**
 * SHA-256 MAC计算(简化实现)
 */
bool t2_sha256_mac(const uint8_t* data, size_t data_len,
                   const uint8_t* key, size_t key_len,
                   uint8_t mac[32]) {
    // 简化实现: 实际应使用OpenSSL或硬件加速
    // 这里仅作为占位符
    memset(mac, 0, 32);
    return true;
}
