LOCAL_PATH := $(call my-dir)

# Pre-built strongSwan libraries
include $(CLEAR_VARS)
LOCAL_MODULE := strongswan
LOCAL_SRC_FILES := ../../../jniLibs/$(TARGET_ARCH_ABI)/libstrongswan.so
include $(PREBUILT_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE := charon
LOCAL_SRC_FILES := ../../../jniLibs/$(TARGET_ARCH_ABI)/libcharon.so
include $(PREBUILT_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE := ipsec
LOCAL_SRC_FILES := ../../../jniLibs/$(TARGET_ARCH_ABI)/libipsec.so
include $(PREBUILT_SHARED_LIBRARY)

# IKEv2 Native Bridge
include $(CLEAR_VARS)

LOCAL_MODULE := ikev2native
LOCAL_SRC_FILES := ikev2_native.c
LOCAL_C_INCLUDES := $(LOCAL_PATH)/include

LOCAL_CFLAGS := -Wall -Wextra -O2 -fvisibility=hidden

LOCAL_LDLIBS := -llog -landroid -ldl
LOCAL_SHARED_LIBRARIES := strongswan charon ipsec

include $(BUILD_SHARED_LIBRARY)
