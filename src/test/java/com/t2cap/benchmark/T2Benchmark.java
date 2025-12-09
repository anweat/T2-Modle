package com.t2cap.benchmark;

import com.t2cap.core.T2Token;
import com.t2cap.core.TimeWindowManager;
import org.openjdk.jmh.annotations.*;

import java.util.concurrent.TimeUnit;

/**
 * T²-Cap性能基准测试
 */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 5, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
public class T2Benchmark {
    
    @Setup
    public void setup() {
        TimeWindowManager.reset();
    }
    
    /**
     * 基准测试: Token获取
     */
    @Benchmark
    public long benchmarkTokenAcquisition() {
        return T2Token.getCurrentToken();
    }
    
    /**
     * 基准测试: Token验证
     */
    @Benchmark
    public boolean benchmarkTokenValidation() {
        return T2Token.validateToken();
    }
    
    /**
     * 基准测试: 时间窗检查
     */
    @Benchmark
    public boolean benchmarkTimeWindowCheck() {
        return TimeWindowManager.checkAndUpdate(12345L);
    }
    
    /**
     * 基准测试: 完整验证流程
     */
    @Benchmark
    public boolean benchmarkFullValidation() {
        long token = T2Token.getCurrentToken();
        boolean windowOk = TimeWindowManager.checkAndUpdate(token >> 32);
        return windowOk && T2Token.validateToken();
    }
}
