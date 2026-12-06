/*
 *     AIS-catcher for Android
 *     Copyright (C)  2022-2023 jvde.github@gmail.com.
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

package com.jvdegithub.aiscatcher;

import java.text.DecimalFormat;

public class AisCatcherJava {

    public interface AisCallback {

        void onConsole(final String line);

        void onError(final String line);

        void onUpdate();
    }

    private static AisCallback callback = null;

    static native int InitNative(int port);

    static native String getLibraryVersion();

    static native int createReceiver(String config, int FD, int lan);

    static native int Run();

    static native int Close();

    static native int forceStop();

    static native int setOwnMMSI(int mmsi, int mode, int interval);

    static native String getRateDescription();

    static native void setLatLon(float lat,float lon);

    static native void feedGPS(String sentence);

    static native void feedSky(int[] constellation, int[] svid, float[] cn0, float[] elevation, float[] azimuth, boolean[] used, float[] carrierHz);

    public static class Statistics {

        private static long Data = 0;
        private static int Total = 0;
        private static int ChA = 0;
        private static int ChB = 0;
        private static int Msg123 = 0;
        private static int Msg5 = 0;
        private static int Msg1819 = 0;
        private static int Msg24 = 0;
        private static int MsgOther = 0;

        public static String getDataString() {
            DecimalFormat df = new DecimalFormat("0.0");
            return Data >= 1000000000L ? df.format(Data / 1e9) + " GB" : df.format(Data / 1e6) + " MB";
        }

        public static int getTotal() {
            return Total;
        }

        public static int getChA() {
            return ChA;
        }

        public static int getChB() {
            return ChB;
        }

        public static int getMsg123() {
            return Msg123;
        }

        public static int getMsg5() {
            return Msg5;
        }

        public static int getMsg1819() {
            return Msg1819;
        }

        public static int getMsg24() {
            return Msg24;
        }

        public static int getMsgOther() {
            return MsgOther;
        }

        private static native void Init();

        static native void Reset();
    }

    public static void Init(int port) {
        InitNative(port);
        Statistics.Init();
    }

    public static void registerCallback(AisCallback m) {
        callback = m;
    }

    public static void unregisterCallback() {
        callback = null;
    }

    public static void Reset() {

        Statistics.Reset();
    }

    public static void onStatus(String str) {

        if (callback != null)
            callback.onConsole(str);
    }

    public static void onError(String str) {

        if (callback != null)
            callback.onError(str);
    }

    public static void onUpdate() {

        if (callback != null)
            callback.onUpdate();
    }
}