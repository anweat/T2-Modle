package com.t2cap.agent;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.IllegalClassFormatException;
import java.security.ProtectionDomain;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * T²-Cap字节码转换器
 * 对关键类进行字节码插桩,实现时间窗能力验证
 */
public class T2ClassTransformer implements ClassFileTransformer {
    
    // 需要保护的目标类
    private static final Set<String> TARGET_CLASSES = new HashSet<>(Arrays.asList(
        "sun/misc/Unsafe",
        "jdk/internal/misc/Unsafe",
        "java/nio/DirectByteBuffer",
        "java/nio/channels/FileChannel",
        "java/nio/channels/SocketChannel",
        "java/net/Socket",
        "java/net/ServerSocket"
    ));
    
    // 跳过的包前缀(避免递归转换)
    private static final String[] SKIP_PREFIXES = {
        "com/t2cap/",
        "java/lang/",
        "sun/reflect/",
        "jdk/internal/reflect/"
    };
    
    @Override
    public byte[] transform(ClassLoader loader,
                          String className,
                          Class<?> classBeingRedefined,
                          ProtectionDomain protectionDomain,
                          byte[] classfileBuffer) throws IllegalClassFormatException {
        
        // 快速路径: 跳过不需要转换的类
        if (className == null || shouldSkip(className)) {
            return null;
        }
        
        // 检查是否是目标类
        if (!TARGET_CLASSES.contains(className)) {
            return null;
        }
        
        try {
            if (T2Config.DEBUG) {
                System.out.println("[T²-Cap] 转换类: " + className);
            }
            
            ClassReader cr = new ClassReader(classfileBuffer);
            ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
            ClassVisitor cv = new T2ClassVisitor(cw, className);
            
            cr.accept(cv, ClassReader.EXPAND_FRAMES);
            
            byte[] transformedBytes = cw.toByteArray();
            
            if (T2Config.DEBUG) {
                System.out.println("[T²-Cap] 类转换成功: " + className);
            }
            
            return transformedBytes;
            
        } catch (Exception e) {
            System.err.println("[T²-Cap] 类转换失败: " + className);
            if (T2Config.DEBUG) {
                e.printStackTrace();
            }
            return null;
        }
    }
    
    /**
     * 判断是否应该跳过该类
     */
    private boolean shouldSkip(String className) {
        for (String prefix : SKIP_PREFIXES) {
            if (className.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }
}
