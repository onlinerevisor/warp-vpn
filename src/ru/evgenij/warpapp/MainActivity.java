package ru.evgenij.warpapp;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.VpnService;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.wireguard.android.backend.Backend;
import com.wireguard.android.backend.GoBackend;
import com.wireguard.android.backend.Tunnel;
import com.wireguard.config.Config;
import com.wireguard.config.InetEndpoint;
import com.wireguard.config.InetNetwork;
import com.wireguard.config.Interface;
import com.wireguard.config.Peer;
import com.wireguard.crypto.Key;
import com.wireguard.crypto.KeyPair;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public class MainActivity extends Activity {
    static final String[] APPS = {
        "com.denz", "com.zello", "com.whatsapp", "org.telegram.messenger",
        "com.facebook.katana", "com.google.android.youtube", "com.instagram.android"
    };
    static final String[] ENDPOINTS = {
        "188.114.98.1:2408", "188.114.96.1:2408", "188.114.97.1:2408",
        "188.114.99.1:2408", "162.159.192.1:2408", "162.159.193.1:2408",
        "162.159.195.1:2408", "188.114.98.1:500", "162.159.192.1:500"
    };

    TextView status;
    Backend backend;
    Tunnel tunnel;
    volatile boolean running = false;
    int endpointIdx = 0;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Updater.check(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(48, 48, 48, 48);
        Button btn = new Button(this);
        btn.setText("Запустить WARP");
        btn.setTextSize(22);
        status = new TextView(this);
        status.setTextSize(16);
        status.setPadding(0, 48, 0, 0);
        btn.setOnClickListener(v -> startWarp());
        root.addView(btn);
        root.addView(status);
        setContentView(root);
        backend = new GoBackend(this);
        tunnel = new Tunnel() {
            public String getName() { return "warp"; }
            public void onStateChange(State s) {
                runOnUiThread(() -> status.setText("Состояние: " + s));
            }
        };
    }

    void startWarp() {
        Intent prep = VpnService.prepare(this);
        if (prep != null) {
            startActivityForResult(prep, 1);
            return;
        }
        status.setText("Поднимаю WARP…");
        new Thread(this::connect).start();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req == 1 && res == RESULT_OK) startWarp();
        else status.setText("Разрешение VPN не дано");
    }

    void connect() {
        try {
            SharedPreferences prefs = getSharedPreferences("warp", MODE_PRIVATE);
            if (!prefs.contains("privateKey")) register(prefs);
            for (int attempt = 0; attempt < ENDPOINTS.length; attempt++) {
                String ep = ENDPOINTS[(endpointIdx + attempt) % ENDPOINTS.length];
                Config cfg = buildConfig(prefs, ep);
                backend.setState(tunnel, Tunnel.State.DOWN, null);
                backend.setState(tunnel, Tunnel.State.UP, cfg);
                running = true;
                // wait for handshake
                for (int i = 0; i < 8; i++) {
                    Thread.sleep(1000);
                    long hs = backend.getStatistics(tunnel).totalRx();
                    if (hs > 0) {
                        endpointIdx = (endpointIdx + attempt) % ENDPOINTS.length;
                        runOnUiThread(() -> status.setText("WARP работает (" + ep + ")"));
                        watch(prefs);
                        return;
                    }
                }
                runOnUiThread(() -> status.setText("Сервер " + ep + " не ответил, пробую следующий…"));
            }
            // all endpoints failed: regenerate config once
            runOnUiThread(() -> status.setText("Запрашиваю новую конфигурацию…"));
            prefs.edit().clear().apply();
            register(prefs);
            endpointIdx = 0;
            connect();
        } catch (Exception e) {
            runOnUiThread(() -> status.setText("Ошибка: " + e.getMessage()));
        }
    }

    void watch(SharedPreferences prefs) {
        // watchdog: if traffic stops for 90s, reconnect
        long lastRx = -1; int still = 0;
        while (running) {
            try {
                Thread.sleep(30000);
                long rx = backend.getStatistics(tunnel).totalRx();
                if (rx == lastRx) {
                    if (++still >= 3) {
                        runOnUiThread(() -> status.setText("Соединение потеряно, переподключаюсь…"));
                        endpointIdx = (endpointIdx + 1) % ENDPOINTS.length;
                        connect();
                        return;
                    }
                } else { still = 0; lastRx = rx; }
            } catch (Exception e) { return; }
        }
    }

    Config buildConfig(SharedPreferences prefs, String endpoint) throws Exception {
        Interface.Builder ib = new Interface.Builder();
        ib.setKeyPair(new KeyPair(Key.fromBase64(prefs.getString("privateKey", ""))));
        ib.addAddress(InetNetwork.parse(prefs.getString("addr4", "172.16.0.2/32")));
        String addr6 = prefs.getString("addr6", "");
        if (!addr6.isEmpty()) ib.addAddress(InetNetwork.parse(addr6));
        ib.addDnsServer(InetAddress.getByName("1.1.1.1"));
        ib.setMtu(1280);
        Set<String> included = new HashSet<>();
        for (String pkg : APPS) {
            try { getPackageManager().getPackageInfo(pkg, 0); included.add(pkg); }
            catch (Exception ignored) {}
        }
        if (!included.isEmpty()) ib.includeApplications(included);
        Peer.Builder pb = new Peer.Builder();
        pb.setPublicKey(Key.fromBase64(prefs.getString("peerKey", "")));
        pb.setEndpoint(InetEndpoint.parse(endpoint));
        pb.addAllowedIp(InetNetwork.parse("0.0.0.0/0"));
        pb.addAllowedIp(InetNetwork.parse("::/0"));
        pb.setPersistentKeepalive(25);
        return new Config.Builder().setInterface(ib.build()).addPeer(pb.build()).build();
    }

    void register(SharedPreferences prefs) throws Exception {
        KeyPair kp = new KeyPair();
        JSONObject body = new JSONObject();
        body.put("key", kp.getPublicKey().toBase64());
        body.put("install_id", "");
        body.put("fcm_token", "");
        body.put("tos", Instant.now().toString());
        body.put("model", "Android");
        body.put("serial_number", "");
        body.put("locale", "ru_RU");
        body.put("type", "Android");
        HttpURLConnection c = (HttpURLConnection) new URL(
            "https://api.cloudflareclient.com/v0a5641/reg").openConnection();
        c.setRequestMethod("POST");
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("User-Agent", "okhttp/3.12.1");
        c.setRequestProperty("CF-Client-Version", "a-6.33-3596");
        c.setDoOutput(true);
        try (OutputStream os = c.getOutputStream()) {
            os.write(body.toString().getBytes(StandardCharsets.UTF_8));
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                c.getResponseCode() < 400 ? c.getInputStream() : c.getErrorStream()))) {
            String line; while ((line = r.readLine()) != null) sb.append(line);
        }
        JSONObject resp = new JSONObject(sb.toString());
        JSONObject cfg = resp.getJSONObject("config");
        JSONObject peer = cfg.getJSONArray("peers").getJSONObject(0);
        JSONObject iface = cfg.getJSONObject("interface");
        JSONObject addrs = iface.getJSONObject("addresses");
        prefs.edit()
            .putString("privateKey", kp.getPrivateKey().toBase64())
            .putString("peerKey", peer.getString("public_key"))
            .putString("addr4", addrs.getString("v4") + "/32")
            .putString("addr6", addrs.optString("v6", "").isEmpty() ? "" : addrs.getString("v6") + "/128")
            .apply();
    }
}
