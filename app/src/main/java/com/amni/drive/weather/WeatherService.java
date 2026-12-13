package com.amni.drive.weather;
import com.amni.drive.helium.HeliumCore;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
public final class WeatherService {
    public static WeatherNow fetch(double lat, double lon) {
        HttpURLConnection conn = null;
        try {
            String u = String.format(Locale.US, "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,weather_code,wind_speed_10m,relative_humidity_2m&temperature_unit=fahrenheit&wind_speed_unit=mph", lat, lon);
            conn = (HttpURLConnection) new URL(u).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("User-Agent", "Amni-Drive/3.0");
            if (conn.getResponseCode() != 200) return null;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = conn.getInputStream()) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            String body = new String(out.toByteArray(), StandardCharsets.UTF_8);
            int[] parsed = HeliumCore.parseWeather(body);
            return parsed != null && parsed.length == 4 ? new WeatherNow(parsed[0], parsed[1], parsed[2], parsed[3]) : null;
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
