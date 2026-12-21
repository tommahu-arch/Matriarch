/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

/* JNI entry points of librclone.so, for me.zhanghai.android.files.rclone.RcloneNative. */

#include <jni.h>
#include <stdlib.h>
#include <stdio.h>
#include <string.h>

#include "_cgo_export.h"

JNIEXPORT void JNICALL
Java_me_zhanghai_android_files_rclone_RcloneNative_initialize(JNIEnv *env, jclass clazz) {
    RcloneInitialize();
}

/* Takes and returns UTF-8 bytes (NewStringUTF only knows modified UTF-8). The result is the status
 * as decimal digits, a newline and the output. */
JNIEXPORT jbyteArray JNICALL
Java_me_zhanghai_android_files_rclone_RcloneNative_rpc(JNIEnv *env, jclass clazz,
                                                        jbyteArray method, jbyteArray input) {
    jsize methodLength = (*env)->GetArrayLength(env, method);
    jsize inputLength = (*env)->GetArrayLength(env, input);
    char *methodCopy = malloc(methodLength + 1);
    char *inputCopy = malloc(inputLength + 1);
    if (!methodCopy || !inputCopy) {
        free(methodCopy);
        free(inputCopy);
        return NULL;
    }
    (*env)->GetByteArrayRegion(env, method, 0, methodLength, (jbyte *) methodCopy);
    (*env)->GetByteArrayRegion(env, input, 0, inputLength, (jbyte *) inputCopy);
    methodCopy[methodLength] = 0;
    inputCopy[inputLength] = 0;

    struct RcloneRPCResult result = RcloneRPC(methodCopy, inputCopy);
    free(methodCopy);
    free(inputCopy);

    char status[16];
    int statusLength = snprintf(status, sizeof(status), "%d\n", result.Status);
    size_t outputLength = strlen(result.Output);
    jbyteArray array = (*env)->NewByteArray(env, statusLength + outputLength);
    if (array) {
        (*env)->SetByteArrayRegion(env, array, 0, statusLength, (jbyte *) status);
        (*env)->SetByteArrayRegion(env, array, statusLength, outputLength,
                                   (jbyte *) result.Output);
    }
    RcloneFreeString(result.Output);
    return array;
}
