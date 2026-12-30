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
    AnimView anim;
    static volatile String lastState = "Не подключено";
    static MainActivity instance;
    Backend backend;
    Tunnel tunnel;
    volatile boolean running = false;
    volatile int generation = 0;
    int endpointIdx = 0;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        instance = this;
        getWindow().setStatusBarColor(android.graphics.Color.BLACK);
        getWindow().getDecorView().setSystemUiVisibility(0);
        Updater.check(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(48, 160, 48, 48); root.setFitsSystemWindows(true);
        Button btn = new Button(this);
        btn.setText("Запустить WARP");
        btn.setTextSize(22);
        status = new TextView(this);
        status.setText(lastState);
        status.setTextSize(16);
        status.setPadding(0, 48, 0, 0);
        btn.setOnClickListener(v -> startWarp());
        root.addView(btn);
        Button btnOff = new Button(this);
        btnOff.setText("Отключить туннель");
        btnOff.setTextSize(22);
        btnOff.setOnClickListener(v -> stopWarp());
        root.addView(btnOff);
        root.addView(status);
        anim = new AnimView(this);
        anim.setLayoutParams(new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 700));
        root.addView(anim);
        setContentView(root);
        backend = new GoBackend(this);
        tunnel = new Tunnel() {
            public String getName() { return "warp"; }
            public void onStateChange(State s) {
                lastState = s == State.UP ? "Копаю туннель, когда докопаю — сообщу" : "Не подключено";
                if (instance != null) instance.runOnUiThread(() -> instance.status.setText(lastState));
            }
        };
    }

    @Override protected void onResume() {
        super.onResume();
        String err = getSharedPreferences("warp", MODE_PRIVATE).getString("lastError", "");
        if (!err.isEmpty() && !running) lastState = err;
        status.setText(lastState);
        new Thread(() -> {
            try {
                long rx = backend.getStatistics(tunnel).totalRx();
                if (rx > 0 && !lastState.startsWith("Zello")) {
                    lastState = "Zello, WhatsApp, Telegram, Facebook, YouTube, Instagram. Теперь шахтёры и никто кроме тебя их не видит 🤫";
                    runOnUiThread(() -> status.setText(lastState));
                }
            } catch (Exception ignored) {}
        }).start();
    }
    void stopWarp() {
        running = false;
        generation++;
        new Thread(() -> {
            try { backend.setState(tunnel, Tunnel.State.DOWN, null); } catch (Exception ignored) {}
            lastState = "Не подключено";
            runOnUiThread(() -> { status.setText(lastState); if (anim != null) anim.setMode(0); });
        }).start();
    }

    void startWarp() {
        Intent prep = VpnService.prepare(this);
        if (prep != null) {
            startActivityForResult(prep, 1);
            return;
        }
        lastState = "Копаю туннель, когда докопаю — сообщу"; status.setText(lastState); if (anim != null) anim.setMode(1);
        running = true;
        int gen = ++generation;
        new Thread(() -> connect(gen)).start();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req == 1 && res == RESULT_OK) startWarp();
        else status.setText("Разрешение VPN не дано");
    }

    static final String[] SERVICE_RANGES = {
        // Zello (Google Cloud)
        "34.149.125.0/24","34.128.0.0/10","35.192.0.0/12",
        // Telegram
        "91.108.0.0/16","149.154.160.0/20","185.76.151.0/24",
        // Meta (WhatsApp/Facebook/Instagram)
        "31.13.64.0/18","157.240.0.0/16","185.60.216.0/22","69.63.176.0/20",
        "69.171.224.0/19","74.119.76.0/22","103.4.96.0/22","129.134.0.0/16",
        "173.252.64.0/18","179.60.192.0/22","185.89.216.0/22","204.15.20.0/22",
        // Google / YouTube
        "142.250.0.0/15","172.217.0.0/16","216.58.192.0/19","74.125.0.0/16",
        "108.177.0.0/17","173.194.0.0/16","209.85.128.0/17","64.233.160.0/19",
        "66.102.0.0/20","72.14.192.0/18","203.208.32.0/19","220.181.0.0/16",
        "172.253.0.0/16","216.239.32.0/19","207.126.144.0/20","199.36.153.0/24",
        "35.190.0.0/17","35.184.0.0/13","130.211.0.0/16","146.148.0.0/17",
        "104.154.0.0/15","104.196.0.0/14","107.167.160.0/19","162.216.148.0/22",
        "192.178.0.0/15","216.58.192.0/19","74.125.0.0/16","173.194.0.0/16"
    };
    static volatile java.util.List<String> blockedPrefixes = null;

    void loadBlocked() {
        if (blockedPrefixes != null) return;
        java.util.List<String> list = new java.util.ArrayList<>();
        try {
            okhttp3.OkHttpClient client = new okhttp3.OkHttpClient.Builder()
                .connectTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(10, java.util.concurrent.TimeUnit.SECONDS).build();
            for (String url : new String[]{
                "https://antifilter.download/list/ipsum.lst",
                "https://community.antifilter.download/list/community.lst"}) {
                try (okhttp3.Response r = client.newCall(
                        new okhttp3.Request.Builder().url(url).build()).execute()) {
                    String body = r.body().string();
                    for (String line : body.split("\n")) {
                        line = line.trim();
                        if (line.matches("\\d+\\.\\d+\\.\\d+\\.\\d+/\\d+")) list.add(line);
                    }
                } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {}
        // aggregate to /16: Android VPN parcel limit ~1MB, 13k routes overflow it
        java.util.Set<String> agg = new java.util.HashSet<>();
        for (String r : list) {
            String[] parts = r.split("[./]");
            agg.add(parts[0] + "." + parts[1] + ".0.0/16");
        }
        blockedPrefixes = new java.util.ArrayList<>(agg);
    }

    void connect(int gen) {
        try {
            SharedPreferences prefs = getSharedPreferences("warp", MODE_PRIVATE);
            if (!prefs.contains("privateKey")) register(prefs);
            // measure all endpoints, pick fastest handshake
            String bestEp = null; long bestMs = Long.MAX_VALUE;
            java.util.List<String> savedBlocked = blockedPrefixes;
            blockedPrefixes = null;
            for (String ep : ENDPOINTS) {
                if (gen != generation || !running) return;
                Config cfg = buildConfig(prefs, ep);
                backend.setState(tunnel, Tunnel.State.DOWN, null);
                long t0 = System.currentTimeMillis();
                backend.setState(tunnel, Tunnel.State.UP, cfg);
                running = true;
                for (int i = 0; i < 6; i++) {
                    Thread.sleep(500);
                    if (backend.getStatistics(tunnel).totalRx() > 0) {
                        long ms = System.currentTimeMillis() - t0;
                        if (ms < bestMs) { bestMs = ms; bestEp = ep; }
                        break;
                    }
                }
                runOnUiThread(() -> status.setText(lastState));
            }
            blockedPrefixes = savedBlocked;
            if (bestEp != null) {
                Config cfg = buildConfig(prefs, bestEp);
                backend.setState(tunnel, Tunnel.State.DOWN, null);
                backend.setState(tunnel, Tunnel.State.UP, cfg);
                for (int i = 0; i < 10; i++) {
                    Thread.sleep(500);
                    if (backend.getStatistics(tunnel).totalRx() > 0) break;
                }
                lastState = "Zello, WhatsApp, Telegram, Facebook, YouTube, Instagram. Теперь шахтёры и никто кроме тебя их не видит 🤫";
                runOnUiThread(() -> { status.setText(lastState); if (anim != null) anim.setMode(2); });
                watch(prefs);
                return;
            }
            // all endpoints failed: regenerate config and keep trying silently
            lastState = "Копаю туннель, когда докопаю — сообщу"; runOnUiThread(() -> status.setText(lastState));
            try {
                prefs.edit().clear().apply();
                register(prefs);
            } catch (Exception ignored) { Thread.sleep(5000); }
            endpointIdx = 0;
            if (gen == generation && running) connect(gen);
        } catch (Exception e) {
            if (gen != generation || !running) return;
            lastState = "Ошибка: " + e.getClass().getSimpleName() + " " + e.getMessage();
            getSharedPreferences("warp", MODE_PRIVATE).edit()
                .putString("lastError", lastState).apply();
            runOnUiThread(() -> status.setText(lastState));
            try { Thread.sleep(5000); } catch (InterruptedException ignored) {}
            if (gen == generation && running) connect(gen);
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
                        if (running) connect(generation);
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

    static okhttp3.Dns dohDns() {
        return hostname -> {
            try { return okhttp3.Dns.SYSTEM.lookup(hostname); }
            catch (Exception e) {
              try {
                // manual DNS query to 1.1.1.1
                java.io.ByteArrayOutputStream q = new java.io.ByteArrayOutputStream();
                q.write(new byte[]{0x12,0x34,0x01,0x00,0x00,0x01,0x00,0x00,0x00,0x00,0x00,0x00});
                for (String part : hostname.split("\\.")) { q.write(part.length()); q.write(part.getBytes("UTF-8")); }
                q.write(0); q.write(new byte[]{0x00,0x01,0x00,0x01});
                java.net.DatagramSocket sock = new java.net.DatagramSocket();
                sock.setSoTimeout(5000);
                byte[] qb = q.toByteArray();
                sock.send(new java.net.DatagramPacket(qb, qb.length,
                    java.net.InetAddress.getByName("1.1.1.1"), 53));
                byte[] buf = new byte[1024];
                java.net.DatagramPacket resp = new java.net.DatagramPacket(buf, buf.length);
                sock.receive(resp); sock.close();
                java.util.List<java.net.InetAddress> out = new java.util.ArrayList<>();
                int pos = 12;
                while (buf[pos] != 0) pos += buf[pos] + 1;
                pos += 5;
                int answers = ((buf[6] & 0xff) << 8) | (buf[7] & 0xff);
                for (int i = 0; i < answers; i++) {
                    if ((buf[pos] & 0xc0) == 0xc0) pos += 2;
                    else { while (buf[pos] != 0) pos += buf[pos] + 1; pos++; }
                    int type = ((buf[pos] & 0xff) << 8) | (buf[pos+1] & 0xff);
                    int rdlen = ((buf[pos+8] & 0xff) << 8) | (buf[pos+9] & 0xff);
                    pos += 10;
                    if (type == 1 && rdlen == 4)
                        out.add(java.net.InetAddress.getByAddress(
                            new byte[]{buf[pos],buf[pos+1],buf[pos+2],buf[pos+3]}));
                    pos += rdlen;
                }
                if (out.isEmpty()) throw new java.net.UnknownHostException(hostname);
                return out;
              } catch (java.net.UnknownHostException u) { throw u; }
              catch (Exception ex) { throw new java.net.UnknownHostException(hostname); }
            }
        };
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
        okhttp3.OkHttpClient client = new okhttp3.OkHttpClient.Builder().dns(dohDns()).build();
        okhttp3.Request req = new okhttp3.Request.Builder()
            .url("https://api.cloudflareclient.com/v0a5641/reg")
            .header("User-Agent", "okhttp/3.12.1")
            .header("CF-Client-Version", "a-6.33-3596")
            .post(okhttp3.RequestBody.create(body.toString(),
                okhttp3.MediaType.parse("application/json")))
            .build();
        String respText;
        try (okhttp3.Response r = client.newCall(req).execute()) {
            respText = r.body().string();
        }
        JSONObject resp = new JSONObject(respText);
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
