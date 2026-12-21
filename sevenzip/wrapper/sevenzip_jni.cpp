// Copyright (c) 2026 tommahu and Claude
//
// JNI bridge between Matriarch and 7-Zip's format library (lib7zip.so, the Linux "7z.so" bundle). It talks to the
// library through its COM-like interfaces (IInArchive, IArchiveExtractCallback, ...) and to Kotlin through the
// interfaces SevenZipInput, SevenZipOutput, SevenZipCallbacks and SevenZipExtractSink of
// me.zhanghai.android.files.provider.archive.sevenzip. Java exceptions thrown by a callback are kept, the operation
// is failed with E_FAIL and the exception is rethrown when the native call returns.
//
// GPL-3.0 (Matriarch); links against 7-Zip (LGPL 2.1+, see sevenzip/README.md).

#include <jni.h>
#include <pthread.h>
#include <stdint.h>
#include <string.h>

#include <string>
#include <vector>

#include "Common/Common.h"
#include "Common/MyWindows.h"
#include "Common/MyInitGuid.h"
#include "Common/MyCom.h"
#include "7zip/IStream.h"
#include "7zip/IPassword.h"
#include "7zip/PropID.h"
#include "7zip/Archive/IArchive.h"

extern "C" {
HRESULT GetNumberOfFormats(UInt32 *numFormats);
HRESULT GetHandlerProperty2(UInt32 formatIndex, PROPID propID, PROPVARIANT *value);
HRESULT CreateObject(const GUID *clsid, const GUID *iid, void **outObject);
}

#define PKG "me/zhanghai/android/files/provider/archive/sevenzip/"

namespace {

// ---------------------------------------------------------------------------------------------------------------
// JNI plumbing

JavaVM *gVm = nullptr;
pthread_key_t gDetachKey;

jclass gExceptionClass = nullptr;
jmethodID gExceptionInit = nullptr;
jmethodID mInRead, mInSeek, mInSize;
jmethodID mOutWrite;
jmethodID mCbPassword, mCbProgress, mCbVolume;
jmethodID mSinkOpen, mSinkClose;
jmethodID mOutSeek, mOutSetSize;
jmethodID mSrcCount, mSrcPath, mSrcIsDir, mSrcSize, mSrcTime, mSrcAttr, mSrcOpen, mSrcClose;

// Error codes of SevenZipException.
enum {
    ERR_NEED_PASSWORD = 1,
    ERR_NOT_ARCHIVE = 2,
    ERR_UNSUPPORTED = 3,
    ERR_DATA = 4,
    ERR_CANCELLED = 5,
    ERR_IO = 6,
    ERR_WRONG_PASSWORD = 7,
};

void detachThread(void *) { gVm->DetachCurrentThread(); }

JNIEnv *getEnv() {
    JNIEnv *env = nullptr;
    if (gVm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6) == JNI_OK) {
        return env;
    }
#ifdef __ANDROID__
    gVm->AttachCurrentThread(&env, nullptr);
#else
    gVm->AttachCurrentThread(reinterpret_cast<void **>(&env), nullptr);
#endif
    // Detach when the thread ends, or the VM complains about leaked threads.
    pthread_setspecific(gDetachKey, env);
    return env;
}

void throwSevenZip(JNIEnv *env, int code, const char *message) {
    if (env->ExceptionCheck()) {
        return;
    }
    jstring text = env->NewStringUTF(message);
    jobject exception = env->NewObject(gExceptionClass, gExceptionInit, text, static_cast<jint>(code));
    env->Throw(static_cast<jthrowable>(exception));
    env->DeleteLocalRef(text);
    env->DeleteLocalRef(exception);
}

// ---------------------------------------------------------------------------------------------------------------
// Text conversion. 7-Zip uses wchar_t (UTF-32 here); Java wants UTF-16.

std::vector<jchar> wideToUtf16(const wchar_t *s, size_t length) {
    std::vector<jchar> out;
    out.reserve(length);
    for (size_t i = 0; i < length; ++i) {
        uint32_t c = static_cast<uint32_t>(s[i]);
        if (c >= 0x10000 && c <= 0x10FFFF) {
            c -= 0x10000;
            out.push_back(static_cast<jchar>(0xD800 + (c >> 10)));
            out.push_back(static_cast<jchar>(0xDC00 + (c & 0x3FF)));
        } else if (c >= 0xD800 && c <= 0xDFFF) {
            out.push_back(0xFFFD);
        } else if (c > 0x10FFFF) {
            out.push_back(0xFFFD);
        } else {
            out.push_back(static_cast<jchar>(c));
        }
    }
    return out;
}

jstring newJavaString(JNIEnv *env, const wchar_t *s, size_t length) {
    std::vector<jchar> chars = wideToUtf16(s, length);
    return env->NewString(chars.data(), static_cast<jsize>(chars.size()));
}

std::wstring toWide(JNIEnv *env, jstring s) {
    std::wstring out;
    if (s == nullptr) {
        return out;
    }
    const jsize length = env->GetStringLength(s);
    const jchar *chars = env->GetStringChars(s, nullptr);
    for (jsize i = 0; i < length; ++i) {
        uint32_t c = chars[i];
        if (c >= 0xD800 && c < 0xDC00 && i + 1 < length && chars[i + 1] >= 0xDC00 && chars[i + 1] < 0xE000) {
            c = 0x10000 + ((c - 0xD800) << 10) + (chars[i + 1] - 0xDC00);
            ++i;
        }
        out.push_back(static_cast<wchar_t>(c));
    }
    env->ReleaseStringChars(s, chars);
    return out;
}

// RAII for PROPVARIANT.
struct Prop {
    PROPVARIANT v;
    Prop() { memset(&v, 0, sizeof(v)); }
    ~Prop() { VariantClear(reinterpret_cast<VARIANTARG *>(&v)); }
    Prop(const Prop &) = delete;
    Prop &operator=(const Prop &) = delete;
};

// ---------------------------------------------------------------------------------------------------------------
// Shared state of one archive: the Kotlin callbacks and the exception thrown by one of them.

struct Context {
    jobject callbacks = nullptr;  // global ref to SevenZipCallbacks
    jthrowable pending = nullptr;  // global ref, the first exception thrown by Kotlin
    bool passwordAsked = false;
    bool passwordGiven = false;
    bool passwordRefused = false;  // Kotlin returned null: the user gave none
};

// Keeps the Java exception of a failed callback. Returns the HRESULT to fail with.
HRESULT capture(JNIEnv *env, Context *ctx) {
    jthrowable t = env->ExceptionOccurred();
    env->ExceptionClear();
    if (t != nullptr) {
        if (ctx->pending == nullptr) {
            ctx->pending = static_cast<jthrowable>(env->NewGlobalRef(t));
        }
        env->DeleteLocalRef(t);
    }
    return E_FAIL;
}

// Rethrows what capture() kept. Returns true if there was something to throw.
bool rethrow(JNIEnv *env, Context *ctx) {
    if (ctx->pending == nullptr) {
        return false;
    }
    jthrowable t = ctx->pending;
    ctx->pending = nullptr;
    env->Throw(t);
    env->DeleteGlobalRef(t);
    return true;
}

HRESULT askPassword(Context *ctx, BSTR *password) {
    JNIEnv *env = getEnv();
    ctx->passwordAsked = true;
    jstring p = static_cast<jstring>(env->CallObjectMethod(ctx->callbacks, mCbPassword));
    if (env->ExceptionCheck()) {
        return capture(env, ctx);
    }
    if (p == nullptr) {
        ctx->passwordRefused = true;
        return E_ABORT;
    }
    std::wstring w = toWide(env, p);
    env->DeleteLocalRef(p);
    ctx->passwordGiven = true;
    *password = SysAllocStringLen(w.c_str(), static_cast<UINT>(w.size()));
    return *password != nullptr || w.empty() ? S_OK : E_OUTOFMEMORY;
}

HRESULT reportProgress(Context *ctx, UInt64 completed, UInt64 total) {
    JNIEnv *env = getEnv();
    jboolean go = env->CallBooleanMethod(ctx->callbacks, mCbProgress, static_cast<jlong>(completed),
                                         static_cast<jlong>(total));
    if (env->ExceptionCheck()) {
        return capture(env, ctx);
    }
    return go ? S_OK : E_ABORT;
}

// ---------------------------------------------------------------------------------------------------------------
// Input stream backed by a Kotlin SevenZipInput.

class CJavaInStream Z7_final : public IInStream, public IStreamGetSize, public CMyUnknownImp {
    Z7_COM_UNKNOWN_IMP_3(ISequentialInStream, IInStream, IStreamGetSize)
    Z7_IFACE_COM7_IMP(ISequentialInStream)
    Z7_IFACE_COM7_IMP(IInStream)
    Z7_IFACE_COM7_IMP(IStreamGetSize)

    static const jsize kChunk = 256 * 1024;
    Context *_ctx;
    jobject _input;  // global ref
    jbyteArray _buffer;  // global ref
    pthread_mutex_t _lock;

public:
    CJavaInStream(JNIEnv *env, jobject input, Context *ctx) : _ctx(ctx) {
        _input = env->NewGlobalRef(input);
        jbyteArray local = env->NewByteArray(kChunk);
        _buffer = static_cast<jbyteArray>(env->NewGlobalRef(local));
        env->DeleteLocalRef(local);
        pthread_mutex_init(&_lock, nullptr);
    }
    ~CJavaInStream() {
        JNIEnv *env = getEnv();
        env->DeleteGlobalRef(_input);
        env->DeleteGlobalRef(_buffer);
        pthread_mutex_destroy(&_lock);
    }
};

Z7_COM7F_IMF(CJavaInStream::Read(void *data, UInt32 size, UInt32 *processedSize)) {
    if (processedSize != nullptr) {
        *processedSize = 0;
    }
    if (size == 0) {
        return S_OK;
    }
    JNIEnv *env = getEnv();
    if (size > static_cast<UInt32>(kChunk)) {
        size = static_cast<UInt32>(kChunk);
    }
    pthread_mutex_lock(&_lock);
    const jint n = env->CallIntMethod(_input, mInRead, _buffer, static_cast<jint>(0), static_cast<jint>(size));
    HRESULT result = S_OK;
    if (env->ExceptionCheck()) {
        result = capture(env, _ctx);
    } else if (n > 0) {
        env->GetByteArrayRegion(_buffer, 0, n, static_cast<jbyte *>(data));
        if (processedSize != nullptr) {
            *processedSize = static_cast<UInt32>(n);
        }
    }
    pthread_mutex_unlock(&_lock);
    return result;
}

Z7_COM7F_IMF(CJavaInStream::Seek(Int64 offset, UInt32 seekOrigin, UInt64 *newPosition)) {
    JNIEnv *env = getEnv();
    pthread_mutex_lock(&_lock);
    const jlong position = env->CallLongMethod(_input, mInSeek, static_cast<jlong>(offset),
                                               static_cast<jint>(seekOrigin));
    HRESULT result = S_OK;
    if (env->ExceptionCheck()) {
        result = capture(env, _ctx);
    } else if (position < 0) {
        result = E_FAIL;
    } else if (newPosition != nullptr) {
        *newPosition = static_cast<UInt64>(position);
    }
    pthread_mutex_unlock(&_lock);
    return result;
}

Z7_COM7F_IMF(CJavaInStream::GetSize(UInt64 *size)) {
    JNIEnv *env = getEnv();
    pthread_mutex_lock(&_lock);
    const jlong value = env->CallLongMethod(_input, mInSize);
    HRESULT result = S_OK;
    if (env->ExceptionCheck()) {
        result = capture(env, _ctx);
    } else {
        *size = static_cast<UInt64>(value);
    }
    pthread_mutex_unlock(&_lock);
    return result;
}

// ---------------------------------------------------------------------------------------------------------------
// Output stream backed by a Kotlin SevenZipOutput.

class CJavaOutStream Z7_final : public ISequentialOutStream, public CMyUnknownImp {
    Z7_COM_UNKNOWN_IMP_1(ISequentialOutStream)
    Z7_IFACE_COM7_IMP(ISequentialOutStream)

    static const jsize kChunk = 256 * 1024;
    Context *_ctx;
    jobject _output;  // global ref
    jbyteArray _buffer;  // global ref

public:
    CJavaOutStream(JNIEnv *env, jobject output, Context *ctx) : _ctx(ctx) {
        _output = env->NewGlobalRef(output);
        jbyteArray local = env->NewByteArray(kChunk);
        _buffer = static_cast<jbyteArray>(env->NewGlobalRef(local));
        env->DeleteLocalRef(local);
    }
    ~CJavaOutStream() {
        JNIEnv *env = getEnv();
        env->DeleteGlobalRef(_output);
        env->DeleteGlobalRef(_buffer);
    }
};

Z7_COM7F_IMF(CJavaOutStream::Write(const void *data, UInt32 size, UInt32 *processedSize)) {
    if (processedSize != nullptr) {
        *processedSize = 0;
    }
    JNIEnv *env = getEnv();
    const Byte *p = static_cast<const Byte *>(data);
    UInt32 done = 0;
    while (done < size) {
        const jsize n = static_cast<jsize>(size - done < static_cast<UInt32>(kChunk) ? size - done : kChunk);
        env->SetByteArrayRegion(_buffer, 0, n, reinterpret_cast<const jbyte *>(p + done));
        env->CallVoidMethod(_output, mOutWrite, _buffer, static_cast<jint>(0), static_cast<jint>(n));
        if (env->ExceptionCheck()) {
            if (processedSize != nullptr) {
                *processedSize = done;
            }
            return capture(env, _ctx);
        }
        done += static_cast<UInt32>(n);
    }
    if (processedSize != nullptr) {
        *processedSize = done;
    }
    return S_OK;
}

// ---------------------------------------------------------------------------------------------------------------
// Open callback: password, volumes (".7z.001", ".002", ...) and progress.

class COpenCallback Z7_final : public IArchiveOpenCallback, public ICryptoGetTextPassword,
                               public IArchiveOpenVolumeCallback, public CMyUnknownImp {
    Z7_COM_UNKNOWN_IMP_3(IArchiveOpenCallback, ICryptoGetTextPassword, IArchiveOpenVolumeCallback)
    Z7_IFACE_COM7_IMP(IArchiveOpenCallback)
    Z7_IFACE_COM7_IMP(ICryptoGetTextPassword)
    Z7_IFACE_COM7_IMP(IArchiveOpenVolumeCallback)

    Context *_ctx;
    std::wstring _name;

public:
    COpenCallback(Context *ctx, const std::wstring &name) : _ctx(ctx), _name(name) {}
};

Z7_COM7F_IMF(COpenCallback::SetTotal(const UInt64 *, const UInt64 *)) { return S_OK; }

Z7_COM7F_IMF(COpenCallback::SetCompleted(const UInt64 *, const UInt64 *)) { return S_OK; }

Z7_COM7F_IMF(COpenCallback::CryptoGetTextPassword(BSTR *password)) { return askPassword(_ctx, password); }

Z7_COM7F_IMF(COpenCallback::GetProperty(PROPID propID, PROPVARIANT *value)) {
    memset(value, 0, sizeof(*value));
    if (propID == kpidName && !_name.empty()) {
        value->vt = VT_BSTR;
        value->bstrVal = SysAllocStringLen(_name.c_str(), static_cast<UINT>(_name.size()));
    }
    return S_OK;
}

Z7_COM7F_IMF(COpenCallback::GetStream(const wchar_t *name, IInStream **inStream)) {
    *inStream = nullptr;
    JNIEnv *env = getEnv();
    jstring jname = newJavaString(env, name, wcslen(name));
    jobject input = env->CallObjectMethod(_ctx->callbacks, mCbVolume, jname);
    env->DeleteLocalRef(jname);
    if (env->ExceptionCheck()) {
        return capture(env, _ctx);
    }
    if (input == nullptr) {
        return S_FALSE;
    }
    CJavaInStream *stream = new CJavaInStream(env, input, _ctx);
    env->DeleteLocalRef(input);
    CMyComPtr<IInStream> ptr(stream);
    *inStream = ptr.Detach();
    return S_OK;
}

// ---------------------------------------------------------------------------------------------------------------
// Extract callback: asks the Kotlin sink for an output per item.

class CExtractCallback Z7_final : public IArchiveExtractCallback, public ICryptoGetTextPassword,
                                  public CMyUnknownImp {
    Z7_COM_UNKNOWN_IMP_2(IArchiveExtractCallback, ICryptoGetTextPassword)
    Z7_IFACE_COM7_IMP(IProgress)
    Z7_IFACE_COM7_IMP(IArchiveExtractCallback)
    Z7_IFACE_COM7_IMP(ICryptoGetTextPassword)

    Context *_ctx;
    jobject _sink;  // global ref
    UInt64 _total = 0;
    UInt32 _index = 0;

public:
    CExtractCallback(JNIEnv *env, jobject sink, Context *ctx) : _ctx(ctx) { _sink = env->NewGlobalRef(sink); }
    ~CExtractCallback() { getEnv()->DeleteGlobalRef(_sink); }
};

Z7_COM7F_IMF(CExtractCallback::SetTotal(UInt64 size)) {
    _total = size;
    return S_OK;
}

Z7_COM7F_IMF(CExtractCallback::SetCompleted(const UInt64 *completeValue)) {
    return reportProgress(_ctx, completeValue != nullptr ? *completeValue : 0, _total);
}

Z7_COM7F_IMF(CExtractCallback::GetStream(UInt32 index, ISequentialOutStream **outStream, Int32 askExtractMode)) {
    *outStream = nullptr;
    _index = index;
    if (askExtractMode != NArchive::NExtract::NAskMode::kExtract) {
        return S_OK;
    }
    JNIEnv *env = getEnv();
    jobject output = env->CallObjectMethod(_sink, mSinkOpen, static_cast<jint>(index));
    if (env->ExceptionCheck()) {
        return capture(env, _ctx);
    }
    if (output == nullptr) {
        return S_OK;  // The sink does not want this item: 7-Zip skips it.
    }
    CJavaOutStream *stream = new CJavaOutStream(env, output, _ctx);
    env->DeleteLocalRef(output);
    CMyComPtr<ISequentialOutStream> ptr(stream);
    *outStream = ptr.Detach();
    return S_OK;
}

Z7_COM7F_IMF(CExtractCallback::PrepareOperation(Int32)) { return S_OK; }

Z7_COM7F_IMF(CExtractCallback::SetOperationResult(Int32 operationResult)) {
    JNIEnv *env = getEnv();
    env->CallVoidMethod(_sink, mSinkClose, static_cast<jint>(_index), static_cast<jint>(operationResult));
    if (env->ExceptionCheck()) {
        return capture(env, _ctx);
    }
    return S_OK;
}

Z7_COM7F_IMF(CExtractCallback::CryptoGetTextPassword(BSTR *password)) { return askPassword(_ctx, password); }

// ---------------------------------------------------------------------------------------------------------------
// Seekable output (the archive being created) backed by a Kotlin SevenZipSeekableOutput.

class CJavaOutFileStream Z7_final : public IOutStream, public CMyUnknownImp {
    Z7_COM_UNKNOWN_IMP_2(ISequentialOutStream, IOutStream)
    Z7_IFACE_COM7_IMP(ISequentialOutStream)
    Z7_IFACE_COM7_IMP(IOutStream)

    static const jsize kChunk = 256 * 1024;
    Context *_ctx;
    jobject _output;  // global ref
    jbyteArray _buffer;  // global ref

public:
    CJavaOutFileStream(JNIEnv *env, jobject output, Context *ctx) : _ctx(ctx) {
        _output = env->NewGlobalRef(output);
        jbyteArray local = env->NewByteArray(kChunk);
        _buffer = static_cast<jbyteArray>(env->NewGlobalRef(local));
        env->DeleteLocalRef(local);
    }
    ~CJavaOutFileStream() {
        JNIEnv *env = getEnv();
        env->DeleteGlobalRef(_output);
        env->DeleteGlobalRef(_buffer);
    }
};

Z7_COM7F_IMF(CJavaOutFileStream::Write(const void *data, UInt32 size, UInt32 *processedSize)) {
    if (processedSize != nullptr) {
        *processedSize = 0;
    }
    JNIEnv *env = getEnv();
    const Byte *p = static_cast<const Byte *>(data);
    UInt32 done = 0;
    while (done < size) {
        const jsize n = static_cast<jsize>(size - done < static_cast<UInt32>(kChunk) ? size - done : kChunk);
        env->SetByteArrayRegion(_buffer, 0, n, reinterpret_cast<const jbyte *>(p + done));
        env->CallVoidMethod(_output, mOutWrite, _buffer, static_cast<jint>(0), static_cast<jint>(n));
        if (env->ExceptionCheck()) {
            if (processedSize != nullptr) {
                *processedSize = done;
            }
            return capture(env, _ctx);
        }
        done += static_cast<UInt32>(n);
    }
    if (processedSize != nullptr) {
        *processedSize = done;
    }
    return S_OK;
}

Z7_COM7F_IMF(CJavaOutFileStream::Seek(Int64 offset, UInt32 seekOrigin, UInt64 *newPosition)) {
    JNIEnv *env = getEnv();
    const jlong position = env->CallLongMethod(_output, mOutSeek, static_cast<jlong>(offset),
                                               static_cast<jint>(seekOrigin));
    if (env->ExceptionCheck()) {
        return capture(env, _ctx);
    }
    if (position < 0) {
        return E_FAIL;
    }
    if (newPosition != nullptr) {
        *newPosition = static_cast<UInt64>(position);
    }
    return S_OK;
}

Z7_COM7F_IMF(CJavaOutFileStream::SetSize(UInt64 newSize)) {
    JNIEnv *env = getEnv();
    env->CallVoidMethod(_output, mOutSetSize, static_cast<jlong>(newSize));
    if (env->ExceptionCheck()) {
        return capture(env, _ctx);
    }
    return S_OK;
}

// ---------------------------------------------------------------------------------------------------------------
// Update callback: tells 7-Zip which items go into a new archive, from a Kotlin SevenZipUpdateSource.

class CUpdateCallback Z7_final : public IArchiveUpdateCallback, public ICryptoGetTextPassword2,
                                 public CMyUnknownImp {
    Z7_COM_UNKNOWN_IMP_2(IArchiveUpdateCallback, ICryptoGetTextPassword2)
    Z7_IFACE_COM7_IMP(IProgress)
    Z7_IFACE_COM7_IMP(IArchiveUpdateCallback)
    Z7_IFACE_COM7_IMP(ICryptoGetTextPassword2)

    Context *_ctx;
    jobject _source;  // global ref
    const std::wstring *_password;
    UInt64 _total = 0;
    UInt32 _current = 0;

public:
    CUpdateCallback(JNIEnv *env, jobject source, Context *ctx, const std::wstring *password)
        : _ctx(ctx), _password(password) {
        _source = env->NewGlobalRef(source);
    }
    ~CUpdateCallback() { getEnv()->DeleteGlobalRef(_source); }
};

Z7_COM7F_IMF(CUpdateCallback::SetTotal(UInt64 size)) {
    _total = size;
    return S_OK;
}

Z7_COM7F_IMF(CUpdateCallback::SetCompleted(const UInt64 *completeValue)) {
    return reportProgress(_ctx, completeValue != nullptr ? *completeValue : 0, _total);
}

Z7_COM7F_IMF(CUpdateCallback::GetUpdateItemInfo(UInt32, Int32 *newData, Int32 *newProps, UInt32 *indexInArchive)) {
    if (newData != nullptr) *newData = 1;
    if (newProps != nullptr) *newProps = 1;
    if (indexInArchive != nullptr) *indexInArchive = static_cast<UInt32>(-1);
    return S_OK;
}

Z7_COM7F_IMF(CUpdateCallback::GetProperty(UInt32 index, PROPID propID, PROPVARIANT *value)) {
    memset(value, 0, sizeof(*value));
    JNIEnv *env = getEnv();
    const jint i = static_cast<jint>(index);
    switch (propID) {
        case kpidPath: {
            jstring path = static_cast<jstring>(env->CallObjectMethod(_source, mSrcPath, i));
            if (env->ExceptionCheck()) return capture(env, _ctx);
            std::wstring w = toWide(env, path);
            env->DeleteLocalRef(path);
            value->vt = VT_BSTR;
            value->bstrVal = SysAllocStringLen(w.c_str(), static_cast<UINT>(w.size()));
            return value->bstrVal != nullptr || w.empty() ? S_OK : E_OUTOFMEMORY;
        }
        case kpidIsDir: {
            const jboolean dir = env->CallBooleanMethod(_source, mSrcIsDir, i);
            if (env->ExceptionCheck()) return capture(env, _ctx);
            value->vt = VT_BOOL;
            value->boolVal = dir ? VARIANT_TRUE : VARIANT_FALSE;
            return S_OK;
        }
        case kpidIsAnti:
            value->vt = VT_BOOL;
            value->boolVal = VARIANT_FALSE;
            return S_OK;
        case kpidSize: {
            const jlong size = env->CallLongMethod(_source, mSrcSize, i);
            if (env->ExceptionCheck()) return capture(env, _ctx);
            value->vt = VT_UI8;
            value->uhVal.QuadPart = static_cast<UInt64>(size < 0 ? 0 : size);
            return S_OK;
        }
        case kpidAttrib: {
            const jint attributes = env->CallIntMethod(_source, mSrcAttr, i);
            if (env->ExceptionCheck()) return capture(env, _ctx);
            value->vt = VT_UI4;
            value->ulVal = static_cast<UInt32>(attributes);
            return S_OK;
        }
        case kpidMTime: {
            const jlong ticks = env->CallLongMethod(_source, mSrcTime, i);
            if (env->ExceptionCheck()) return capture(env, _ctx);
            if (ticks > 0) {
                value->vt = VT_FILETIME;
                value->filetime.dwLowDateTime = static_cast<DWORD>(static_cast<uint64_t>(ticks) & 0xFFFFFFFFu);
                value->filetime.dwHighDateTime = static_cast<DWORD>(static_cast<uint64_t>(ticks) >> 32);
            }
            return S_OK;
        }
        default:
            return S_OK;  // VT_EMPTY: not defined
    }
}

Z7_COM7F_IMF(CUpdateCallback::GetStream(UInt32 index, ISequentialInStream **inStream)) {
    *inStream = nullptr;
    _current = index;
    JNIEnv *env = getEnv();
    const jint i = static_cast<jint>(index);
    const jboolean dir = env->CallBooleanMethod(_source, mSrcIsDir, i);
    if (env->ExceptionCheck()) return capture(env, _ctx);
    if (dir) {
        return S_OK;
    }
    jobject input = env->CallObjectMethod(_source, mSrcOpen, i);
    if (env->ExceptionCheck()) return capture(env, _ctx);
    if (input == nullptr) {
        return S_FALSE;  // the source could not be opened: leave it out
    }
    CJavaInStream *stream = new CJavaInStream(env, input, _ctx);
    env->DeleteLocalRef(input);
    CMyComPtr<ISequentialInStream> ptr(stream);
    *inStream = ptr.Detach();
    return S_OK;
}

Z7_COM7F_IMF(CUpdateCallback::SetOperationResult(Int32 operationResult)) {
    JNIEnv *env = getEnv();
    env->CallVoidMethod(_source, mSrcClose, static_cast<jint>(_current), static_cast<jint>(operationResult));
    if (env->ExceptionCheck()) return capture(env, _ctx);
    return S_OK;
}

Z7_COM7F_IMF(CUpdateCallback::CryptoGetTextPassword2(Int32 *passwordIsDefined, BSTR *password)) {
    *password = nullptr;
    if (_password == nullptr) {
        *passwordIsDefined = 0;
        return S_OK;
    }
    *passwordIsDefined = 1;
    *password = SysAllocStringLen(_password->c_str(), static_cast<UINT>(_password->size()));
    return *password != nullptr || _password->empty() ? S_OK : E_OUTOFMEMORY;
}

// ---------------------------------------------------------------------------------------------------------------
// Formats supported by the library.

struct Format {
    std::wstring name;
    GUID clsid;
    std::vector<std::wstring> extensions;
    UInt32 flags = 0;
    bool canUpdate = false;
};

std::vector<Format> gFormats;
pthread_once_t gFormatsOnce = PTHREAD_ONCE_INIT;

bool getString(UInt32 index, PROPID id, std::wstring *out) {
    Prop p;
    if (GetHandlerProperty2(index, id, &p.v) != S_OK || p.v.vt != VT_BSTR || p.v.bstrVal == nullptr) {
        return false;
    }
    out->assign(p.v.bstrVal, SysStringLen(p.v.bstrVal));
    return true;
}

void loadFormats() {
    UInt32 count = 0;
    if (GetNumberOfFormats(&count) != S_OK) {
        return;
    }
    for (UInt32 i = 0; i < count; ++i) {
        Format f;
        if (!getString(i, NArchive::NHandlerPropID::kName, &f.name)) {
            continue;
        }
        {
            Prop p;
            if (GetHandlerProperty2(i, NArchive::NHandlerPropID::kClassID, &p.v) != S_OK ||
                p.v.vt != VT_BSTR || p.v.bstrVal == nullptr || SysStringByteLen(p.v.bstrVal) != sizeof(GUID)) {
                continue;
            }
            memcpy(&f.clsid, p.v.bstrVal, sizeof(GUID));
        }
        std::wstring exts;
        if (getString(i, NArchive::NHandlerPropID::kExtension, &exts)) {
            std::wstring cur;
            for (wchar_t c : exts) {
                if (c == L' ') {
                    if (!cur.empty()) f.extensions.push_back(cur);
                    cur.clear();
                } else {
                    cur.push_back(c >= L'A' && c <= L'Z' ? static_cast<wchar_t>(c + 32) : c);
                }
            }
            if (!cur.empty()) f.extensions.push_back(cur);
        }
        {
            Prop p;
            if (GetHandlerProperty2(i, NArchive::NHandlerPropID::kFlags, &p.v) == S_OK && p.v.vt == VT_UI4) {
                f.flags = p.v.ulVal;
            }
        }
        {
            Prop p;
            if (GetHandlerProperty2(i, NArchive::NHandlerPropID::kUpdate, &p.v) == S_OK && p.v.vt == VT_BOOL) {
                f.canUpdate = p.v.boolVal != VARIANT_FALSE;
            }
        }
        gFormats.push_back(f);
    }
}

const std::vector<Format> &formats() {
    pthread_once(&gFormatsOnce, loadFormats);
    return gFormats;
}

// Formats that accept almost any text and so are only tried when asked for by name or extension.
bool isLooseFormat(const Format &f) {
    return f.name == L"Base64" || f.name == L"Ihex" || f.name == L"Split" || f.name == L"Mub" ||
           (f.flags & NArcInfoFlags::kByExtOnlyOpen) != 0 || (f.flags & NArcInfoFlags::kHashHandler) != 0;
}

// ---------------------------------------------------------------------------------------------------------------
// One open archive.

struct Archive {
    Context ctx;
    CMyComPtr<IInStream> stream;
    CMyComPtr<IInArchive> archive;
    // For multi-volume archives ("a.7z.001"): the Split archive that joins the volumes, and the file stream under it.
    CMyComPtr<IInArchive> outerArchive;
    CMyComPtr<IInStream> outerStream;
    std::wstring format;
    ~Archive() {
        archive.Release();
        stream.Release();
        outerArchive.Release();
        outerStream.Release();
        JNIEnv *env = getEnv();
        if (ctx.callbacks != nullptr) env->DeleteGlobalRef(ctx.callbacks);
        if (ctx.pending != nullptr) env->DeleteGlobalRef(ctx.pending);
    }
};

std::wstring lower(std::wstring e) {
    for (wchar_t &c : e) {
        if (c >= L'A' && c <= L'Z') c = static_cast<wchar_t>(c + 32);
    }
    return e;
}

// The extensions to look for, most specific first: for "a.7z.001" that is "7z", then "001" (the raw "Split" format).
std::vector<std::wstring> extensionsOf(const std::wstring &fileName) {
    std::vector<std::wstring> out;
    const size_t dot = fileName.rfind(L'.');
    if (dot == std::wstring::npos) {
        return out;
    }
    const std::wstring last = lower(fileName.substr(dot + 1));
    bool volumeNumber = !last.empty();
    for (wchar_t c : last) {
        if (c < L'0' || c > L'9') volumeNumber = false;
    }
    if (volumeNumber && dot > 0) {
        const size_t inner = fileName.rfind(L'.', dot - 1);
        if (inner != std::wstring::npos) {
            out.push_back(lower(fileName.substr(inner + 1, dot - inner - 1)));
        }
    }
    out.push_back(last);
    return out;
}

// Chooses the formats to try, in order.
std::vector<size_t> candidates(const std::wstring &forced, const std::wstring &fileName) {
    const std::vector<Format> &all = formats();
    std::vector<size_t> out;
    if (!forced.empty()) {
        for (size_t i = 0; i < all.size(); ++i) {
            if (all[i].name == forced) out.push_back(i);
        }
        return out;
    }
    std::vector<bool> used(all.size(), false);
    // "a.zip.001": the volumes must be joined first. The zip reader would take the first volume for a whole archive
    // (it reads forward through the local headers) and list only what that one volume holds.
    const std::wstring lastExtension = extensionsOf(fileName).back();
    if (lastExtension.size() >= 3 && lastExtension.find_first_not_of(L"0123456789") == std::wstring::npos) {
        for (size_t i = 0; i < all.size(); ++i) {
            if (all[i].name == L"Split") {
                out.push_back(i);
                used[i] = true;
            }
        }
    }
    for (const std::wstring &ext : extensionsOf(fileName)) {
        for (size_t i = 0; i < all.size(); ++i) {
            if (used[i]) continue;
            for (const std::wstring &e : all[i].extensions) {
                if (e == ext) {
                    out.push_back(i);
                    used[i] = true;
                    break;
                }
            }
        }
    }
    for (size_t i = 0; i < all.size(); ++i) {
        if (!used[i] && !isLooseFormat(all[i])) out.push_back(i);
    }
    return out;
}

Archive *fromHandle(jlong handle) { return reinterpret_cast<Archive *>(handle); }

// ---------------------------------------------------------------------------------------------------------------
// Native methods

jobjectArray nFormats(JNIEnv *env, jclass) {
    const std::vector<Format> &all = formats();
    jclass stringClass = env->FindClass("java/lang/String");
    jobjectArray result = env->NewObjectArray(static_cast<jsize>(all.size()), stringClass, nullptr);
    for (size_t i = 0; i < all.size(); ++i) {
        // "name|ext ext|1 if it can create archives"
        std::wstring line = all[i].name + L"|";
        for (size_t k = 0; k < all[i].extensions.size(); ++k) {
            if (k > 0) line += L" ";
            line += all[i].extensions[k];
        }
        line += all[i].canUpdate ? L"|1" : L"|0";
        jstring s = newJavaString(env, line.c_str(), line.size());
        env->SetObjectArrayElement(result, static_cast<jsize>(i), s);
        env->DeleteLocalRef(s);
    }
    return result;
}

// Tries the candidate formats on [stream]. On success keeps the archive and its format name in [a].
bool tryOpen(Archive *a, IInStream *stream, const std::wstring &name, const std::wstring &forced, bool skipSplit) {
    const std::vector<Format> &all = formats();
    for (size_t index : candidates(forced, name)) {
        if (skipSplit && all[index].name == L"Split") {
            continue;
        }
        UInt64 position = 0;
        if (stream->Seek(0, STREAM_SEEK_SET, &position) != S_OK) {
            return false;
        }
        CMyComPtr<IInArchive> archive;
        if (CreateObject(&all[index].clsid, &IID_IInArchive, reinterpret_cast<void **>(&archive)) != S_OK) {
            continue;
        }
        CMyComPtr<IArchiveOpenCallback> callback(new COpenCallback(&a->ctx, name));
        // Only a start at offset 0, as scanning a whole file for each of 40 formats would take long.
        const UInt64 maxCheckStartPosition = 0;
        const HRESULT hr = archive->Open(stream, &maxCheckStartPosition, callback);
        if (hr == S_OK) {
            a->archive = archive;
            a->format = all[index].name;
            return true;
        }
        archive->Close();
        if (a->ctx.pending != nullptr || a->ctx.passwordRefused) {
            return false;
        }
        if (a->ctx.passwordAsked && hr != S_FALSE) {
            return false;  // A format that is known to be the right one, but we could not get in.
        }
    }
    return false;
}

// "a.7z.001": the Split format joins the volumes into one stream, which holds the real archive.
bool openJoinedVolumes(JNIEnv *env, Archive *a) {
    CMyComPtr<IInArchiveGetStream> getStream;
    a->archive.QueryInterface(IID_IInArchiveGetStream, &getStream);
    if (getStream == nullptr) {
        return false;
    }
    UInt32 count = 0;
    if (a->archive->GetNumberOfItems(&count) != S_OK || count != 1) {
        return false;
    }
    Prop path;
    a->archive->GetProperty(0, kpidPath, &path.v);
    std::wstring innerName;
    if (path.v.vt == VT_BSTR && path.v.bstrVal != nullptr) {
        innerName.assign(path.v.bstrVal, SysStringLen(path.v.bstrVal));
    }
    CMyComPtr<ISequentialInStream> sequential;
    if (getStream->GetStream(0, &sequential) != S_OK || sequential == nullptr) {
        return false;
    }
    CMyComPtr<IInStream> joined;
    sequential.QueryInterface(IID_IInStream, &joined);
    if (joined == nullptr) {
        return false;
    }
    a->outerArchive = a->archive;
    a->outerStream = a->stream;
    a->archive.Release();
    a->stream = joined;
    if (tryOpen(a, a->stream, innerName, L"", true)) {
        return true;
    }
    // Not an archive inside: give the volumes back as they were.
    a->archive = a->outerArchive;
    a->stream = a->outerStream;
    a->outerArchive.Release();
    a->outerStream.Release();
    return false;
}

jlong nOpen(JNIEnv *env, jclass, jobject input, jstring fileName, jstring formatName, jobject callbacks) {
    Archive *a = new Archive();
    a->ctx.callbacks = env->NewGlobalRef(callbacks);
    a->stream = new CJavaInStream(env, input, &a->ctx);
    const std::wstring name = toWide(env, fileName);
    const std::wstring forced = toWide(env, formatName);

    bool opened = tryOpen(a, a->stream, name, forced, false);
    if (opened && forced.empty() && a->format == L"Split") {
        openJoinedVolumes(env, a);
    }
    if (opened) {
        return reinterpret_cast<jlong>(a);
    }
    const bool refused = a->ctx.passwordRefused;
    const bool wrong = a->ctx.passwordGiven;
    const bool asked = a->ctx.passwordAsked;
    const bool failedInKotlin = rethrow(env, &a->ctx);
    delete a;
    if (!failedInKotlin) {
        if (refused) {
            throwSevenZip(env, ERR_NEED_PASSWORD, "The archive needs a password");
        } else if (wrong) {
            throwSevenZip(env, ERR_WRONG_PASSWORD, "Wrong password");
        } else if (asked) {
            throwSevenZip(env, ERR_NEED_PASSWORD, "The archive needs a password");
        } else {
            throwSevenZip(env, ERR_NOT_ARCHIVE, "Not an archive 7-Zip can open");
        }
    }
    return 0;
}

void nClose(JNIEnv *, jclass, jlong handle) {
    Archive *a = fromHandle(handle);
    if (a == nullptr) return;
    if (a->archive != nullptr) a->archive->Close();
    delete a;
}

jstring nFormatName(JNIEnv *env, jclass, jlong handle) {
    Archive *a = fromHandle(handle);
    return newJavaString(env, a->format.c_str(), a->format.size());
}

jint nItemCount(JNIEnv *env, jclass, jlong handle) {
    UInt32 n = 0;
    if (fromHandle(handle)->archive->GetNumberOfItems(&n) != S_OK) {
        throwSevenZip(env, ERR_IO, "GetNumberOfItems failed");
        return 0;
    }
    return static_cast<jint>(n);
}

jstring propToString(JNIEnv *env, const Prop &p) {
    if (p.v.vt == VT_BSTR && p.v.bstrVal != nullptr) {
        return newJavaString(env, p.v.bstrVal, SysStringLen(p.v.bstrVal));
    }
    return nullptr;
}

const jlong kUndefined = INT64_MIN;

jlong propToLong(const Prop &p) {
    switch (p.v.vt) {
        case VT_BOOL: return p.v.boolVal != VARIANT_FALSE ? 1 : 0;
        case VT_UI1: return p.v.bVal;
        case VT_UI2: return p.v.uiVal;
        case VT_UI4: return p.v.ulVal;
        case VT_UI8: return static_cast<jlong>(p.v.uhVal.QuadPart);
        case VT_I1: return p.v.cVal;
        case VT_I2: return p.v.iVal;
        case VT_I4: return p.v.lVal;
        case VT_I8: return p.v.hVal.QuadPart;
        case VT_FILETIME:
            return static_cast<jlong>((static_cast<uint64_t>(p.v.filetime.dwHighDateTime) << 32) |
                                      p.v.filetime.dwLowDateTime);
        default: return kUndefined;
    }
}

jstring nItemString(JNIEnv *env, jclass, jlong handle, jint index, jint propId) {
    Prop p;
    if (fromHandle(handle)->archive->GetProperty(static_cast<UInt32>(index), static_cast<PROPID>(propId), &p.v) !=
        S_OK) {
        return nullptr;
    }
    return propToString(env, p);
}

jlong nItemLong(JNIEnv *, jclass, jlong handle, jint index, jint propId) {
    Prop p;
    if (fromHandle(handle)->archive->GetProperty(static_cast<UInt32>(index), static_cast<PROPID>(propId), &p.v) !=
        S_OK) {
        return kUndefined;
    }
    return propToLong(p);
}

jstring nArchiveString(JNIEnv *env, jclass, jlong handle, jint propId) {
    Prop p;
    if (fromHandle(handle)->archive->GetArchiveProperty(static_cast<PROPID>(propId), &p.v) != S_OK) {
        return nullptr;
    }
    return propToString(env, p);
}

jlong nArchiveLong(JNIEnv *, jclass, jlong handle, jint propId) {
    Prop p;
    if (fromHandle(handle)->archive->GetArchiveProperty(static_cast<PROPID>(propId), &p.v) != S_OK) {
        return kUndefined;
    }
    return propToLong(p);
}

// Returns 0 on success; otherwise throws, or returns the HRESULT-derived code when 7-Zip failed on its own.
jint nExtract(JNIEnv *env, jclass, jlong handle, jintArray indices, jboolean test, jobject sink) {
    Archive *a = fromHandle(handle);
    CExtractCallback *spec = new CExtractCallback(env, sink, &a->ctx);
    CMyComPtr<IArchiveExtractCallback> callback(spec);
    HRESULT hr;
    if (indices == nullptr) {
        hr = a->archive->Extract(nullptr, static_cast<UInt32>(-1), test ? 1 : 0, callback);
    } else {
        const jsize n = env->GetArrayLength(indices);
        std::vector<UInt32> list(static_cast<size_t>(n));
        env->GetIntArrayRegion(indices, 0, n, reinterpret_cast<jint *>(list.data()));
        hr = a->archive->Extract(list.data(), static_cast<UInt32>(n), test ? 1 : 0, callback);
    }
    callback.Release();
    if (rethrow(env, &a->ctx)) {
        return -1;
    }
    if (hr == S_OK) {
        return 0;
    }
    if (hr == E_ABORT) {
        if (a->ctx.passwordRefused) {
            a->ctx.passwordRefused = false;
            throwSevenZip(env, ERR_NEED_PASSWORD, "The archive needs a password");
        } else {
            throwSevenZip(env, ERR_CANCELLED, "Cancelled");
        }
        return -1;
    }
    if (hr == E_OUTOFMEMORY) {
        throwSevenZip(env, ERR_IO, "Out of memory");
        return -1;
    }
    throwSevenZip(env, ERR_DATA, "Extraction failed");
    return -1;
}

// Creates an archive of [formatName] into [output] from [source]. [names]/[values] are 7-Zip properties such as
// "x"="9", "m"="LZMA2", "he"="on", "em"="AES256" (an empty value is a flag without value).
void nCreate(JNIEnv *env, jclass, jstring formatName, jobject output, jobject source, jobjectArray names,
             jobjectArray values, jstring password, jobject callbacks) {
    Context ctx;
    ctx.callbacks = env->NewGlobalRef(callbacks);
    struct Cleanup {
        JNIEnv *env;
        Context *ctx;
        ~Cleanup() {
            env->DeleteGlobalRef(ctx->callbacks);
            if (ctx->pending != nullptr) env->DeleteGlobalRef(ctx->pending);
        }
    } cleanup{env, &ctx};

    const std::wstring wanted = toWide(env, formatName);
    const Format *format = nullptr;
    for (const Format &f : formats()) {
        if (f.name == wanted) format = &f;
    }
    if (format == nullptr || !format->canUpdate) {
        throwSevenZip(env, ERR_UNSUPPORTED, "7-Zip cannot create this format");
        return;
    }
    CMyComPtr<IOutArchive> archive;
    if (CreateObject(&format->clsid, &IID_IOutArchive, reinterpret_cast<void **>(&archive)) != S_OK) {
        throwSevenZip(env, ERR_UNSUPPORTED, "7-Zip cannot create this format");
        return;
    }
    CMyComPtr<ISetProperties> setProperties;
    archive.QueryInterface(IID_ISetProperties, &setProperties);
    const jsize propertyCount = names != nullptr ? env->GetArrayLength(names) : 0;
    if (propertyCount > 0) {
        if (setProperties == nullptr) {
            throwSevenZip(env, ERR_UNSUPPORTED, "This format has no options");
            return;
        }
        std::vector<std::wstring> nameStrings(static_cast<size_t>(propertyCount));
        std::vector<std::wstring> valueStrings(static_cast<size_t>(propertyCount));
        std::vector<const wchar_t *> namePointers(static_cast<size_t>(propertyCount));
        std::vector<PROPVARIANT> variants(static_cast<size_t>(propertyCount));
        for (jsize i = 0; i < propertyCount; ++i) {
            jstring n = static_cast<jstring>(env->GetObjectArrayElement(names, i));
            jstring v = static_cast<jstring>(env->GetObjectArrayElement(values, i));
            nameStrings[i] = toWide(env, n);
            valueStrings[i] = toWide(env, v);
            env->DeleteLocalRef(n);
            env->DeleteLocalRef(v);
        }
        for (jsize i = 0; i < propertyCount; ++i) {
            namePointers[i] = nameStrings[i].c_str();
            memset(&variants[i], 0, sizeof(PROPVARIANT));
            if (!valueStrings[i].empty()) {
                // As 7-Zip's command line does: plain decimal numbers are numbers, the rest stays text.
                const std::wstring &text = valueStrings[i];
                bool digits = text.size() <= 9;
                UInt32 number = 0;
                for (wchar_t c : text) {
                    if (c < L'0' || c > L'9') {
                        digits = false;
                        break;
                    }
                    number = number * 10 + static_cast<UInt32>(c - L'0');
                }
                if (digits) {
                    variants[i].vt = VT_UI4;
                    variants[i].ulVal = number;
                } else {
                    variants[i].vt = VT_BSTR;
                    variants[i].bstrVal = SysAllocStringLen(text.c_str(), static_cast<UINT>(text.size()));
                }
            }
        }
        const HRESULT hr = setProperties->SetProperties(namePointers.data(), variants.data(),
                                                        static_cast<UInt32>(propertyCount));
        for (PROPVARIANT &v : variants) {
            VariantClear(reinterpret_cast<VARIANTARG *>(&v));
        }
        if (hr != S_OK) {
            throwSevenZip(env, ERR_UNSUPPORTED, "7-Zip rejected an option");
            return;
        }
    }

    std::wstring passwordText;
    const bool hasPassword = password != nullptr;
    if (hasPassword) passwordText = toWide(env, password);
    jint count = env->CallIntMethod(source, mSrcCount);
    if (env->ExceptionCheck()) {
        capture(env, &ctx);
        rethrow(env, &ctx);
        return;
    }
    CMyComPtr<ISequentialOutStream> out(new CJavaOutFileStream(env, output, &ctx));
    CMyComPtr<IArchiveUpdateCallback> callback(
        new CUpdateCallback(env, source, &ctx, hasPassword ? &passwordText : nullptr));
    const HRESULT hr = archive->UpdateItems(out, static_cast<UInt32>(count), callback);
    callback.Release();
    out.Release();
    if (rethrow(env, &ctx)) {
        return;
    }
    if (hr == S_OK) {
        return;
    }
    if (hr == E_ABORT) {
        throwSevenZip(env, ERR_CANCELLED, "Cancelled");
    } else if (hr == E_OUTOFMEMORY) {
        throwSevenZip(env, ERR_IO, "Out of memory");
    } else {
        throwSevenZip(env, ERR_DATA, "Creating the archive failed");
    }
}

const JNINativeMethod kMethods[] = {
    {"formats", "()[Ljava/lang/String;", reinterpret_cast<void *>(nFormats)},
    {"open",
     "(L" PKG "SevenZipInput;Ljava/lang/String;Ljava/lang/String;L" PKG "SevenZipCallbacks;)J",
     reinterpret_cast<void *>(nOpen)},
    {"close", "(J)V", reinterpret_cast<void *>(nClose)},
    {"formatName", "(J)Ljava/lang/String;", reinterpret_cast<void *>(nFormatName)},
    {"itemCount", "(J)I", reinterpret_cast<void *>(nItemCount)},
    {"itemString", "(JII)Ljava/lang/String;", reinterpret_cast<void *>(nItemString)},
    {"itemLong", "(JII)J", reinterpret_cast<void *>(nItemLong)},
    {"archiveString", "(JI)Ljava/lang/String;", reinterpret_cast<void *>(nArchiveString)},
    {"archiveLong", "(JI)J", reinterpret_cast<void *>(nArchiveLong)},
    {"extract", "(J[IZL" PKG "SevenZipExtractSink;)I", reinterpret_cast<void *>(nExtract)},
    {"create",
     "(Ljava/lang/String;L" PKG "SevenZipSeekableOutput;L" PKG "SevenZipUpdateSource;[Ljava/lang/String;"
     "[Ljava/lang/String;Ljava/lang/String;L" PKG "SevenZipCallbacks;)V",
     reinterpret_cast<void *>(nCreate)},
};

}  // namespace

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *) {
    gVm = vm;
    pthread_key_create(&gDetachKey, detachThread);
    JNIEnv *env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6) != JNI_OK) {
        return JNI_ERR;
    }
    jclass exception = env->FindClass(PKG "SevenZipException");
    jclass input = env->FindClass(PKG "SevenZipInput");
    jclass output = env->FindClass(PKG "SevenZipOutput");
    jclass callbacks = env->FindClass(PKG "SevenZipCallbacks");
    jclass sink = env->FindClass(PKG "SevenZipExtractSink");
    jclass natives = env->FindClass(PKG "SevenZipNative");
    jclass seekable = env->FindClass(PKG "SevenZipSeekableOutput");
    jclass source = env->FindClass(PKG "SevenZipUpdateSource");
    if (!exception || !input || !output || !callbacks || !sink || !natives || !seekable || !source) {
        return JNI_ERR;
    }
    gExceptionClass = static_cast<jclass>(env->NewGlobalRef(exception));
    gExceptionInit = env->GetMethodID(exception, "<init>", "(Ljava/lang/String;I)V");
    mInRead = env->GetMethodID(input, "read", "([BII)I");
    mInSeek = env->GetMethodID(input, "seek", "(JI)J");
    mInSize = env->GetMethodID(input, "size", "()J");
    mOutWrite = env->GetMethodID(output, "write", "([BII)V");
    mCbPassword = env->GetMethodID(callbacks, "password", "()Ljava/lang/String;");
    mCbProgress = env->GetMethodID(callbacks, "progress", "(JJ)Z");
    mCbVolume = env->GetMethodID(callbacks, "openVolume", "(Ljava/lang/String;)L" PKG "SevenZipInput;");
    mSinkOpen = env->GetMethodID(sink, "openItem", "(I)L" PKG "SevenZipOutput;");
    mSinkClose = env->GetMethodID(sink, "closeItem", "(II)V");
    mOutSeek = env->GetMethodID(seekable, "seek", "(JI)J");
    mOutSetSize = env->GetMethodID(seekable, "setSize", "(J)V");
    mSrcCount = env->GetMethodID(source, "itemCount", "()I");
    mSrcPath = env->GetMethodID(source, "path", "(I)Ljava/lang/String;");
    mSrcIsDir = env->GetMethodID(source, "isDirectory", "(I)Z");
    mSrcSize = env->GetMethodID(source, "size", "(I)J");
    mSrcTime = env->GetMethodID(source, "modifiedTime", "(I)J");
    mSrcAttr = env->GetMethodID(source, "attributes", "(I)I");
    mSrcOpen = env->GetMethodID(source, "openItem", "(I)L" PKG "SevenZipInput;");
    mSrcClose = env->GetMethodID(source, "closeItem", "(II)V");
    if (env->ExceptionCheck()) {
        return JNI_ERR;
    }
    if (env->RegisterNatives(natives, kMethods, sizeof(kMethods) / sizeof(kMethods[0])) != JNI_OK) {
        return JNI_ERR;
    }
    return JNI_VERSION_1_6;
}
