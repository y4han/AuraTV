package io.github.aura.tvlauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Optional HTTPS weather. Auto mode uses ipwho.is. Manual city lookup uses
 * Nominatim and Open-Meteo. Only a successful forecast replaces the snapshot.
 */
final class WeatherRepository {
    private static final String TAG = "AuraTV";
    private static final String PREFS = "aura_prefs";
    private static final long WEATHER_TTL_MS = 30L * 60L * 1000L;
    private static final long LOCATION_TTL_MS = 24L * 60L * 60L * 1000L;

    static final class WeatherData {
        final String label;
        final float temperatureC;
        final int weatherCode;
        final long updatedAt;

        WeatherData(String label, float temperatureC, int weatherCode, long updatedAt) {
            this.label = label;
            this.temperatureC = temperatureC;
            this.weatherCode = weatherCode;
            this.updatedAt = updatedAt;
        }
    }

    interface Callback {
        void onResult(WeatherData data, String status);
    }

    private static final class Loc {
        final double lat, lon;
        final String label;

        Loc(double lat, double lon, String label) {
            this.lat = lat;
            this.lon = lon;
            this.label = label;
        }
    }

    private final SharedPreferences prefs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    // Requests, preference writes and callbacks are serialized on the main thread.
    // The worker can check the generation to skip superseded network work.
    private static final String ENABLED = "weather_enabled";
    private volatile long generation;
    private volatile HttpURLConnection activeConnection;
    private boolean busy;
    private boolean automatic;
    private boolean closed;

    WeatherRepository(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    boolean isEnabled() {
        return prefs.getBoolean(ENABLED, true);
    }

    void disable() {
        cancelRequests();
        prefs.edit().putBoolean(ENABLED, false).apply();
    }

    void pauseAutomaticRefresh() {
        // Let an explicit city change finish even if the user switches apps.
        if (busy && automatic) cancelRequests();
    }

    private void cancelRequests() {
        generation++;
        busy = false;
        final HttpURLConnection conn = activeConnection;
        if (conn != null) {
            // Some Android network implementations can block during disconnect.
            new Thread(new Runnable() {
                @Override public void run() {
                    try { conn.disconnect(); } catch (RuntimeException ignored) { }
                }
            }, "AuraWeatherClose").start();
        }
    }

    WeatherData cached() {
        return isEnabled() ? storedSnapshot() : null;
    }

    private WeatherData storedSnapshot() {
        if (!prefs.contains("weather_updated") || !prefs.contains("weather_temp")) return null;
        long updated = prefs.getLong("weather_updated", 0L);
        String label = prefs.getString("weather_label", null);
        if (label == null) {
            // Legacy builds shared loc_label. A newer location may belong to a failed fetch.
            if (prefs.getLong("loc_updated", 0L) > updated) return null;
            label = prefs.getString("loc_label", "");
        }
        if (label.isEmpty()) return null;
        return new WeatherData(label, prefs.getFloat("weather_temp", 0f),
                prefs.getInt("weather_code", 3), updated);
    }

    String manualCity() {
        return prefs.getString("manual_city", "");
    }

    /** Refresh only when older than 30 min (or forced); silently delivers cached data. */
    void refreshIfNeeded(boolean force, final Callback cb) {
        if (closed || busy || !isEnabled()) return;
        final WeatherData cached = cached();
        long now = System.currentTimeMillis();
        Loc saved = savedLocation();
        long locTs = prefs.getLong("loc_updated", 0L);
        boolean needLoc = saved == null || (manualCity().isEmpty()
                && (force || locTs <= 0L || now < locTs || now - locTs >= LOCATION_TTL_MS));
        boolean needWeather = force || cached == null || now < cached.updatedAt
                || now - cached.updatedAt >= WEATHER_TTL_MS || locTs > cached.updatedAt
                || (saved != null && !cached.label.equals(saved.label));
        if (!needLoc && !needWeather) {
            cb.onResult(cached, null);
            return;
        }
        request(null, saved, needLoc, cb);
    }

    /** Only explicit user actions can re-enable weather. An empty choice selects IP. */
    void setManualCity(String city, Callback cb) {
        if (closed || city == null) return;
        String query = city.trim();
        Loc saved = !query.isEmpty() && query.equals(manualCity()) ? savedLocation() : null;
        request(query, saved, saved == null, cb);
    }

    // null = periodic refresh, empty = return to automatic location, otherwise a city.
    private void request(String choice, Loc saved, boolean needLoc, Callback cb) {
        final String query = choice == null ? manualCity() : choice;
        final long id = ++generation;
        busy = true;
        automatic = choice == null;
        executor.execute(new Runnable() {
            @Override
            public void run() {
                if (id != generation) return;
                Loc loc = saved;
                long locatedAt = 0L;
                WeatherData weather = null;
                try {
                    if (needLoc) {
                        Loc fresh = query.isEmpty() ? locateIp(id) : geocodeCity(query, id);
                        if (fresh != null) {
                            loc = fresh;
                            locatedAt = System.currentTimeMillis();
                        }
                    }
                    if (id != generation) return;
                    if (loc != null) weather = fetchWeather(loc, id);
                } catch (Exception e) {
                    Log.w(TAG, "weather request failed: " + e.getClass().getSimpleName());
                }
                final Loc location = loc;
                final long locationTime = locatedAt;
                final WeatherData result = weather;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (id != generation) return;
                        busy = false;
                        finish(choice, location, locationTime, result, cb);
                    }
                });
            }
        });
    }

    private void finish(String choice, Loc loc, long locatedAt, WeatherData weather, Callback cb) {
        WeatherData previous = storedSnapshot();
        SharedPreferences.Editor edit = prefs.edit();
        String status;
        if (choice == null) {
            status = loc == null ? "定位失败" : weather == null ? "天气获取失败" : null;
        } else if (choice.isEmpty()) {
            edit.putBoolean(ENABLED, true).remove("manual_city");
            if (loc == null) {
                // A failed reset must not turn the previous manual coordinates into an IP fix.
                edit.remove("loc_lat").remove("loc_lon").remove("loc_label").remove("loc_updated");
            }
            status = loc == null ? "自动定位失败" : weather == null ? "天气获取失败" : "已恢复自动定位";
        } else if (loc == null) {
            status = "未找到该城市";
        } else {
            edit.putBoolean(ENABLED, true).putString("manual_city", choice);
            status = weather == null ? "城市已保存，天气获取失败" : "已保存：" + loc.label;
        }
        if (locatedAt > 0L) {
            edit.putLong("loc_lat", Double.doubleToRawLongBits(loc.lat))
                    .putLong("loc_lon", Double.doubleToRawLongBits(loc.lon))
                    .putString("loc_label", loc.label)
                    .putLong("loc_updated", locatedAt);
        }
        if (weather != null) {
            edit.putString("weather_label", weather.label)
                    .putFloat("weather_temp", weather.temperatureC)
                    .putInt("weather_code", weather.weatherCode)
                    .putLong("weather_updated", weather.updatedAt);
        } else {
            if (prefs.contains("weather_temp") && !prefs.contains("weather_label")) {
                // Preserve a valid legacy snapshot before changing the location keys.
                edit.putString("weather_label", previous == null ? "" : previous.label);
            }
        }
        edit.apply();
        if (!isEnabled()) {
            cb.onResult(null, status + "，天气仍关闭");
        } else if (weather == null && previous != null) {
            cb.onResult(previous, status + "，保留上次天气");
        } else {
            cb.onResult(weather, status);
        }
    }

    void shutdown() {
        closed = true;
        cancelRequests();
        executor.shutdownNow();
    }

    private Loc savedLocation() {
        String label = prefs.getString("loc_label", "");
        if (label.isEmpty() || !prefs.contains("loc_lat") || !prefs.contains("loc_lon")) return null;
        return new Loc(Double.longBitsToDouble(prefs.getLong("loc_lat", 0L)),
                Double.longBitsToDouble(prefs.getLong("loc_lon", 0L)), label);
    }

    private Loc locateIp(long id) {
        String regionEn = "", cityEn = "";
        double lat = Double.NaN, lon = Double.NaN;
        try {
            JSONObject o = new JSONObject(httpGet(id, "https://ipwho.is/", 6000));
            if (o.optBoolean("success", false)) {
                lat = o.optDouble("latitude", Double.NaN);
                lon = o.optDouble("longitude", Double.NaN);
                regionEn = o.optString("region", "");
                cityEn = o.optString("city", "");
            }
        } catch (Throwable t) {
            Log.w(TAG, "ipwho failed: " + t.getClass().getSimpleName());
        }

        String label = localizeFromEnglish(regionEn, cityEn);
        if (label.length() == 0) label = "本地";
        if (Double.isNaN(lat) || Double.isNaN(lon)) return null;
        return new Loc(lat, lon, label);
    }

    /**
     * Builds the two-part name shown in the corner.
     *
     * Use province and district for Chinese addresses. Elsewhere prefer the city
     * to avoid repeating a location written in two different scripts.
     */
    private static String composeLabel(String country, String region, String city,
                                        String district, String fallback) {
        boolean inChina = country != null
                && (country.contains("中国") || country.equalsIgnoreCase("China"));
        String regionShort = shortRegion(region);
        String cityShort = shortRegion(city);

        if (inChina) {
            String head = regionShort.length() > 0 ? regionShort : cityShort;
            String tail = "";
            if (district != null && district.trim().length() > 0) {
                tail = shortRegion(district);
            }
            if (tail.length() == 0 && fallback != null && fallback.trim().length() > 0) {
                tail = shortRegion(fallback);
            }
            if (tail.length() == 0 && cityShort.length() > 0 && !cityShort.equals(head)) {
                tail = cityShort;
            }
            if (head.length() == 0) head = tail;
            if (tail.length() == 0 || tail.equals(head)) return head;
            return head + " · " + tail;
        }

        // Abroad: prefer the city, fall back to the region, and never repeat both when
        // one is already contained in the other.
        if (cityShort.length() > 0 && !regionShort.contains(cityShort)
                && !cityShort.contains(regionShort)) {
            return cityShort;
        }
        return cityShort.length() > 0 ? cityShort : regionShort;
    }

    private static String localizeFromEnglish(String region, String city) {
        String r = translatePlace(region);
        String base = shortRegion(r == null ? region : r);
        String c = translatePlace(city);
        if (c == null) c = shortRegion(city);
        if (base.length() == 0) return c;
        if (c.length() > 0 && !c.equals(base) && !city.equalsIgnoreCase(region)) {
            return base + " · " + c;
        }
        return base;
    }

    private static String shortRegion(String s) {
        if (s == null) return "";
        String r = s.trim();

        // OSM writes places that have two valid scripts separated by a slash
        // ("NameA/NameB"). Keeping one form is enough for a corner label.
        int slash = r.indexOf('/');
        if (slash > 0) r = r.substring(0, slash).trim();

        // "县" is deliberately absent: for a two-character county name the suffix is part
        // of the name itself, and stripping it would leave a meaningless single character.
        // 都 and 府 only appear on Japanese prefectures, where dropping them reads better.
        String[] suffixes = {"壮族自治区", "回族自治区", "维吾尔自治区", "特别行政区",
                "自治区", "省", "市", "都", "府"};
        for (String suf : suffixes) {
            if (r.length() > suf.length() + 1 && r.endsWith(suf)) {
                return r.substring(0, r.length() - suf.length());
            }
        }
        return r;
    }

    /**
     * A short English-to-Chinese map for the biggest cities, so a fallback label reads
     * naturally when the geocoder returns a romanised name. Worldwide names stay as the
     * geocoder returns them; nothing here is tied to one region.
     */
    private static String translatePlace(String en) {
        if (en == null) return null;
        String k = en.trim().toLowerCase(Locale.US).replace(" shi", "").replace(" city", "");
        switch (k) {
            case "beijing": return "北京";
            case "shanghai": return "上海";
            case "guangzhou": return "广州";
            case "shenzhen": return "深圳";
            case "chengdu": return "成都";
            case "hangzhou": return "杭州";
            case "nanjing": return "南京";
            case "wuhan": return "武汉";
            case "xian": return "西安";
            case "tianjin": return "天津";
            case "qingdao": return "青岛";
            case "jinan": return "济南";
            default: return null;
        }
    }

    private Loc geocodeCity(String name, long id) {
        // Nominatim first. It reads a Chinese query by its characters rather than against a
        // romanised index, so a name that is also a transliteration of a foreign city
        // resolves to the intended place. Open-Meteo matches the same string against
        // romanised spellings and can land on an unrelated same-named town.
        Loc osm = geocodeNominatim(name, id);
        if (osm != null) return osm;

        // Fall back to Open-Meteo for romanised queries and places OSM files differently.
        return geocodeOpenMeteo(name, id);
    }

    private Loc geocodeOpenMeteo(String name, long id) {
        try {
            String url = "https://geocoding-api.open-meteo.com/v1/search?name="
                    + URLEncoder.encode(name, "UTF-8") + "&count=10&language=zh&format=json";
            JSONObject o = new JSONObject(httpGet(id, url, 7000));
            JSONArray arr = o.optJSONArray("results");
            if (arr == null || arr.length() == 0) return null;

            // Among the matches, take the most populated one rather than the first. A short
            // query collides with many same-named places, and the first hit is not
            // necessarily the intended one.
            JSONObject best = arr.getJSONObject(0);
            double bestPop = best.optDouble("population", 0);
            for (int i = 1; i < arr.length(); i++) {
                JSONObject c = arr.getJSONObject(i);
                double pop = c.optDouble("population", 0);
                if (pop > bestPop) {
                    bestPop = pop;
                    best = c;
                }
            }

            double lat = best.getDouble("latitude");
            double lon = best.getDouble("longitude");
            String nm = best.optString("name", name);
            String shortName = shortRegion(nm);
            if (shortName.length() == 0) shortName = nm;
            String admin1 = shortRegion(best.optString("admin1", ""));
            String country = best.optString("country", "");
            String label = composeLabel(country, admin1, shortName, "", shortName);
            return new Loc(lat, lon, label);
        } catch (Throwable t) {
            Log.w(TAG, "geocode open-meteo failed: " + t.getClass().getSimpleName());
            return null;
        }
    }

    /**
     * OpenStreetMap's geocoder, and the primary lookup. It indexes administrative
     * boundaries down to county level, which Open-Meteo does not, and it reads a Chinese
     * query by its characters rather than against a romanised index. The address block
     * names each level directly, so the label is assembled from it instead of by taking
     * display_name apart.
     */
    private Loc geocodeNominatim(String name, long id) {
        try {
            String url = "https://nominatim.openstreetmap.org/search?q="
                    + URLEncoder.encode(name, "UTF-8")
                    + "&format=jsonv2&limit=1&accept-language=zh&addressdetails=1";
            JSONArray arr = new JSONArray(httpGet(id, url, 8000));
            if (arr.length() == 0) return null;
            JSONObject r = arr.getJSONObject(0);
            double lat = r.getDouble("lat");
            double lon = r.getDouble("lon");

            JSONObject addr = r.optJSONObject("address");
            String country = addr == null ? "" : addr.optString("country", "");
            String state = addr == null ? "" : addr.optString("state", "");
            String city = addr == null ? ""
                    : addr.optString("city",
                      addr.optString("town",
                      addr.optString("municipality", "")));
            String county = addr == null ? "" : addr.optString("county", "");
            String display = r.optString("name", name);
            if (display.length() == 0) display = name;

            // A prefecture-level result carries neither state nor city: the whole entry is
            // the top-level name. Pass it as the region so the label stays short instead of
            // printing the same name twice.
            if (state.length() == 0 && city.length() == 0 && county.length() == 0) {
                state = display;
            }

            return new Loc(lat, lon, composeLabel(country, state, city, county, display));
        } catch (Throwable t) {
            Log.w(TAG, "geocode nominatim failed: " + t.getClass().getSimpleName());
            return null;
        }
    }


    private WeatherData fetchWeather(Loc loc, long id) {
        try {
            String url = String.format(Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                            + "&current_weather=true&temperature_unit=celsius&timezone=auto",
                    loc.lat, loc.lon);
            JSONObject o = new JSONObject(httpGet(id, url, 7000));
            JSONObject cw = o.getJSONObject("current_weather");
            float temp = (float) cw.getDouble("temperature");
            int code = cw.optInt("weathercode", cw.optInt("weather_code", 3));
            long now = System.currentTimeMillis();
            return new WeatherData(loc.label, temp, code, now);
        } catch (Throwable t) {
            Log.w(TAG, "weather fetch failed: " + t.getClass().getSimpleName());
            return null;
        }
    }

    // Only the worker waits. A replacement Activity shares this process-wide budget.
    private static long lastSearchNs;
    private static synchronized void paceSearch() throws InterruptedException {
        while (lastSearchNs != 0) {
            long remaining = 1_000_000_000L - (System.nanoTime() - lastSearchNs);
            if (remaining <= 0) break;
            Thread.sleep(remaining / 1_000_000L + 1);
        }
        lastSearchNs = System.nanoTime();
    }

    private String httpGet(long id, String urlStr, int timeoutMs) throws Exception {
        if (id != generation) return null;
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            if (!"https".equals(url.getProtocol())) return null;
            if ("nominatim.openstreetmap.org".equals(url.getHost())) paceSearch();
            if (id != generation) return null;
            conn = (HttpURLConnection) url.openConnection();
            activeConnection = conn;
            if (id != generation) return null;
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("User-Agent", "AuraTV (Android TV, https://github.com/y4han/AuraTV)");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) return null;
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
            }
            return sb.toString();
        } finally {
            activeConnection = null;
            if (conn != null) conn.disconnect();
        }
    }
}
