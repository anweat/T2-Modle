# T²-Cap Agent 示例应用

## 示例1: 保护Unsafe操作

```java
import sun.misc.Unsafe;
import java.lang.reflect.Field;

public class UnsafeExample {
    public static void main(String[] args) throws Exception {
        // 获取Unsafe实例
        Field f = Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        Unsafe unsafe = (Unsafe) f.get(null);
        
        // 分配堆外内存
        long address = unsafe.allocateMemory(1024);
        
        try {
            // T²-Cap会自动拦截并验证这些操作
            unsafe.putByte(address, (byte) 42);
            byte value = unsafe.getByte(address);
            
            System.out.println("Value: " + value);
        } finally {
            unsafe.freeMemory(address);
        }
    }
}
```

运行:
```bash
java -javaagent:target/jvm-t2-agent-1.0.0-SNAPSHOT.jar UnsafeExample
```

## 示例2: 自定义配置

创建配置文件 `my-t2cap.properties`:
```properties
debug=true
window_size_ms=200
downgrade_threshold=0.9
token_pool_size=2048
```

运行:
```bash
java -javaagent:target/jvm-t2-agent-1.0.0-SNAPSHOT.jar=config=my-t2cap.properties YourApp
```

## 示例3: 监控和调试

启用调试模式查看详细信息:
```bash
java -javaagent:target/jvm-t2-agent-1.0.0-SNAPSHOT.jar=debug=true,perf_monitor=true YourApp
```

输出示例:
```
╔════════════════════════════════════════════════════════╗
║  T²-Cap Security Agent Loaded                          ║
║  时间窗能力安全模型 - 权限资源化实现                      ║
╠════════════════════════════════════════════════════════╣
║  模式: 硬件加速(SHA-NI)                                 ║
║  时间窗: 100ms                                         ║
║  降级阈值: 0.8                                         ║
╚════════════════════════════════════════════════════════╝
[T²-Cap] Native库加载成功
[T²-Cap] 转换类: sun/misc/Unsafe
[T²-Cap] 插桩方法: sun/misc/Unsafe.putByte(JB)V
```

## 示例4: Spring Boot集成

在 `application.properties` 中配置JVM参数:
```properties
# JVM Options
java.options=-javaagent:lib/jvm-t2-agent-1.0.0-SNAPSHOT.jar=window_size_ms=150
```

或在启动脚本中:
```bash
#!/bin/bash
JAVA_OPTS="-javaagent:lib/jvm-t2-agent-1.0.0-SNAPSHOT.jar"
JAVA_OPTS="$JAVA_OPTS -Xms512m -Xmx2g"
java $JAVA_OPTS -jar myapp.jar
```

## 示例5: 性能调优

高吞吐场景配置:
```properties
window_size_ms=50        # 更短的时间窗
token_pool_size=4096     # 更大的Token池
fast_path=true           # 启用快速路径
downgrade_threshold=0.9  # 更宽松的阈值
```

高安全场景配置:
```properties
window_size_ms=200       # 更长的时间窗
token_expiry_ms=3000     # 更短的过期时间
downgrade_threshold=0.6  # 更严格的阈值
```

## 故障排查

### 问题1: Native库加载失败

**症状**: 
```
[T²-Cap] 警告: Native库加载失败, 使用纯Java模式
```

**解决方案**:
1. 确保Native库在正确的路径
2. 检查库的架构匹配(32位/64位)
3. 验证依赖库是否完整

### 问题2: 性能下降明显

**症状**: 应用吞吐量下降超过5%

**解决方案**:
1. 增加 `token_pool_size`
2. 启用 `fast_path=true`
3. 调整 `window_size_ms` 为更大值

### 问题3: 频繁降级

**症状**: 
```
[T²-Cap] DOWNGRADE - Page: xxx, EWMA: 0.85
```

**解决方案**:
1. 增加 `downgrade_threshold`
2. 减小 `ewma_alpha` (降低敏感度)
3. 增加 `window_size_ms`
