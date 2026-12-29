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
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Weather = IP geolocation (ipwho.is for district-level coordinates, ip-api for Chinese
 * names) + Open-Meteo current weather. Refreshes at most every 30 minutes, caches the
 * last result in SharedPreferences so offline shows stale data silently. Manual city
 * override goes through Open-Meteo's geocoder.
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
    private final AtomicBoolean busy = new AtomicBoolean(false);

    WeatherRepository(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    WeatherData cached() {
        if (!prefs.contains("weather_updated") || !prefs.contains("weather_temp")) return null;
        String label = prefs.getString("loc_label", "");
        if (label.length() == 0) return null;
        return new WeatherData(label, prefs.getFloat("weather_temp", 0f),
                prefs.getInt("weather_code", 3), prefs.getLong("weather_updated", 0L));
    }

    String manualCity() {
        return prefs.getString("manual_city", "");
    }

    /** Refresh only when older than 30 min (or forced); silently delivers cached data. */
    void refreshIfNeeded(boolean force, final Callback cb) {
        final WeatherData cached = cached();
        long now = System.currentTimeMillis();
        boolean manual = manualCity().length() > 0;
        long locTs = prefs.getLong("loc_updated", 0L);
        boolean needLoc = !manual && (force || locTs == 0L || now - locTs > LOCATION_TTL_MS || !prefs.contains("loc_lat"));
        boolean needWeather = force || cached == null || now - prefs.getLong("weather_updated", 0L) > WEATHER_TTL_MS;
        if (!needLoc && !needWeather) {
            if (cached != null) main.post(new Runnable() {
                @Override
                public void run() {
                    cb.onResult(cached, null);
                }
            });
            return;
        }
        if (!busy.compareAndSet(false, true)) return;
        executor.execute(new Runnable() {
            @Override
            public void run() {
                WeatherData result = cached;
                String status = null;
                try {
                    Loc loc = resolveLocation(needLoc, null);
                    if (loc != null) {
                        saveLocation(loc);
                        result = fetchWeather(loc);
                        if (result == null) status = "网络不可用，保留上次天气";
                        else status = null;
                    } else {
                        status = "IP 定位失败，保留上次天气";
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "weather refresh: " + t);
                    status = "网络不可用，保留上次天气";
                } finally {
                    busy.set(false);
                }
                if (result == null) result = cached();
                final WeatherData out = result;
                final String st = status;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        cb.onResult(out, st);
                    }
                });
            }
        });
    }

    /** Used by the settings panel: geocode a city name, save as manual override, fetch. */
    void setManualCity(final String city, final Callback cb) {
        if (!busy.compareAndSet(false, true)) return;
        executor.execute(new Runnable() {
            @Override
            public void run() {
                WeatherData result = cached();
                String status;
                try {
                    if (city == null || city.trim().length() == 0) {
                        prefs.edit().remove("manual_city").apply();
                        Loc loc = locateIp();
                        if (loc == null) {
                            status = "定位失败";
                        } else {
                            saveLocation(loc);
                            result = fetchWeather(loc);
                            status = result == null ? "天气获取失败" : "已恢复自动定位";
                        }
                    } else {
                        Loc loc = geocodeCity(city.trim());
                        if (loc == null) {
                            status = "未找到该城市";
                        } else {
                            prefs.edit().putString("manual_city", city.trim()).apply();
                            saveLocation(loc);
                            result = fetchWeather(loc);
                            status = result == null ? "城市已保存，天气获取失败" : "已保存：" + loc.label;
                        }
                    }
                } catch (Throwable t) {
                    status = "网络不可用";
                } finally {
                    busy.set(false);
                }
                if (result == null) result = cached();
                final WeatherData out = result;
                final String st = status;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        cb.onResult(out, st);
                    }
                });
            }
        });
    }

    void shutdown() {
        executor.shutdownNow();
    }

    private Loc resolveLocation(boolean needLoc, String unused) {
        String manual = manualCity();
        if (manual.length() > 0) {
            if (needLoc || !prefs.contains("loc_lat")) {
                Loc g = geocodeCity(manual);
                if (g != null) return g;
            }
            if (prefs.contains("loc_lat")) {
                return new Loc(Double.longBitsToDouble(prefs.getLong("loc_lat", 0L)),
                        Double.longBitsToDouble(prefs.getLong("loc_lon", 0L)),
                        prefs.getString("loc_label", manual));
            }
        }
        if (needLoc || !prefs.contains("loc_lat")) {
            Loc ip = locateIp();
            if (ip != null) return ip;
        }
        if (prefs.contains("loc_lat")) {
            return new Loc(Double.longBitsToDouble(prefs.getLong("loc_lat", 0L)),
                    Double.longBitsToDouble(prefs.getLong("loc_lon", 0L)),
                    prefs.getString("loc_label", ""));
        }
        return null;
    }

    private Loc locateIp() {
        // 1) ipwho.is: city/district-level coordinates and names.
        String regionEn = "", cityEn = "";
        double lat = Double.NaN, lon = Double.NaN;
        try {
            JSONObject o = new JSONObject(httpGet("https://ipwho.is/", 6000));
            if (o.optBoolean("success", false)) {
                lat = o.optDouble("latitude", Double.NaN);
                lon = o.optDouble("longitude", Double.NaN);
                regionEn = o.optString("region", "");
                cityEn = o.optString("city", "");
            }
        } catch (Throwable t) {
            Log.w(TAG, "ipwho failed: " + t);
        }

        // 2) ip-api (Chinese names). It supplies the localized name label; coordinates
        //    come from ipwho when that succeeded.
        String label = null;
        String country = "";
        try {
            JSONObject a = new JSONObject(httpGet(
                    "http://ip-api.com/json/?lang=zh-CN&fields=status,country,regionName,city,district,lat,lon", 5000));
            if ("success".equals(a.optString("status"))) {
                String rn = a.optString("regionName", "");
                String ct = a.optString("city", "");
                String ds = a.optString("district", "");
                country = a.optString("country", "");
                if (Double.isNaN(lat) || Double.isNaN(lon)) {
                    lat = a.optDouble("lat", Double.NaN);
                    lon = a.optDouble("lon", Double.NaN);
                }
                label = composeLabel(country, rn, ct, ds);
            }
        } catch (Throwable t) {
            Log.w(TAG, "ip-api failed: " + t);
        }

        if (label == null || label.length() == 0) {
            label = localizeFromEnglish(regionEn, cityEn);
        }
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
    private static String composeLabel(String country, String region, String city, String district) {
        return composeLabel(country, region, city, district, null);
    }

    /**
     * Same rule as above, but the caller may also pass the place name the geocoder itself
     * reported. When a county resolves, the address block often carries only the province,
     * so falling back to that reported name keeps the district in the label instead of
     * showing the province twice.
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
        if (base.length() == 0) return c == null ? "" : c;
        if (c != null && c.length() > 0 && !c.equals(base) && !city.equalsIgnoreCase(region)) {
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

    private Loc geocodeCity(String name) {
        Loc known = knownPlace(name);
        if (known != null) return known;

        // Nominatim first. It reads a Chinese query by its characters rather than against a
        // romanised index, so a name that is also a transliteration of a foreign city
        // resolves to the intended place. Open-Meteo matches the same string against
        // romanised spellings and can land on an unrelated same-named town.
        Loc osm = geocodeNominatim(name);
        if (osm != null) return osm;

        // Fall back to Open-Meteo for romanised queries and places OSM files differently.
        return geocodeOpenMeteo(name);
    }

    private Loc geocodeOpenMeteo(String name) {
        try {
            String url = "https://geocoding-api.open-meteo.com/v1/search?name="
                    + URLEncoder.encode(name, "UTF-8") + "&count=10&language=zh&format=json";
            JSONObject o = new JSONObject(httpGet(url, 7000));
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
            Log.w(TAG, "geocode open-meteo failed: " + t);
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
    private Loc geocodeNominatim(String name) {
        try {
            String url = "https://nominatim.openstreetmap.org/search?q="
                    + URLEncoder.encode(name, "UTF-8")
                    + "&format=jsonv2&limit=1&accept-language=zh&addressdetails=1";
            JSONArray arr = new JSONArray(httpGet(url, 8000));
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
            Log.w(TAG, "geocode nominatim failed: " + t);
            return null;
        }
    }


    /**
     * Manual city lookup entry point. Resolution order: OpenStreetMap's Nominatim, then
     * Open-Meteo, then the IPv4-based ip-api lookup for a Chinese label.
     *
     * No gazetteer is bundled. Nominatim covers counties and districts that Open-Meteo
     * leaves out, and reads Chinese names correctly; Open-Meteo remains as a fallback.
     */
    private static Loc knownPlace(String query) {
        return null;
    }

    private WeatherData fetchWeather(Loc loc) {
        try {
            String url = String.format(Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                            + "&current_weather=true&temperature_unit=celsius&timezone=auto",
                    loc.lat, loc.lon);
            JSONObject o = new JSONObject(httpGet(url, 7000));
            JSONObject cw = o.getJSONObject("current_weather");
            float temp = (float) cw.getDouble("temperature");
            int code = cw.optInt("weathercode", cw.optInt("weather_code", 3));
            long now = System.currentTimeMillis();
            prefs.edit()
                    .putFloat("weather_temp", temp)
                    .putInt("weather_code", code)
                    .putLong("weather_updated", now)
                    .putString("loc_label", loc.label)
                    .apply();
            return new WeatherData(loc.label, temp, code, now);
        } catch (Throwable t) {
            Log.w(TAG, "weather fetch failed: " + t);
            return null;
        }
    }

    private void saveLocation(Loc loc) {
        prefs.edit()
                .putLong("loc_lat", Double.doubleToRawLongBits(loc.lat))
                .putLong("loc_lon", Double.doubleToRawLongBits(loc.lon))
                .putString("loc_label", loc.label)
                .putLong("loc_updated", System.currentTimeMillis())
                .apply();
    }

    private static String httpGet(String urlStr, int timeoutMs) throws Exception {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("User-Agent", "AuraTV/1.0 (Android TV)");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) return null;
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
            }
            return sb.toString();
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
