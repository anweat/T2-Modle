/*
 * T²-Cap Native核心头文件
 * 定义核心数据结构和函数接口
 */

#ifndef T2_CORE_H
#define T2_CORE_H

#include <stdint.h>
#include <stdbool.h>

#ifdef __cplusplus
extern "C" {
#endif

// ========== 数据结构定义 ==========

/**
 * Token结构
 */
typedef struct {
    uint64_t token;
    uint64_t timestamp;
    uint32_t window_id;
    uint32_t seq;
    uint8_t  mac[32];  // SHA-256 MAC
} t2_token_t;

/**
 * 时间窗统计
 */
typedef struct {
    uint64_t window_start;
    uint32_t request_count;
    double   ewma_value;
    double   decay_factor;
} t2_time_window_t;

/**
 * 全局配置
 */
typedef struct {
    bool     hw_sha_available;
    bool     use_ewma;
    double   ewma_alpha;
    uint64_t window_size_ns;
    double   downgrade_threshold;
} t2_config_t;

/**
 * 性能计数器
 */
typedef struct {
    uint64_t total_validations;
    uint64_t successful_validations;
    uint64_t failed_validations;
    uint64_t avg_cycles;
    uint64_t max_cycles;
    uint64_t min_cycles;
} t2_perf_counters_t;

// ========== 核心函数 ==========

/**
 * 初始化T2核心
 */
bool t2_init(const t2_config_t* config);

/**
 * 清理资源
 */
void t2_cleanup(void);

/**
 * 验证token
 */
bool t2_validate_token(uint64_t token, uint64_t epoch);

/**
 * 检查时间窗
 */
bool t2_check_time_window(uint64_t page_key);

/**
 * 更新epoch
 */
void t2_update_epoch(void);

/**
 * 获取当前epoch
 */
uint64_t t2_get_epoch(void);

// ========== 性能计数 ==========

/**
 * 获取CPU周期计数
 */
uint64_t t2_get_cycle_count(void);

/**
 * 获取性能统计
 */
t2_perf_counters_t t2_get_perf_counters(void);

/**
 * 重置性能计数器
 */
void t2_reset_perf_counters(void);

// ========== 密码学函数 ==========

/**
 * SHA-256 MAC计算
 */
bool t2_sha256_mac(const uint8_t* data, size_t data_len,
                   const uint8_t* key, size_t key_len,
                   uint8_t mac[32]);

/**
 * 检测硬件特性
 */
bool t2_detect_hw_features(void);

#ifdef __cplusplus
}
#endif

#endif // T2_CORE_H
