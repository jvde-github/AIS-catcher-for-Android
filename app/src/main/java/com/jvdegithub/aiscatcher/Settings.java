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

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.text.method.DigitsKeyListener;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.EditTextPreference;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceManager;
import androidx.preference.PreferenceScreen;
import androidx.preference.SeekBarPreference;

import com.jvdegithub.aiscatcher.tools.InputFilterIP;
import com.jvdegithub.aiscatcher.tools.InputFilterMinMax;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

public class Settings extends AppCompatActivity {

    static boolean is_enabled = true;
    public static void setEnabled(boolean e) {
        is_enabled = e;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getSupportFragmentManager().beginTransaction().replace(android.R.id.content, new SettingsFragment()).commit();
    }

    static void setDefault(Context context) {
        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(context);

        preferences.edit()
                .putString("sSHARINGKEY", "")
                .putString("sSHARINGMODE", "ANONYMOUS")
                .putBoolean("sAUTOSTART", false)
                .putBoolean("sKEEPSCREENON", false)

                .putBoolean("w1SWITCH", false)
                .putString("w1PORT", "8100")

                .putString("oCGF_WIDE", "Default")
                .putString("oMODEL_TYPE", "Default")
                .putBoolean("oFP_DS", false)

                .putString("oOWNMMSI", "")
                .putString("oOWNMODE", "ALL")

                .putString("rRATE", "288K")
                .putBoolean("rRTLAGC", false)
                .putString("rTUNER", "Auto")
                .putBoolean("rBIASTEE", false)
                .putString("rFREQOFFSET", "0")
                .putBoolean("rBANDWIDTH", false)

                .putString("tPROTOCOL", "RTLTCP")
                .putString("tRATE", "240K")
                .putString("tTUNER", "Auto")
                .putString("tHOST", "localhost")
                .putString("tPORT", "12345")

                .putString("sRATE", "96K")
                .putString("sHOST", "localhost")
                .putString("sPORT", "5555")
                .putInt("sGAIN", 14)

                .putBoolean("u1SWITCH", true)
                .putString("u1HOST", "127.0.0.1")
                .putString("u1PORT", "10110")
                .putBoolean("u1JSON", false)

                .putBoolean("u2SWITCH", false)
                .putString("u2HOST", "127.0.0.1")
                .putString("u2PORT", "10111")
                .putBoolean("u2JSON", false)

                .putBoolean("u3SWITCH", false)
                .putString("u3HOST", "127.0.0.1")
                .putString("u3PORT", "10111")
                .putBoolean("u3JSON", false)

                .putBoolean("u4SWITCH", false)
                .putString("u4HOST", "127.0.0.1")
                .putString("u4PORT", "10111")
                .putBoolean("u4JSON", false)

                .putBoolean("s1SWITCH", false)
                .putString("s1PORT", "5012")

                .putInt("mLINEARITY", 17)
                .putString("mRATE", "2500K")
                .putBoolean("mBIASTEE", false)

                .putString("hRATE", "192K")
                .commit();
    }

    static boolean setDefaultOnFirst(Context context) {
        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(context);
        boolean pref_set = preferences.getBoolean("pref_set", false);
        if (!pref_set) setDefault(context);
        preferences.edit().putBoolean("pref_set", true).commit();
        migrateSharing(context);
        return !pref_set;
    }

    public static class SettingsFragment extends PreferenceFragmentCompat implements
            SharedPreferences.OnSharedPreferenceChangeListener {
        @Override
        public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
            setPreferencesFromResource(R.xml.preferences, rootKey);

            ((EditTextPreference) getPreferenceManager().findPreference("sHOST")).setOnBindEditTextListener(validateIP);
            ((EditTextPreference) getPreferenceManager().findPreference("sPORT")).setOnBindEditTextListener(validatePort);
            ((EditTextPreference) getPreferenceManager().findPreference("w1PORT")).setOnBindEditTextListener(validatePort);;
            ((SeekBarPreference) getPreferenceManager().findPreference("sGAIN")).setUpdatesContinuously(true);
            ((EditTextPreference) getPreferenceManager().findPreference("tPORT")).setOnBindEditTextListener(validatePort);
            ((EditTextPreference) getPreferenceManager().findPreference("rFREQOFFSET")).setOnBindEditTextListener(validatePPM);
            ((EditTextPreference) getPreferenceManager().findPreference("tHOST")).setOnBindEditTextListener(validateIP);
            ((EditTextPreference) getPreferenceManager().findPreference("u1HOST")).setOnBindEditTextListener(validateIP);
            ((EditTextPreference) getPreferenceManager().findPreference("u2HOST")).setOnBindEditTextListener(validateIP);
            ((EditTextPreference) getPreferenceManager().findPreference("u3HOST")).setOnBindEditTextListener(validateIP);
            ((EditTextPreference) getPreferenceManager().findPreference("u4HOST")).setOnBindEditTextListener(validateIP);
            ((EditTextPreference) getPreferenceManager().findPreference("u1PORT")).setOnBindEditTextListener(validatePort);
            ((EditTextPreference) getPreferenceManager().findPreference("u2PORT")).setOnBindEditTextListener(validatePort);
            ((EditTextPreference) getPreferenceManager().findPreference("u3PORT")).setOnBindEditTextListener(validatePort);
            ((EditTextPreference) getPreferenceManager().findPreference("u4PORT")).setOnBindEditTextListener(validatePort);
            ((EditTextPreference) getPreferenceManager().findPreference("s1PORT")).setOnBindEditTextListener(validatePort);
            ((SeekBarPreference) getPreferenceManager().findPreference("mLINEARITY")).setUpdatesContinuously(true);

            ((EditTextPreference) getPreferenceManager().findPreference("httpPASS")).setOnBindEditTextListener(editText ->
                    editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD));
            ((EditTextPreference) getPreferenceManager().findPreference("httpINTERVAL")).setOnBindEditTextListener(editText ->
                    editText.setInputType(InputType.TYPE_CLASS_NUMBER));
            ((EditTextPreference) getPreferenceManager().findPreference("oOWNMMSI")).setOnBindEditTextListener(validateMMSI);

            setSummaries();
        }

        private void setSummaries() {
            setSummaryText(new String[]{"w1PORT","tPORT","tHOST","sPORT","sHOST","u1HOST","u1PORT","u2HOST","u2PORT", "u3HOST","u3PORT", "u4HOST","u4PORT", "s1PORT", "rFREQOFFSET", "sSHARINGKEY", "httpURL","httpUSER","httpID","httpINTERVAL"});
            setSummaryList(new String[]{"rTUNER","rRATE","sRATE","tRATE","tPROTOCOL","tTUNER","mRATE","hRATE","oMODEL_TYPE","oCGF_WIDE","httpPROTOCOL","oOWNMODE","sSHARINGMODE"});

            // a sharing key is only used in KEY mode, ListPreference cannot drive
            // android:dependency so the field is gated here
            findPreference("sSHARINGKEY").setEnabled(
                    "KEY".equals(((ListPreference) findPreference("sSHARINGMODE")).getValue()));

            EditTextPreference own = findPreference("oOWNMMSI");
            String mmsi = own.getText();
            own.setSummary(mmsi == null || mmsi.isEmpty() ? "MMSI of own vessel, empty to disable" : mmsi);
            setSummarySeekbar(new String[]{"mLINEARITY", "sGAIN"});
        }

        private void setSummaryText(String[] settings) {

            for (String s : settings) {
                EditTextPreference e = findPreference(s);
                e.setSummary(e.getText());
            }
        }

        private void setSummaryList(String[] settings) {
            for (String s : settings) {
                ListPreference e = findPreference(s);
                e.setSummary(e.getEntry());
            }
        }

        private void setSummarySeekbar(String[] settings) {
            for(String s:settings) {
                SeekBarPreference e = findPreference(s);
                e.setSummary(String.valueOf(e.getValue()));
            }
        }

        @Override
        public void onResume() {
            super.onResume();
            getPreferenceScreen().getSharedPreferences()
                    .registerOnSharedPreferenceChangeListener(this);
            if(!is_enabled)
                Toast.makeText(getContext(), "Settings disabled during run", Toast.LENGTH_SHORT).show();

            PreferenceScreen preferenceScreen = getPreferenceScreen();
            for (int i = 0; i < preferenceScreen.getPreferenceCount(); i++) {
                Preference preference = preferenceScreen.getPreference(i);
                preference.setEnabled(is_enabled);
            }

            final Preference tPROTOCOL = findPreference("tPROTOCOL");
            tPROTOCOL.setOnPreferenceChangeListener((preference, newValue) -> {
                enableTcpTuning(newValue.toString());
                return true;
            });
            enableTcpTuning(tPROTOCOL.getSharedPreferences().getString("tPROTOCOL", ""));
        }

        private void enableTcpTuning(String protocol) {
            boolean on = is_enabled && !"TXT".equals(protocol);
            findPreference("tRATE").setEnabled(on);
            findPreference("tTUNER").setEnabled(on);
        }

        @Override
        public void onPause() {
            super.onPause();
            getPreferenceScreen().getSharedPreferences()
                    .unregisterOnSharedPreferenceChangeListener(this);

            Preference tPROTOCOL = findPreference("tPROTOCOL");
            if (tPROTOCOL != null) {
                tPROTOCOL.setOnPreferenceChangeListener(null);
            }
        }

        public void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String key) {
            setSummaries();
        }

        EditTextPreference.OnBindEditTextListener validatePPM = editText -> {
            editText.selectAll();
            editText.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
            editText.setFilters(new InputFilter[]{new InputFilterMinMax(-150,150)});
        };

        EditTextPreference.OnBindEditTextListener validatePort = editText -> {
            editText.selectAll();
            editText.setInputType(InputType.TYPE_CLASS_NUMBER );
            editText.setFilters(new InputFilter[]{new InputFilterMinMax(0,65536)});
        };

        EditTextPreference.OnBindEditTextListener validateMMSI = editText -> {
            editText.selectAll();
            editText.setInputType(InputType.TYPE_CLASS_NUMBER);
            editText.setFilters(new InputFilter[]{new InputFilter.LengthFilter(9)});
        };

        EditTextPreference.OnBindEditTextListener validateIP = editText -> {
            editText.setKeyListener(DigitsKeyListener.getInstance("0123456789."));
            editText.selectAll();
            editText.setFilters(new InputFilter[]{new InputFilterIP()});
        };
    }

    static public String Apply(Context context) {
        SharedPreferences p = PreferenceManager.getDefaultSharedPreferences(context);

        try {
            int mmsi = SetOwnMMSI(p);

            JSONObject receiver = new JSONObject();
            boolean text = false;
            switch (DeviceManager.getDeviceType()) {
                case RTLSDR:
                    receiver.put("input", "rtlsdr").put("rtlsdr", device(p, "r", "RATE", "TUNER", "FREQOFFSET", "RTLAGC", "BIASTEE")
                            .put("bandwidth", p.getBoolean("rBANDWIDTH", false) ? "192000" : "0"));
                    break;
                case AIRSPY:
                    receiver.put("input", "airspy").put("airspy", device(p, "m", "RATE", "BIASTEE", "LINEARITY"));
                    break;
                case AIRSPYHF:
                    receiver.put("input", "airspyhf").put("airspyhf", device(p, "h", "RATE"));
                    break;
                case SPYSERVER:
                    receiver.put("input", "spyserver").put("spyserver", device(p, "s", "RATE", "PORT", "HOST", "GAIN"));
                    break;
                default:
                    receiver.put("input", "rtltcp").put("rtltcp", device(p, "t", "RATE", "PROTOCOL", "TUNER", "HOST", "PORT"));
                    text = p.getString("tPROTOCOL", "").equals("TXT");
            }

            JSONObject engine = new JSONObject();
            if (!text)
                engine.put("type", p.getString("oMODEL_TYPE", "Default").equals("Default") ? "v2_high" : "1")
                        .put("settings", new JSONObject().put("fp_ds", p.getBoolean("oFP_DS", false) ? "on" : "off"));
            else if (mmsi > 0)
                engine.put("type", "auto").put("settings", new JSONObject().put("nmea_refresh", "on"));
            if (engine.length() > 0)
                receiver.put("engines", new JSONArray().put(engine));

            JSONObject doc = new JSONObject().put("config", "aiscatcher").put("version", 1)
                    .put("receiver", new JSONArray().put(receiver));

            JSONArray udp = new JSONArray();
            for (String u : new String[]{"u1", "u2", "u3", "u4"})
                if (p.getBoolean(u + "SWITCH", true))
                    udp.put(new JSONObject().put("host", p.getString(u + "HOST", "")).put("port", p.getString(u + "PORT", ""))
                            .put("msgformat", p.getBoolean(u + "JSON", false) ? "JSON_NMEA" : "NMEA"));
            doc.put("udp", udp);

            if (p.getBoolean("s1SWITCH", true))
                doc.put("tcp_listener", new JSONArray().put(new JSONObject().put("port", p.getString("s1PORT", "")).put("msgformat", "NMEA")));

            if (p.getBoolean("httpSWITCH", false)) {
                String user = p.getString("httpUSER", ""), pass = p.getString("httpPASS", "");
                String id = p.getString("httpID", ""), interval = p.getString("httpINTERVAL", "60");

                JSONObject http = new JSONObject().put("url", p.getString("httpURL", ""));
                if (!user.isEmpty() || !pass.isEmpty()) http.put("userpwd", user + ":" + pass);
                if (!id.isEmpty()) http.put("stationid", id);
                if (!interval.isEmpty()) http.put("interval", interval);
                http.put("protocol", p.getString("httpPROTOCOL", "AISCATCHER")).put("gzip", p.getBoolean("httpGZIP", false) ? "on" : "off");
                doc.put("http", new JSONArray().put(http));
            }

            String mode = p.getString("sSHARINGMODE", "ANONYMOUS"), key = p.getString("sSHARINGKEY", "");
            boolean share = !mode.equals("NONE") && DeviceManager.isSharableSource();
            doc.put("sharing", share);
            if (share && mode.equals("KEY") && !key.isEmpty())
                doc.put("sharing_key", key);

            return doc.toString();
        } catch (JSONException e) {
            return null;
        }
    }

    static private JSONObject device(SharedPreferences p, String prefix, String... names) throws JSONException {
        JSONObject o = new JSONObject();
        for (String n : names) {
            String key = prefix + n, value;
            if (n.equals("RTLAGC") || n.equals("BIASTEE"))
                value = p.getBoolean(key, true) ? "ON" : "OFF";
            else if (n.equals("LINEARITY") || n.equals("GAIN"))
                value = String.valueOf(p.getInt(key, 0));
            else if ((value = p.getString(key, "")).isEmpty())
                throw new JSONException("No value for " + key);
            o.put(n.equals("RATE") ? "sample_rate" : n.toLowerCase(Locale.ROOT), value);
        }
        return o;
    }

    static public int getWebViewerPort(Context context) {
        SharedPreferences p = PreferenceManager.getDefaultSharedPreferences(context);
        try {
            return p.getBoolean("w1SWITCH", false) ? Integer.parseInt(p.getString("w1PORT", "")) : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    static public boolean getAutoStart(Context context)
    {
        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(context);
        return preferences.getBoolean("sAUTOSTART",false);
    }

    static public boolean getKeepScreenOn(Context context)
    {
        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(context);
        return preferences.getBoolean("sKEEPSCREENON",false);
    }

    static private int SetOwnMMSI(SharedPreferences preferences) {
        String mmsi = preferences.getString("oOWNMMSI", "");
        String mode = preferences.getString("oOWNMODE", "ALL");

        int value = 0;
        try {
            if (!mmsi.isEmpty()) value = Integer.parseInt(mmsi);
        } catch (NumberFormatException e) {
            value = 0;
        }

        int m = 0, interval = 0;
        if (value != 0 && mode.equals("BLOCK"))
            m = 2;
        else if (value != 0 && !mode.equals("ALL")) {
            m = 1;
            interval = Integer.parseInt(mode);
        }
        AisCatcherJava.setOwnMMSI(value, m, interval);
        return value;
    }

    // Carry the old on/off switch over to the three-way mode. Sharing was off by
    // default, so anyone who never touched it keeps it off rather than being opted
    // in by the new Anonymous default.
    static public void migrateSharing(Context context) {
        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(context);

        if (preferences.contains("sSHARINGMODE") || !preferences.contains("sSHARING")) return;

        String mode = "NONE";
        if (preferences.getBoolean("sSHARING", false))
            mode = preferences.getString("sSHARINGKEY", "").isEmpty() ? "ANONYMOUS" : "KEY";

        preferences.edit().putString("sSHARINGMODE", mode).remove("sSHARING").commit();
    }

}
