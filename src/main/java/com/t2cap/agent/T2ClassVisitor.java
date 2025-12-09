package com.t2cap.agent;

import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * T²-Cap类访问器
 * 识别并转换需要保护的方法
 */
public class T2ClassVisitor extends ClassVisitor {
    
    private final String className;
    
    // 定义需要保护的方法映射
    private static final Map<String, List<String>> TARGET_METHODS = new HashMap<>();
    
    static {
        // sun.misc.Unsafe的危险方法
        TARGET_METHODS.put("sun/misc/Unsafe", Arrays.asList(
            "putByte", "putShort", "putInt", "putLong",
            "putFloat", "putDouble", "putChar", "putBoolean", "putObject",
            "getByte", "getShort", "getInt", "getLong",
            "getFloat", "getDouble", "getChar", "getBoolean", "getObject",
            "allocateMemory", "reallocateMemory", "freeMemory",
            "copyMemory"
        ));
        
        // jdk.internal.misc.Unsafe的危险方法
        TARGET_METHODS.put("jdk/internal/misc/Unsafe", Arrays.asList(
            "putByte", "putShort", "putInt", "putLong",
            "putFloat", "putDouble", "putChar", "putBoolean", "putObject",
            "getByte", "getShort", "getInt", "getLong",
            "getFloat", "getDouble", "getChar", "getBoolean", "getObject",
            "allocateMemory", "reallocateMemory", "freeMemory",
            "copyMemory"
        ));
        
        // FileChannel的IO方法
        TARGET_METHODS.put("java/nio/channels/FileChannel", Arrays.asList(
            "write", "read", "map", "transferFrom", "transferTo"
        ));
        
        // SocketChannel的网络IO方法
        TARGET_METHODS.put("java/nio/channels/SocketChannel", Arrays.asList(
            "write", "read", "connect"
        ));
        
        // Socket的网络方法
        TARGET_METHODS.put("java/net/Socket", Arrays.asList(
            "connect", "bind", "getInputStream", "getOutputStream"
        ));
    }
    
    public T2ClassVisitor(ClassVisitor cv, String className) {
        super(Opcodes.ASM9, cv);
        this.className = className;
    }
    
    @Override
    public MethodVisitor visitMethod(int access, String name, String descriptor,
                                    String signature, String[] exceptions) {
        MethodVisitor mv = super.visitMethod(access, name, descriptor, signature, exceptions);
        
        if (mv == null) {
            return null;
        }
        
        // 检查是否需要插桩
        if (shouldInstrument(className, name)) {
            if (T2Config.DEBUG) {
                System.out.println("[T²-Cap] 插桩方法: " + className + "." + name + descriptor);
            }
            return new T2MethodVisitor(Opcodes.ASM9, mv, access, name, descriptor, className);
        }
        
        return mv;
    }
    
    /**
     * 判断方法是否需要插桩
     */
    private boolean shouldInstrument(String className, String methodName) {
        List<String> methods = TARGET_METHODS.get(className);
        if (methods == null) {
            return false;
        }
        
        return methods.contains(methodName);
    }
}
