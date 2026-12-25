LOCAL_PATH := $(call my-dir)
FFMPEG_DIR := $(LOCAL_PATH)/ffmpeg/$(TARGET_ARCH_ABI)

ifeq ($(wildcard $(FFMPEG_DIR)/lib/libavcodec.a),)
$(error FFmpeg for $(TARGET_ARCH_ABI) is missing: run extension/decoder/build_ffmpeg.sh first (see extension/decoder/README.md))
endif

define ffmpeg_lib
include $(CLEAR_VARS)
LOCAL_MODULE := $(1)
LOCAL_SRC_FILES := ffmpeg/$(TARGET_ARCH_ABI)/lib/lib$(1).a
LOCAL_EXPORT_C_INCLUDES := $(FFMPEG_DIR)/include
include $(PREBUILT_STATIC_LIBRARY)
endef

$(eval $(call ffmpeg_lib,avformat))
$(eval $(call ffmpeg_lib,avcodec))
$(eval $(call ffmpeg_lib,swresample))
$(eval $(call ffmpeg_lib,avutil))

include $(CLEAR_VARS)
LOCAL_MODULE := swandecoder
LOCAL_SRC_FILES := swan_decoder.c
LOCAL_CFLAGS := -O2 -Wall
LOCAL_STATIC_LIBRARIES := avformat avcodec swresample avutil
LOCAL_LDLIBS := -llog -lm
# Keep FFmpeg's symbols private and align segments for 16 KB page devices.
LOCAL_LDFLAGS := -Wl,--exclude-libs,ALL -Wl,-z,max-page-size=16384
include $(BUILD_SHARED_LIBRARY)
