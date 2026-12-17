package online.shangshui.starriver.tv;

import org.json.JSONObject;
import javax.net.ssl.HttpsURLConnection;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;

final class PairingClient {
    static final class Rejected extends IOException {
        final int status;

        Rejected(int status) { this.status = status; }
    }

    private PairingClient() {}

    static String claim(String code) throws Exception {
        HttpsURLConnection connection = (HttpsURLConnection) new URL(
                "https://" + TableLink.HOST + "/api/v1/clock-display/pair").openConnection();
        byte[] body = new JSONObject().put("code", code).toString().getBytes(StandardCharsets.UTF_8);
        try {
            connection.setConnectTimeout(7000);
            connection.setReadTimeout(7000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Accept", "application/json");
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(body.length);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(body);
            }
            int status = connection.getResponseCode();
            if (status != 200) throw new Rejected(status);
            String token;
            try (InputStream input = connection.getInputStream()) {
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                byte[] buffer = new byte[512];
                int length;
                while ((length = input.read(buffer)) != -1) {
                    if (output.size() + length > 8192) throw new IOException("Pairing response too long");
                    output.write(buffer, 0, length);
                }
                JSONObject result = new JSONObject(output.toString("UTF-8"));
                if (result.getInt("code") != 0) throw new Rejected(422);
                token = result.getString("data");
            }
            String link = TableLink.normalize(token);
            if (link == null) throw new IOException("Pairing response is invalid");
            return link;
        } finally {
            connection.disconnect();
        }
    }
}
