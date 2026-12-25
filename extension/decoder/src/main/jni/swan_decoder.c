// FFmpeg based decoder for the Swan decoder pack: reads a file descriptor, writes interleaved float PCM to a pipe.
#include <jni.h>
#include <android/log.h>
#include <errno.h>
#include <signal.h>
#include <string.h>
#include <sys/stat.h>
#include <unistd.h>

#include <libavcodec/avcodec.h>
#include <libavformat/avformat.h>
#include <libavutil/avutil.h>
#include <libavutil/channel_layout.h>
#include <libswresample/swresample.h>

#define TAG "SwanDecoder"
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, TAG, __VA_ARGS__)
#define IO_BUFFER 65536
// Highest rate handed to Android; DSD (352.8 kHz and up after FFmpeg's decoder) is halved until it fits.
#define MAX_OUTPUT_RATE 192000

typedef struct {
    int fd;
    int64_t size;
} FdIo;

typedef struct {
    FdIo io;
    AVIOContext *avio;
    AVFormatContext *fmt;
    AVCodecContext *codec;
    int stream;
} Input;

static int io_read(void *opaque, uint8_t *buf, int size) {
    FdIo *io = opaque;
    ssize_t n;
    do {
        n = read(io->fd, buf, (size_t) size);
    } while (n < 0 && errno == EINTR);
    if (n == 0) return AVERROR_EOF;
    if (n < 0) return AVERROR(errno);
    return (int) n;
}

static int64_t io_seek(void *opaque, int64_t offset, int whence) {
    FdIo *io = opaque;
    if (whence == AVSEEK_SIZE) return io->size >= 0 ? io->size : AVERROR(ENOSYS);
    off64_t r = lseek64(io->fd, (off64_t) offset, whence & ~AVSEEK_FORCE);
    return r < 0 ? AVERROR(errno) : (int64_t) r;
}

static void close_input(Input *in) {
    if (in->codec) avcodec_free_context(&in->codec);
    if (in->fmt) avformat_close_input(&in->fmt);
    if (in->avio) {
        av_freep(&in->avio->buffer);
        avio_context_free(&in->avio);
    }
}

static int open_input(Input *in, int fd, int open_codec) {
    memset(in, 0, sizeof(*in));
    in->io.fd = fd;
    struct stat st;
    in->io.size = fstat(fd, &st) == 0 ? (int64_t) st.st_size : -1;
    lseek64(fd, 0, SEEK_SET);

    uint8_t *buffer = av_malloc(IO_BUFFER);
    if (!buffer) return AVERROR(ENOMEM);
    in->avio = avio_alloc_context(buffer, IO_BUFFER, 0, &in->io, io_read, NULL, io_seek);
    if (!in->avio) {
        av_free(buffer);
        return AVERROR(ENOMEM);
    }
    in->fmt = avformat_alloc_context();
    if (!in->fmt) return AVERROR(ENOMEM);
    in->fmt->pb = in->avio;
    in->fmt->flags |= AVFMT_FLAG_CUSTOM_IO;
    int r = avformat_open_input(&in->fmt, NULL, NULL, NULL);
    if (r < 0) return r; // the context was freed and nulled by FFmpeg
    r = avformat_find_stream_info(in->fmt, NULL);
    if (r < 0) return r;
    const AVCodec *decoder = NULL;
    r = av_find_best_stream(in->fmt, AVMEDIA_TYPE_AUDIO, -1, -1, &decoder, 0);
    if (r < 0) return r;
    in->stream = r;
    for (unsigned i = 0; i < in->fmt->nb_streams; i++) {
        if ((int) i != in->stream) in->fmt->streams[i]->discard = AVDISCARD_ALL;
    }
    if (!open_codec) return 0;
    in->codec = avcodec_alloc_context3(decoder);
    if (!in->codec) return AVERROR(ENOMEM);
    AVStream *s = in->fmt->streams[in->stream];
    r = avcodec_parameters_to_context(in->codec, s->codecpar);
    if (r < 0) return r;
    in->codec->pkt_timebase = s->time_base;
    return avcodec_open2(in->codec, decoder, NULL);
}

static int output_rate(int rate) {
    if (rate <= 0) return 44100;
    while (rate > MAX_OUTPUT_RATE) rate /= 2;
    return rate;
}

static int output_channels(int channels) {
    return channels == 1 ? 1 : 2;
}

static int64_t duration_us(const Input *in) {
    const AVStream *s = in->fmt->streams[in->stream];
    if (s->duration != AV_NOPTS_VALUE && s->duration > 0) return av_rescale_q(s->duration, s->time_base, AV_TIME_BASE_Q);
    if (in->fmt->duration != AV_NOPTS_VALUE && in->fmt->duration > 0) return in->fmt->duration;
    return 0;
}

static void throw_state(JNIEnv *env, int err) {
    char msg[AV_ERROR_MAX_STRING_SIZE] = {0};
    av_strerror(err, msg, sizeof(msg));
    jclass cls = (*env)->FindClass(env, "java/lang/IllegalStateException");
    if (cls) (*env)->ThrowNew(env, cls, msg);
}

static int write_all(int fd, const void *data, size_t length) {
    const uint8_t *p = data;
    while (length > 0) {
        ssize_t w = write(fd, p, length);
        if (w < 0) {
            if (errno == EINTR) continue;
            return -1;
        }
        p += w;
        length -= (size_t) w;
    }
    return 0;
}

JNIEXPORT jint JNI_OnLoad(JavaVM *vm, void *reserved) {
    (void) vm;
    (void) reserved;
    // The reader may close its end of the pipe at any time (seek, skip); we want EPIPE, not a dead process.
    signal(SIGPIPE, SIG_IGN);
    av_log_set_level(AV_LOG_ERROR);
    return JNI_VERSION_1_6;
}

JNIEXPORT jlongArray JNICALL
Java_com_luchangcs_swan_decoder_NativeDecoder_probe(JNIEnv *env, jobject thiz, jint fd) {
    (void) thiz;
    Input in;
    int r = open_input(&in, fd, 0);
    if (r < 0) {
        close_input(&in);
        throw_state(env, r);
        return NULL;
    }
    const AVCodecParameters *p = in.fmt->streams[in.stream]->codecpar;
    jlong values[3] = {output_rate(p->sample_rate), output_channels(p->ch_layout.nb_channels), duration_us(&in)};
    close_input(&in);
    jlongArray out = (*env)->NewLongArray(env, 3);
    if (out) (*env)->SetLongArrayRegion(env, out, 0, 3, values);
    return out;
}

JNIEXPORT jstring JNICALL
Java_com_luchangcs_swan_decoder_NativeDecoder_codecName(JNIEnv *env, jobject thiz, jint fd) {
    (void) thiz;
    Input in;
    int r = open_input(&in, fd, 0);
    const char *name = r < 0 ? "" : avcodec_get_name(in.fmt->streams[in.stream]->codecpar->codec_id);
    jstring s = (*env)->NewStringUTF(env, name);
    close_input(&in);
    return s;
}

JNIEXPORT jstring JNICALL
Java_com_luchangcs_swan_decoder_NativeDecoder_ffmpegVersion(JNIEnv *env, jobject thiz) {
    (void) thiz;
    return (*env)->NewStringUTF(env, av_version_info());
}

JNIEXPORT jint JNICALL
Java_com_luchangcs_swan_decoder_NativeDecoder_decode(JNIEnv *env, jobject thiz, jint in_fd, jlong start_us, jint out_fd,
                                                     jint out_rate, jint out_channels, jobject cancel) {
    (void) thiz;
    jfieldID cancelled = (*env)->GetFieldID(env, (*env)->GetObjectClass(env, cancel), "cancelled", "Z");
    Input in;
    int r = open_input(&in, in_fd, 1);
    if (r < 0) {
        close_input(&in);
        return r;
    }
    AVCodecContext *c = in.codec;
    AVStream *st = in.fmt->streams[in.stream];
    if (start_us > 0) {
        int64_t ts = av_rescale_q(start_us, AV_TIME_BASE_Q, st->time_base);
        if (avformat_seek_file(in.fmt, in.stream, INT64_MIN, ts, ts, 0) < 0) {
            av_seek_frame(in.fmt, in.stream, ts, AVSEEK_FLAG_BACKWARD);
        }
        avcodec_flush_buffers(c);
    }

    AVPacket *packet = av_packet_alloc();
    AVFrame *frame = av_frame_alloc();
    SwrContext *swr = NULL;
    AVChannelLayout out_layout;
    av_channel_layout_default(&out_layout, out_channels);
    float *buffer = NULL;
    int capacity = 0;
    int64_t drop = -1; // output frames to drop after a seek so playback starts exactly at start_us
    int status = 0;
    int input_done = 0;

    while (status == 0) {
        if ((*env)->GetBooleanField(env, cancel, cancelled)) break;
        if (!input_done) {
            r = av_read_frame(in.fmt, packet);
            if (r < 0) {
                input_done = 1;
                avcodec_send_packet(c, NULL); // drain
            } else {
                if (packet->stream_index == in.stream) avcodec_send_packet(c, packet);
                av_packet_unref(packet);
            }
        }
        while ((r = avcodec_receive_frame(c, frame)) >= 0) {
            if (!swr) {
                AVChannelLayout in_layout;
                if (frame->ch_layout.order == AV_CHANNEL_ORDER_UNSPEC || frame->ch_layout.nb_channels == 0) {
                    av_channel_layout_default(&in_layout, frame->ch_layout.nb_channels > 0 ? frame->ch_layout.nb_channels : 2);
                } else {
                    av_channel_layout_copy(&in_layout, &frame->ch_layout);
                }
                int e = swr_alloc_set_opts2(&swr, &out_layout, AV_SAMPLE_FMT_FLT, out_rate,
                                            &in_layout, (enum AVSampleFormat) frame->format, frame->sample_rate, 0, NULL);
                av_channel_layout_uninit(&in_layout);
                if (e < 0 || swr_init(swr) < 0) {
                    status = e < 0 ? e : AVERROR(EINVAL);
                    break;
                }
            }
            if (drop < 0) {
                drop = 0;
                int64_t pts = frame->best_effort_timestamp != AV_NOPTS_VALUE ? frame->best_effort_timestamp : frame->pts;
                if (start_us > 0 && pts != AV_NOPTS_VALUE) {
                    int64_t ahead = start_us - av_rescale_q(pts, st->time_base, AV_TIME_BASE_Q);
                    if (ahead > 0) drop = ahead * out_rate / 1000000;
                }
            }
            int max_out = swr_get_out_samples(swr, frame->nb_samples);
            if (max_out > capacity) {
                capacity = max_out;
                av_free(buffer);
                buffer = av_malloc((size_t) capacity * out_channels * sizeof(float));
                if (!buffer) {
                    status = AVERROR(ENOMEM);
                    break;
                }
            }
            uint8_t *out_planes[1] = {(uint8_t *) buffer};
            int n = swr_convert(swr, out_planes, capacity, (const uint8_t **) frame->extended_data, frame->nb_samples);
            av_frame_unref(frame);
            if (n <= 0) continue;
            int offset = 0;
            if (drop > 0) {
                offset = drop > n ? n : (int) drop;
                drop -= offset;
            }
            if (n > offset && write_all(out_fd, buffer + (size_t) offset * out_channels, (size_t) (n - offset) * out_channels * sizeof(float)) < 0) {
                status = AVERROR(EPIPE); // reader went away: normal after a seek or skip
                break;
            }
        }
        if (r == AVERROR_EOF) break;
        if (r < 0 && r != AVERROR(EAGAIN) && status == 0) status = r;
    }

    if (status == 0 && swr && buffer) {
        uint8_t *out_planes[1] = {(uint8_t *) buffer};
        int n;
        while ((n = swr_convert(swr, out_planes, capacity, NULL, 0)) > 0) {
            if (write_all(out_fd, buffer, (size_t) n * out_channels * sizeof(float)) < 0) break;
        }
    }

    av_free(buffer);
    swr_free(&swr);
    av_channel_layout_uninit(&out_layout);
    av_frame_free(&frame);
    av_packet_free(&packet);
    close_input(&in);
    return status == AVERROR(EPIPE) ? 0 : status;
}
