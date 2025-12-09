package com.t2cap.agent;

import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * T²-Cap方法访问器
 * 在方法入口处插入token验证代码
 * 实现时间窗能力的安全检查
 */
public class T2MethodVisitor extends MethodVisitor {
    
    private final String className;
    private final String methodName;
    private final String descriptor;
    private final int access;
    
    public T2MethodVisitor(int api, MethodVisitor mv, int access,
                          String methodName, String descriptor, String className) {
        super(api, mv);
        this.access = access;
        this.methodName = methodName;
        this.descriptor = descriptor;
        this.className = className;
    }
    
    @Override
    public void visitCode() {
        super.visitCode();
        
        // 在方法开始处插入token检查
        insertTokenValidation();
    }
    
    /**
     * 插入token验证代码
     * 生成的字节码等价于:
     * if (!T2Token.validateToken()) {
     *     throw new SecurityException("T2: Token validation failed");
     * }
     */
    private void insertTokenValidation() {
        // 调用T2Token.validateToken()方法
        mv.visitMethodInsn(
            Opcodes.INVOKESTATIC,
            "com/t2cap/core/T2Token",
            "validateToken",
            "()Z",
            false
        );
        
        // 如果返回true,跳转到continueLabel继续执行
        Label continueLabel = new Label();
        mv.visitJumpInsn(Opcodes.IFNE, continueLabel);
        
        // 返回false时,抛出SecurityException
        mv.visitTypeInsn(Opcodes.NEW, "java/lang/SecurityException");
        mv.visitInsn(Opcodes.DUP);
        
        // 构造异常消息
        mv.visitLdcInsn("T2-Cap: Token validation failed for " + 
                       className.replace('/', '.') + "." + methodName);
        
        // 调用SecurityException构造函数
        mv.visitMethodInsn(
            Opcodes.INVOKESPECIAL,
            "java/lang/SecurityException",
            "<init>",
            "(Ljava/lang/String;)V",
            false
        );
        
        // 抛出异常
        mv.visitInsn(Opcodes.ATHROW);
        
        // 继续标签
        mv.visitLabel(continueLabel);
        
        // 栈帧映射(对于Java 7+需要)
        if ((access & Opcodes.ACC_STATIC) != 0) {
            // 静态方法
            mv.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
        } else {
            // 实例方法,栈上有this
            mv.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
        }
    }
}
