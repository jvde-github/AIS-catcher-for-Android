/*
 *     AIS-catcher for Android
 *     Copyright (C)  2022 jvde.github@gmail.com.
 *
 *     This program is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     (at your option) any later version.
 *
 *     This program is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

#include <jni.h>

#include <vector>
#include <string>
#include <atomic>
#include <mutex>
#include <algorithm>
#include <cmath>
#include <csignal>

#include "AIS-catcher.h"
#include "Common.h"
#include "Site.h"
#include "Logger.h"
#include "NMEA.h"

// by their directory: config.h is libusb's own header on a case-insensitive disk
#include "Application/Config.h"
#include "Application/Engine.h"

static jclass javaClass = nullptr;
static jclass javaStatisticsClass = nullptr;

struct Statistics {
    int Total;
    int ChA;
    int ChB;
    int Msg[28];
} statistics;

static ByteCounter rawcounter;

// What lives as long as the app: the phone as the one station, the tracker
// and the viewers, the app's own on its port and one on the network when the
// settings ask for it
static Site site;
static int viewer_port = -1;
static int webviewer_port = -1;
static float station_lat = LAT_UNDEFINED, station_lon = LON_UNDEFINED;

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *, void *) {
    return JNI_VERSION_1_6;
}

std::string toString(JNIEnv* env, jstring jStr) {

    if (!jStr) {
        return std::string();
    }

    const char* chars = env->GetStringUTFChars(jStr, nullptr);
    if (!chars) return std::string();

    std::string result(chars);
    env->ReleaseStringUTFChars(jStr, chars);
    return result;
}

static void pushStatistics(JNIEnv *env) {
    auto set = [env](const char *field, int value) {
        env->SetStaticIntField(javaStatisticsClass, env->GetStaticFieldID(javaStatisticsClass, field, "I"), value);
    };
    const int *m = statistics.Msg;
    const int m123 = m[1] + m[2] + m[3], m1819 = m[18] + m[19], m24 = m[24] + m[25];

    env->SetStaticLongField(javaStatisticsClass, env->GetStaticFieldID(javaStatisticsClass, "Data", "J"),
                            (jlong) rawcounter.received());
    set("Total", statistics.Total);
    set("ChA", statistics.ChA);
    set("ChB", statistics.ChB);
    set("Msg123", m123);
    set("Msg5", m[5]);
    set("Msg1819", m1819);
    set("Msg24", m24);
    set("MsgOther", statistics.Total - (m123 + m[5] + m1819 + m24));
}

static void callJava(JNIEnv *env, const char *method, const std::string &str) {
    jstring s = env->NewStringUTF(str.c_str());
    env->CallStaticVoidMethod(javaClass, env->GetStaticMethodID(javaClass, method, "(Ljava/lang/String;)V"), s);
    env->DeleteLocalRef(s);
}

static void callbackUpdate(JNIEnv *env) {
    pushStatistics(env);
    env->CallStaticVoidMethod(javaClass, env->GetStaticMethodID(javaClass, "onUpdate", "()V"));
}

static void callbackError(JNIEnv *env, const std::string &str) {
    callJava(env, "onStatus", str + "\r\n");
    Error() << str;
    callJava(env, "onError", str);
}

template <typename F>
static jint guarded(JNIEnv *env, F body) {
    try {
        body();
        return 0;
    } catch (std::exception &e) {
        callbackError(env, e.what());
        return -1;
    }
}

class NMEAcounter : public StreamIn<AIS::Message> {
public:
    void Receive(const AIS::Message *data, int len, TAG &tag) {
        for (int i = 0; i < len; i++) {
            statistics.Total++;

            if (data[i].getChannel() == 'A')
                statistics.ChA++;
            else
                statistics.ChB++;

            int msg = data[i].type();
            if (msg <= 27) statistics.Msg[msg]++;
        }
    }
};

static std::unique_ptr<Engine> engine;
static NMEAcounter counter;

static int own_mmsi = 0;
static int own_mode = 0;
static int own_interval = 0;

static const char *const ANONYMOUS_KEY = "a6392e08-c57e-4e7a-a4fb-d73bfc7619ae";

// the phone, where its GPS puts it, on the map; riding the own vessel when there is one
static StationRegistry phoneStation() {
    StationRegistry stations;
    uint64_t seq = 0;
    StationRegistry::Station s;
    s.id = 1;
    s.name = "Android";
    s.lat = station_lat;
    s.lon = station_lon;
    s.mmsi = own_mmsi > 0 ? (uint32_t)own_mmsi : 0;
    s.gps = true;
    s.share_loc = true;
    stations.define(s, seq);
    return stations;
}

static void publishStation() {
    site.publishStations(phoneStation());
}

// the phone's GPS for its station: fixes from its NMEA, satellites from GnssStatus
static AIS::NMEA gps_nmea;
static std::mutex gps_mtx;
static bool gps_wired = false;
static const std::string gps_source = "android";
// from the last GGA with a fix
static float gps_hdop = -1;
static int gps_in_use = 0;
static std::time_t gps_gga_at = 0;

static void wireGPS() {
    std::lock_guard<std::mutex> lock(gps_mtx);
    Tracker *t = site.tracker();
    if (gps_wired || !t) return;
    gps_nmea.setGPS(true);
    gps_nmea.outGPS.Connect(&t->gps());
    gps_wired = true;
}

// the viewers: the app's own, for this phone only, and the one on the network
static void configureSite() {
    SiteConfig cfg;
    ServerSpec own;
    own.port = viewer_port;
    own.viewer.station = "Android";
    own.viewer.realtime = true;
    own.viewer.log = true;
    cfg.servers.push_back(own);
    if (webviewer_port != -1) {
        ServerSpec lan;
        lan.port = webviewer_port;
        lan.bind = "0.0.0.0";
        lan.viewer.station = "Android";
        lan.viewer.realtime = true;
        cfg.servers.push_back(lan);
    }
    site.configure(cfg);
    wireGPS();
}

std::atomic<bool> stop{false}, stop_failed{false};
static std::atomic<bool> by_user{false};

void StopRequest(bool failed) {
    if (failed) stop_failed = true;
    stop = true;
}

extern "C"
JNIEXPORT jint JNICALL
Java_com_jvdegithub_aiscatcher_AisCatcherJava_InitNative(JNIEnv *env, jclass instance, jint port) {
    Logger::getInstance().setMaxBufferSize(50);

    javaClass = (jclass) env->NewGlobalRef(instance);

    Info() << "AIS-Catcher " VERSION;
    Info() << "Internal webserver running at port " << port;

    memset(&statistics, 0, sizeof(statistics));

    viewer_port = port;
    configureSite();
    publishStation();

    return 0;
}

extern "C"
JNIEXPORT jint JNICALL
Java_com_jvdegithub_aiscatcher_AisCatcherJava_createReceiver(JNIEnv *env, jclass, jstring config, jint fd, jint lan) {
    signal(SIGPIPE, SIG_IGN);
    stop = false;
    stop_failed = false;
    by_user = false;

    const jint r = guarded(env, [&] {
        engine.reset(new Engine());
        Config c(*engine);
        c.set(toString(env, config));

        Receiver &receiver = *engine->receivers.front();
        receiver.SetKey(AIS::KEY_SETTING_STATION, "1");
        receiver.devices().setFileDescriptor(fd);

        if (own_mmsi > 0) {
            engine->own_mmsi = own_mmsi;
            for (auto &o : engine->outputs.list) {
                if (own_mode == 1)
                    o->SetKey(AIS::KEY_SETTING_OWN_INTERVAL, std::to_string(own_interval));
                else if (own_mode == 2)
                    o->SetKey(AIS::KEY_SETTING_FILTER, "on").SetKey(AIS::KEY_SETTING_BLOCK_MMSI, std::to_string(own_mmsi));
            }
        }

        IO::OutputMessage *feed = engine->outputs.feed;
        if (feed && !feed->hasUUID()) {
            feed->SetKey(AIS::KEY_SETTING_UUID, ANONYMOUS_KEY);
            Warning() << "Sharing anonymously with the aiscatcher.org community. Choose Settings > Community Share to add your own sharing key or to stop sharing.";
        }

        engine->screen.setScreen("0");
        engine->activity = &counter;
        engine->open(site, phoneStation(), StationDefaults(), true);
        *receiver.device() >> rawcounter;
    });

    if (r != 0) {
        engine.reset();
        return r;
    }

    webviewer_port = lan;
    configureSite();
    return 0;
}

extern "C"
JNIEXPORT jint JNICALL
Java_com_jvdegithub_aiscatcher_AisCatcherJava_Run(JNIEnv *env, jclass) {
    // the engine's loop passes every 50 ms: the app's figures once a second
    int pass = 0;
    engine->loop_hook = [&] {
        if (++pass % 20 == 0)
            callbackUpdate(env);
        if (pass % 600 == 0)
            Info() << "Msg Count: " << statistics.Total;
    };

    guarded(env, [] { engine->run(); });
    guarded(env, [] {
        engine->detach();
        // the network viewer goes with the run, as it came with it
        webviewer_port = -1;
        configureSite();
    });

    if (!by_user)
        callbackError(env, "Device disconnected");

    return 0;
}

extern "C"
JNIEXPORT jint JNICALL
Java_com_jvdegithub_aiscatcher_AisCatcherJava_Close(JNIEnv *env, jclass) {
    Info() << "Device closing";
    return guarded(env, [] { engine.reset(); });
}

extern "C"
JNIEXPORT jint JNICALL
Java_com_jvdegithub_aiscatcher_AisCatcherJava_forceStop(JNIEnv *env, jclass) {
    Info() << "Stop requested";
    by_user = true;
    stop = true;
    return 0;
}

extern "C"
JNIEXPORT jint JNICALL
Java_com_jvdegithub_aiscatcher_AisCatcherJava_setOwnMMSI(JNIEnv *env, jclass clazz, jint mmsi,
                                                         jint mode, jint interval) {
    own_mmsi = mmsi;
    own_mode = mode;
    own_interval = interval;

    publishStation();

    if (own_mmsi > 0) {
        Info() << "Own MMSI: " << own_mmsi;
        if (own_mode == 1)
            Info() << "Own vessel: max 1 message per " << own_interval << "s on output feeds";
        else if (own_mode == 2)
            Info() << "Own vessel: blocked on output feeds";
    }
    return 0;
}

extern "C"
JNIEXPORT void JNICALL
Java_com_jvdegithub_aiscatcher_AisCatcherJava_00024Statistics_Init(JNIEnv *env, jclass instance) {
    javaStatisticsClass = (jclass) env->NewGlobalRef(instance);
    memset(&statistics, 0, sizeof(statistics));
}

extern "C"
JNIEXPORT void JNICALL
Java_com_jvdegithub_aiscatcher_AisCatcherJava_00024Statistics_Reset(JNIEnv *env, jclass instance) {

    memset(&statistics, 0, sizeof(statistics));
    rawcounter.Reset();

    callbackUpdate(env);
}

extern "C"
JNIEXPORT void JNICALL
Java_com_jvdegithub_aiscatcher_AisCatcherJava_setLatLon(JNIEnv *env, jclass clazz, jfloat lat,
                                                        jfloat lon) {
    station_lat = lat;
    station_lon = lon;
    publishStation();
}

extern "C"
JNIEXPORT void JNICALL
Java_com_jvdegithub_aiscatcher_AisCatcherJava_feedGPS(JNIEnv *env, jclass clazz, jstring sentence) {
    std::string line = toString(env, sentence);
    if (line.size() < 7 || line[0] != '$') return;
    if (line.compare(3, 3, "GSV") == 0 || line.compare(3, 3, "GSA") == 0) return;
    if (line.back() != '\n') line += "\r\n";
    std::lock_guard<std::mutex> lock(gps_mtx);
    if (!gps_wired) return;
    // fields 6 to 8: fix quality, satellites in use, HDOP
    if (line.compare(3, 3, "GGA") == 0) {
        std::vector<std::string> f;
        Util::Parse::Split(line, ',', f);
        const int quality = f.size() > 8 ? std::atoi(f[6].c_str()) : 0;
        if (quality >= 1 && quality <= 5) {
            const float h = (float) std::atof(f[8].c_str());
            gps_hdop = h > 0 && h < 99 ? h : -1;
            gps_in_use = std::atoi(f[7].c_str());
            gps_gga_at = std::time(nullptr);
        }
    }
    TAG tag;
    tag.station_id = 1;
    RAW raw = {Format::TXT, (void *) line.data(), (int) line.size()};
    gps_nmea.Receive(&raw, 1, tag);
}

// one GnssStatus: a satellite heard on two bands comes twice
extern "C"
JNIEXPORT void JNICALL
Java_com_jvdegithub_aiscatcher_AisCatcherJava_feedSky(JNIEnv *env, jclass clazz, jintArray constellation, jintArray svid,
                                                      jfloatArray cn0, jfloatArray elevation, jfloatArray azimuth,
                                                      jbooleanArray used, jfloatArray carrier) {
    using AIS::Sky;
    const jsize n = env->GetArrayLength(svid);
    std::vector<jint> c(n), id(n);
    std::vector<jfloat> signal(n), el(n), az(n), hz(n);
    std::vector<jboolean> u(n);
    env->GetIntArrayRegion(constellation, 0, n, c.data());
    env->GetIntArrayRegion(svid, 0, n, id.data());
    env->GetFloatArrayRegion(cn0, 0, n, signal.data());
    env->GetFloatArrayRegion(elevation, 0, n, el.data());
    env->GetFloatArrayRegion(azimuth, 0, n, az.data());
    env->GetBooleanArrayRegion(used, 0, n, u.data());
    env->GetFloatArrayRegion(carrier, 0, n, hz.data());

    // by Android's constellation type
    static const int systems[] = {Sky::OTHER, Sky::GPS, Sky::SBAS, Sky::GLONASS, Sky::QZSS, Sky::BEIDOU, Sky::GALILEO, Sky::NAVIC};
    Sky sky;
    int in_fix = 0;
    for (jsize i = 0; i < n; i++) {
        const int system = c[i] >= 0 && c[i] < 8 ? systems[c[i]] : (int) Sky::OTHER;
        const int sv = system == Sky::QZSS && id[i] > 192 ? id[i] - 192 : id[i];
        // GLONASS above its slots is a frequency channel: the slot is not known yet
        if (sv <= 0 || (system == Sky::GLONASS && sv > 32)) continue;
        const float mhz = hz[i] / 1e6f;
        const int band = mhz <= 0 || mhz > 1500 ? Sky::L1 : mhz > 1170 && mhz < 1185 ? Sky::L5 : Sky::L2;
        auto sat = std::find_if(sky.satellites.begin(), sky.satellites.end(),
                                [&](const Sky::Satellite &o) { return o.system == system && o.id == sv; });
        if (sat == sky.satellites.end()) {
            sky.satellites.push_back({system, sv, (int) std::lround(el[i]), (int) std::lround(az[i]), {-1, -1, -1}, false});
            sat = sky.satellites.end() - 1;
        }
        if (signal[i] > 0)
            sat->signal[band] = std::max(sat->signal[band], (int) std::lround(signal[i]));
        if (u[i] && !sat->used) {
            sat->used = true;
            in_fix++;
        }
    }

    std::lock_guard<std::mutex> lock(gps_mtx);
    if (!gps_wired) return;
    // no satellite marked used while the GGA has a fix: the GGA's count
    const bool gga = std::time(nullptr) - gps_gga_at < 10;
    const int in_use = in_fix >= 3 || !gga ? in_fix : std::max(in_fix, std::max(gps_in_use, 3));
    sky.fix = in_use >= 4 ? 3 : in_use == 3 ? 2 : 1;
    sky.hdop = gga ? gps_hdop : -1;
    TAG tag;
    tag.station_id = 1;
    AIS::GPS gps(gps_source);
    gps.sky = &sky;
    gps_nmea.outGPS.Send(&gps, 1, tag);
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_jvdegithub_aiscatcher_AisCatcherJava_getLibraryVersion(JNIEnv *env, jobject thiz) {
    std::string message = VERSION_DESCRIBE;
    return env->NewStringUTF(message.c_str());
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_jvdegithub_aiscatcher_AisCatcherJava_getRateDescription(JNIEnv *env, jclass clazz) {
    Device::Device *device = engine ? engine->receivers.front()->device() : nullptr;
    return env->NewStringUTF(device ? device->getRateDescription().c_str() : "");
}
