#!/bin/bash
# T2-Cap构建脚本 - Linux/Mac版本

set -e

echo "========================================"
echo "  T2-Cap Agent Build Script"
echo "========================================"

BUILD_DIR="build"
NATIVE_DIR="src/native"

# 检查Maven
if ! command -v mvn &> /dev/null; then
    echo "[ERROR] Maven not found in PATH"
    exit 1
fi

# 检查CMake
SKIP_NATIVE=0
if ! command -v cmake &> /dev/null; then
    echo "[WARNING] CMake not found, skipping native build"
    SKIP_NATIVE=1
fi

# 清理旧的构建
echo "[STEP 1] Cleaning old builds..."
rm -rf target
rm -rf ${NATIVE_DIR}/${BUILD_DIR}

# 编译Native库
if [ $SKIP_NATIVE -eq 0 ]; then
    echo "[STEP 2] Building native library..."
    cd ${NATIVE_DIR}
    mkdir -p ${BUILD_DIR}
    cd ${BUILD_DIR}
    
    cmake -DCMAKE_BUILD_TYPE=Release ..
    cmake --build . --config Release
    
    cd ../../..
    
    # 复制生成的库到资源目录
    mkdir -p src/main/resources/native
    if [ -f "${NATIVE_DIR}/${BUILD_DIR}/lib/libt2core.so" ]; then
        cp "${NATIVE_DIR}/${BUILD_DIR}/lib/libt2core.so" src/main/resources/native/
    elif [ -f "${NATIVE_DIR}/${BUILD_DIR}/lib/libt2core.dylib" ]; then
        cp "${NATIVE_DIR}/${BUILD_DIR}/lib/libt2core.dylib" src/main/resources/native/
    fi
    
    echo "[INFO] Native library built successfully"
else
    echo "[INFO] Skipping native build"
fi

# 编译Java代码
echo "[STEP 3] Building Java Agent..."
mvn clean package -DskipTests

# 显示构建结果
echo ""
echo "========================================"
echo "  Build Complete!"
echo "========================================"
echo "  Agent JAR: target/jvm-t2-agent-1.0.0-SNAPSHOT.jar"
if [ $SKIP_NATIVE -eq 0 ]; then
    echo "  Native Library: src/main/resources/native/"
fi
echo ""
echo "Usage:"
echo "  java -javaagent:target/jvm-t2-agent-1.0.0-SNAPSHOT.jar YourApp"
echo "========================================"

exit 0
