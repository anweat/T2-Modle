cmake_minimum_required(VERSION 3.15)
project(t2cap-native C)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)

# 查找JNI
find_package(JNI REQUIRED)
include_directories(${JNI_INCLUDE_DIRS})

# 包含目录
include_directories(${CMAKE_CURRENT_SOURCE_DIR}/include)

# 源文件
set(SOURCES
    core/t2_validation.c
    jni/t2_jni.c
)

# 创建共享库
add_library(t2core SHARED ${SOURCES})

# 链接JNI
target_link_libraries(t2core ${JNI_LIBRARIES})

# 检测CPU特性
include(CheckCXXCompilerFlag)

# 检测SHA-NI支持
if(MSVC)
    # Windows/MSVC
    set(CMAKE_C_FLAGS "${CMAKE_C_FLAGS} /arch:AVX2")
else()
    # GCC/Clang
    set(CMAKE_C_FLAGS "${CMAKE_C_FLAGS} -march=native -msha")
endif()

# 优化选项
if(CMAKE_BUILD_TYPE MATCHES Release)
    if(MSVC)
        set(CMAKE_C_FLAGS_RELEASE "${CMAKE_C_FLAGS_RELEASE} /O2")
    else()
        set(CMAKE_C_FLAGS_RELEASE "${CMAKE_C_FLAGS_RELEASE} -O3 -flto")
    endif()
endif()

# 设置输出目录
set_target_properties(t2core PROPERTIES
    LIBRARY_OUTPUT_DIRECTORY ${CMAKE_BINARY_DIR}/lib
    RUNTIME_OUTPUT_DIRECTORY ${CMAKE_BINARY_DIR}/bin
)

# Windows特殊处理
if(WIN32)
    set_target_properties(t2core PROPERTIES
        PREFIX ""
        SUFFIX ".dll"
    )
endif()

# 安装规则
install(TARGETS t2core
    LIBRARY DESTINATION lib
    RUNTIME DESTINATION bin
)

# 打印配置信息
message(STATUS "========== T2-Cap Native Build Configuration ==========")
message(STATUS "Build Type: ${CMAKE_BUILD_TYPE}")
message(STATUS "C Compiler: ${CMAKE_C_COMPILER}")
message(STATUS "C Flags: ${CMAKE_C_FLAGS}")
message(STATUS "JNI Include Dirs: ${JNI_INCLUDE_DIRS}")
message(STATUS "========================================================")
