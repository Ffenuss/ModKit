LOCAL_PATH := $(call my-dir)
include $(CLEAR_VARS)
LOCAL_MODULE := polar_route
LOCAL_SRC_FILES := route.c
include $(BUILD_SHARED_LIBRARY)
