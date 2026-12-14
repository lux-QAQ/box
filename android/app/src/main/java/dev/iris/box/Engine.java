package dev.iris.box;

import android.content.*;
import android.net.Uri;
import android.os.SystemClock;
import android.util.AtomicFile;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.json.*;

/** All methods doing I/O run off the UI thread. The root CLI accepts fixed verbs only. */
final class Engine {
  final Context app;
  final File home, store, manifest;
  final SharedPreferences prefs;
  static final String LOW = "fast", TCP = "tcp";

  Engine(Context context) {
    app = context.getApplicationContext();
    home = new File(app.getFilesDir(), "iris");
    store = new File(home, "profiles");
    manifest = new File(home, "mihomo/config.yaml");
    prefs = app.getSharedPreferences("iris", 0);
    if (!prefs.contains("token"))
      prefs.edit().putString("token", UUID.randomUUID().toString()).apply();
  }

  static final class Profile {
    String core = "Mihomo", mode = "tproxy", name = "", id = "";
    int size, aliases;
    boolean initialized, pid, low, tcp;
  }

  File subscription(String id) throws IOException {
    if (!id.matches("[0-9a-f-]{36}")) throw new IOException("请先添加订阅");
    return new File(store, id + ".yaml");
  }

  Profile profile() {
    Profile p = new Profile();
    p.id = prefs.getString("active", "");
    p.pid = new File(home, "run/box.pid").length() > 0;
    p.mode = prefs.getString("mode", "tproxy");
    p.low = prefs.getBoolean(LOW, true);
    p.tcp = prefs.getBoolean(TCP, false);
    p.name = prefs.getString(p.id + ".name", "");
    p.size = prefs.getInt(p.id + ".size", 0);
    p.aliases = prefs.getInt(p.id + ".aliases", 0);
    try {
      p.initialized = subscription(p.id).isFile();
    } catch (IOException ignored) {
    }
    return p;
  }

  List<String> ids() {
    List<String> l = new ArrayList<>(prefs.getStringSet("ids", Collections.emptySet()));
    Collections.sort(l, Comparator.comparing(k -> prefs.getString(k + ".name", "")));
    return l;
  }

  synchronized String importData(String id, String name, String link, byte[] data)
      throws Exception {
    if (profile().pid) throw new IOException("请先停止服务再修改订阅");
    if (id.isEmpty()) id = UUID.randomUUID().toString();
    Profiles.Input content = Profiles.parse(data);
    write(subscription(id), data);
    Set<String> ids = new HashSet<>(ids());
    ids.add(id);
    String previous = prefs.getString(id + ".node", "");
    String selected = content.names.contains(previous) ? previous : content.names.get(0);
    prefs
        .edit()
        .putStringSet("ids", ids)
        .putString(id + ".name", name)
        .putString(id + ".url", link)
        .putString(id + ".node", selected)
        .putInt(id + ".size", content.names.size())
        .putInt(id + ".aliases", content.upstreams.isEmpty() ? 0 : content.aliases.size())
        .putString("active", id)
        .commit();
    return "已导入 " + content.names.size() + " 个节点";
  }

  synchronized void delete(String id) throws Exception {
    if (profile().pid) throw new IOException("请先停止服务");
    Files.deleteIfExists(subscription(id).toPath());
    Set<String> ids = new HashSet<>(ids());
    ids.remove(id);
    SharedPreferences.Editor edit = prefs.edit().putStringSet("ids", ids);
    for (String key : Arrays.asList("name", "size", "aliases", "node", "url"))
      edit.remove(id + "." + key);
    if (id.equals(prefs.getString("active", "")))
      edit.putString("active", ids.isEmpty() ? "" : ids.iterator().next());
    edit.commit();
    Files.deleteIfExists(manifest.toPath());
  }

  String download(String id, String name, String link) throws Exception {
    URL url;
    try {
      url = new URL(link);
    } catch (Exception e) {
      throw new IOException("链接格式不正确");
    }
    if (!"https".equals(url.getProtocol()) || url.getUserInfo() != null)
      throw new IOException("请使用 HTTPS 订阅");
    byte[] data;
    try {
      HttpURLConnection c = (HttpURLConnection) url.openConnection();
      c.setRequestProperty("User-Agent", "ClashMeta");
      c.setConnectTimeout(9000);
      c.setReadTimeout(16000);
      c.setUseCaches(false);
      c.setInstanceFollowRedirects(false);
      try {
        if (c.getResponseCode() != 200) throw new IOException();
        try (InputStream in = c.getInputStream()) {
          data = read(in, Profiles.LIMIT);
        }
      } finally {
        c.disconnect();
      }
    } catch (Exception e) {
      throw new IOException("获取失败，请检查链接和订阅有效期");
    }
    return importData(id, name, link, data);
  }

  synchronized String command(String verb) throws Exception {
    if (!Arrays.asList("start", "stop", "restart").contains(verb))
      throw new IllegalArgumentException();
    Profile p = profile();
    if (!verb.equals("stop")) {
      if (!p.initialized) throw new IOException("请先添加订阅");
      Profiles.Input in = Profiles.parse(Files.readAllBytes(subscription(p.id).toPath()));
      String yaml =
          Profiles.generate(
              in,
              p.mode,
              prefs.getString("token", ""),
              p.low,
              p.tcp,
              prefs.getString(p.id + ".node", ""),
              prefs.getAll());
      write(manifest, yaml.getBytes(StandardCharsets.UTF_8));
      if (!new File(home, "run/state").isDirectory() && !new File(home, "run/state").mkdirs())
        throw new IOException("无法创建运行目录");
    }
    if (!p.mode.equals("tproxy") && !p.mode.equals("tun")) throw new IOException("不支持此模式");
    File ctl = RuntimeAssets.prepare(app.getAssets(), home, !verb.equals("stop"));
    String exec =
        "'" + ctl + "' " + verb + " '" + home + "' " + p.mode + (p.low ? " fast" : " normal");
    Process process =
        new ProcessBuilder("su", "-c", exec)
            .redirectErrorStream(true)
            .redirectOutput(new File("/dev/null"))
            .start();
    if (!process.waitFor(60, TimeUnit.SECONDS)) {
      process.destroy();
      throw new IOException("操作超时，请检查服务状态");
    }
    if (process.exitValue() != 0) throw new IOException("操作失败，请检查 Root、系统转发能力和端口占用");
    if (!verb.equals("stop"))
      prefs.edit().putBoolean("applied.fast", p.low).putBoolean("applied.tcp", p.tcp).commit();
    return verb.equals("stop") ? "已停止服务" : "代理服务已启动";
  }

  private static void write(File f, byte[] content) throws IOException {
    if (!f.getParentFile().isDirectory() && !f.getParentFile().mkdirs())
      throw new IOException("文件夹无法写入");
    AtomicFile af = new AtomicFile(f);
    FileOutputStream out = af.startWrite();
    try {
      out.write(content);
      af.finishWrite(out);
    } catch (IOException e) {
      af.failWrite(out);
      throw e;
    }
  }

  static byte[] read(InputStream in, int max) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] b = new byte[8192];
    int n;
    while ((n = in.read(b)) != -1) {
      if (out.size() + n > max) throw new IOException("响应过大");
      out.write(b, 0, n);
    }
    return out.toByteArray();
  }

  static final class Endpoint {
    final int port;
    final String key;
    final boolean external;

    Endpoint(int port, String key, boolean external) {
      this.port = port;
      this.key = key;
      this.external = external;
    }
  }

  static boolean sameEndpoint(Endpoint a, Endpoint b) {
    return a != null
        && b != null
        && a.external == b.external
        && a.port == b.port
        && a.key.equals(b.key);
  }

  volatile Endpoint active;

  HttpURLConnection api(Endpoint target, String path, int timeout) throws IOException {
    if (target == null) throw new IOException("控制接口未连接");
    int port = target.port;
    HttpURLConnection c =
        (HttpURLConnection)
            new URL("http", "127.0.0.1", port, "/" + path).openConnection(Proxy.NO_PROXY);
    c.setConnectTimeout(1300);
    c.setReadTimeout(timeout);
    c.setUseCaches(false);
    c.setInstanceFollowRedirects(false);
    String key = target.key;
    if (!key.isEmpty()) c.setRequestProperty("Authorization", "Bearer " + key);
    return c;
  }

  JSONObject json(String path, String put) throws Exception {
    return json(active, path, put);
  }

  JSONObject json(Endpoint endpoint, String path, String put) throws Exception {
    HttpURLConnection c =
        api(endpoint, path, path.equals("version") ? 700 : path.contains("/delay?") ? 9500 : 3000);
    try {
      if (put != null) {
        c.setRequestMethod("PUT");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        try (OutputStream out = c.getOutputStream()) {
          out.write(put.getBytes(StandardCharsets.UTF_8));
        }
      }
      int code = c.getResponseCode();
      if (code == 401 || code == 403) throw new java.net.ProtocolException("请检查控制接口密钥");
      if (code == 504 && path.contains("/delay?")) throw new SocketTimeoutException();
      if (code < 200 || code >= 300) throw new IOException("控制接口返回 " + code);
      if (code == 204 || put != null) return new JSONObject();
      try (InputStream i = c.getInputStream()) {
        return new JSONObject(new String(read(i, 8388608), StandardCharsets.UTF_8));
      }
    } finally {
      c.disconnect();
    }
  }

  static class Groups {
    final List<String> keys = new ArrayList<>();
    final JSONObject data;

    Groups(JSONObject d) throws JSONException {
      data = d.getJSONObject("proxies");
      for (Iterator<String> it = data.keys(); it.hasNext(); ) {
        String k = it.next();
        JSONObject v = data.optJSONObject(k);
        if (v != null && v.optJSONArray("all") != null && !v.optBoolean("hidden")) keys.add(k);
      }
      Collections.sort(keys);
      if (keys.remove(Profiles.GROUP)) keys.add(0, Profiles.GROUP);
      if (keys.remove("GLOBAL")) keys.add("GLOBAL");
      if (keys.remove("国外代理")) keys.add(0, "国外代理");
    }

    JSONObject get(String name) {
      return data.optJSONObject(name);
    }
  }

  Groups offline(Profile p) throws Exception {
    Profiles.Input in = Profiles.parse(Files.readAllBytes(subscription(p.id).toPath()));
    JSONObject nodes = new JSONObject();
    for (Map<String, Object> item : in.nodes)
      nodes.put((String) item.get("name"), new JSONObject().put("type", item.get("type")));
    nodes.put(
        Profiles.GROUP,
        new JSONObject()
            .put("now", prefs.getString(p.id + ".node", ""))
            .put("type", "Selector")
            .put("all", new JSONArray(in.names)));
    return new Groups(new JSONObject().put("proxies", nodes));
  }

  Groups groups(Endpoint target) throws Exception {
    return new Groups(json(target, "proxies", null));
  }

  void select(String group, String name) throws Exception {
    Endpoint target = active;
    json(target, "proxies/" + Uri.encode(group), new JSONObject().put("name", name).toString());
    if (Profiles.GROUP.equals(group) && !target.external)
      prefs.edit().putString(profile().id + ".node", name).apply();
  }

  int delay(Endpoint endpoint, String name) throws Exception {
    return json(
            endpoint,
            "proxies/"
                + Uri.encode(name)
                + "/delay?timeout=8000&url="
                + Uri.encode("https://speed.cloudflare.com/__down?bytes=0"),
            null)
        .getInt("delay");
  }

  interface Listener {
    void next(long down, long up);
  }

  void monitor(Listener listener) throws Exception {
    HttpURLConnection c = api(active, "traffic", 4500);
    try (BufferedReader in =
        new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
      String line;
      while (!Thread.currentThread().isInterrupted() && (line = in.readLine()) != null) {
        JSONObject item = new JSONObject(line);
        listener.next(item.getLong("down"), item.getLong("up"));
      }
    } finally {
      c.disconnect();
    }
  }

  interface Progress {
    void sample(int index, int ms, String colo);
  }

  // Local HTTP/mixed inbound only. No fallback to a direct device connection.
  void probe(Progress progress) throws Exception {
    JSONObject cfg = json("configs", null);
    int port = cfg.optInt("mixed-port");
    if (port <= 0) port = cfg.optInt("port");
    if (port <= 0 || port > 65535) throw new IOException("需要启用本机 HTTP 或混合端口");
    Proxy via = new Proxy(Proxy.Type.HTTP, new InetSocketAddress("127.0.0.1", port));
    for (int i = 0; i <= 20 && !Thread.currentThread().isInterrupted(); i++) {
      URL url = new URL("https://speed.cloudflare.com/__down?bytes=0&r=" + System.nanoTime());
      HttpURLConnection c = (HttpURLConnection) url.openConnection(via);
      c.setConnectTimeout(6000);
      c.setReadTimeout(7000);
      c.setUseCaches(false);
      c.setInstanceFollowRedirects(false);
      long start = SystemClock.elapsedRealtimeNanos();
      if (c.getResponseCode() != 200) {
        c.disconnect();
        throw new IOException("测速请求失败，请检查当前代理");
      }
      try (InputStream in = c.getInputStream()) {
        if (in.read() != -1) throw new IOException("测速响应异常");
      }
      int elapsed = (int) ((SystemClock.elapsedRealtimeNanos() - start + 500000) / 1000000);
      String colo = c.getHeaderField("cf-meta-colo");
      if (colo == null || !colo.matches("[a-zA-Z]{3}")) {
        String ray = c.getHeaderField("cf-ray");
        colo = ray != null && ray.matches(".*-[A-Z]{3}") ? ray.substring(ray.length() - 3) : "";
      }
      progress.sample(i, elapsed, colo);
    }
  }
}
