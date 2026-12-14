package dev.iris.box;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.yaml.snakeyaml.*;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/** Convert data-only Clash subscriptions to an Iris-owned Mihomo runtime. */
final class Profiles {
  static final String GROUP = "节点选择";
  static final int LIMIT = 8 * 1024 * 1024;

  static Map<String, Object> map(Object... kv) {
    Map<String, Object> v = new LinkedHashMap<>();
    for (int i = 0; i < kv.length; i += 2) v.put((String) kv[i], kv[i + 1]);
    return v;
  }

  static Map<?, ?> obj(Object o) {
    return o instanceof Map ? (Map<?, ?>) o : Collections.emptyMap();
  }

  static List<?> arr(Object o) {
    return o instanceof List ? (List<?>) o : Collections.emptyList();
  }

  static final class Input {
    final List<Map<String, Object>> nodes = new ArrayList<>();
    final List<String> names = new ArrayList<>(), upstreams = new ArrayList<>();
    final Map<String, Object> aliases = map();
    boolean ipv4;
  }

  // Limit expanded aliases, reject cyclic collections and custom YAML types at the boundary.
  private static void dataOnly(Object value, int depth, int[] budget) throws IOException {
    if (depth > 30 || --budget[0] < 0) throw new IOException("节点数据嵌套过深或过大");
    if (value instanceof Map) {
      for (Map.Entry<?, ?> entry : obj(value).entrySet()) {
        if (!(entry.getKey() instanceof String)) throw new IOException("不支持的配置键");
        dataOnly(entry.getValue(), depth + 1, budget);
      }
    } else if (value instanceof List) {
      for (Object item : arr(value)) dataOnly(item, depth + 1, budget);
    } else if (value != null
        && !(value instanceof String || value instanceof Boolean || value instanceof Number))
      throw new IOException("节点字段必须使用普通 YAML 值");
  }

  static Input parse(byte[] src) throws IOException {
    if (src.length == 0 || src.length > LIMIT) throw new IOException("文件为空或超过 8 MB");
    LoaderOptions opt = new LoaderOptions();
    opt.setAllowDuplicateKeys(false);
    opt.setMaxAliasesForCollections(50);
    opt.setNestingDepthLimit(40);
    opt.setCodePointLimit(LIMIT);
    Map<?, ?> root;
    try {
      root =
          obj(
              new Yaml(
                      new SafeConstructor(opt),
                      new org.yaml.snakeyaml.representer.Representer(new DumperOptions()),
                      new DumperOptions(),
                      opt)
                  .load(new String(src, StandardCharsets.UTF_8)));
    } catch (RuntimeException e) {
      throw new IOException("无法解析 YAML，请使用 Clash Meta 格式");
    }
    int[] budget = {200000};
    Input o = new Input();
    o.ipv4 = Boolean.FALSE.equals(root.get("ipv6"));
    Map<?, ?> hosts = obj(root.get("hosts")), dns = obj(root.get("dns"));
    Set<String> seen =
        new HashSet<>(
            Arrays.asList(
                "GLOBAL", "COMPATIBLE", "DIRECT", "REJECT", "REJECT-DROP", "PASS", GROUP));
    for (Object item : arr(root.get("proxies"))) {
      Map<?, ?> n = obj(item);
      if (!(n.get("name") instanceof String)
          || !(n.get("server") instanceof String)
          || n.get("port") == null) continue;
      String server = (String) n.get("server"),
          name = (String) n.get("name"),
          type = String.valueOf(n.get("type"));
      if (name.trim().isEmpty()
          || name.length() > 256
          || server.length() > 255
          || name.contains("\n")
          || !Arrays.asList(
                  "anytls",
                  "ss",
                  "ssr",
                  "vmess",
                  "vless",
                  "trojan",
                  "hysteria",
                  "hysteria2",
                  "tuic",
                  "socks5",
                  "http",
                  "snell")
              .contains(type)
          || !seen.add(name)) continue;
      Map<String, Object> node = map();
      for (Map.Entry<?, ?> e : n.entrySet()) {
        if (!(e.getKey() instanceof String)) continue;
        String k = (String) e.getKey();
        if (!Arrays.asList(
                "dialer-proxy",
                "interface-name",
                "routing-mark",
                "private-key",
                "certificate",
                "ca",
                "ca-str",
                "ip-version",
                "plugin-path")
            .contains(k)) node.put(k, e.getValue());
      }
      if (n.get("ip-version") instanceof String) node.put("ip-version", n.get("ip-version"));
      dataOnly(node, 0, budget);
      o.nodes.add(node);
      o.names.add(name);
      Object alias = hosts.get(server);
      if (alias instanceof String
          && server.matches("[a-zA-Z0-9._-]+")
          && ((String) alias).matches("[a-zA-Z0-9._-]+")) o.aliases.put(server, alias);
      if (o.nodes.size() > 4096) throw new IOException("订阅超过 4096 个节点");
    }
    if (o.nodes.isEmpty()) throw new IOException("未找到内联节点，请导入带 proxies 的 Clash Meta 订阅");
    for (Object endpoint : arr(dns.get("nameserver")))
      if (endpoint instanceof String
          && ((String) endpoint).startsWith("https://")
          && o.upstreams.size() < 8) {
        try {
          java.net.URI uri = java.net.URI.create((String) endpoint);
          if (uri.getHost() != null && uri.getUserInfo() == null && uri.getFragment() == null)
            o.upstreams.add((String) endpoint);
        } catch (IllegalArgumentException ignored) {
        }
      }
    return o;
  }

  static String choice(Map<String, ?> options, String key, String fallback, String... allowed) {
    Object value = options.get("core." + key);
    return value instanceof String && Arrays.asList(allowed).contains(value)
        ? (String) value
        : fallback;
  }

  static String generate(
      Input in, String mode, String secret, boolean fast, boolean tcp, String selected) {
    return generate(in, mode, secret, fast, tcp, selected, Collections.emptyMap());
  }

  static String generate(
      Input in,
      String mode,
      String secret,
      boolean fast,
      boolean tcp,
      String selected,
      Map<String, ?> options) {
    boolean tun = mode.equals("tun");
    String stack = choice(options, "stack", fast ? "mixed" : "gvisor", "mixed", "gvisor", "system");
    int mtu = Integer.parseInt(choice(options, "mtu", "9000", "1280", "1400", "1500", "9000"));
    String log = choice(options, "log", "warning", "error", "warning", "info", "silent");
    List<String> names = new ArrayList<>(in.names);
    if (names.remove(selected)) names.add(0, selected);
    List<Object> nodes = new ArrayList<>();
    for (Map<String, Object> n : in.nodes) {
      Map<String, Object> node = new LinkedHashMap<>(n);
      if (in.ipv4 && fast) node.putIfAbsent("ip-version", "ipv4");
      nodes.add(node);
    }
    List<String> dnsServers = Arrays.asList("223.5.5.5", "119.29.29.29");
    Map<String, Object> dns =
        map(
            "enable",
            true,
            "listen",
            "127.0.0.1:1053",
            "ipv6",
            !in.ipv4,
            "use-hosts",
            true,
            "enhanced-mode",
            "fake-ip",
            "fake-ip-range",
            "198.18.0.1/16",
            "default-nameserver",
            dnsServers,
            "nameserver",
            dnsServers,
            "proxy-server-nameserver",
            dnsServers);
    List<String> filter = new ArrayList<>(Arrays.asList("*.lan", "*.local", "localhost"));
    if (!in.aliases.isEmpty()) {
      Map<String, Object> proxyPolicy = map(), policy = map();
      for (Map.Entry<String, Object> e : in.aliases.entrySet()) {
        String a = (String) e.getValue();
        filter.add(e.getKey());
        filter.add(a);
        if (in.upstreams.isEmpty()) continue;
        proxyPolicy.put(e.getKey(), Collections.singletonList("udp://127.0.0.1:1053"));
        policy.put(a, in.upstreams);
      }
      dns.put("nameserver-policy", policy);
      dns.put("proxy-server-nameserver-policy", proxyPolicy);
    }
    dns.put("fake-ip-filter", filter);
    List<String> rules =
        new ArrayList<>(
            Arrays.asList(
                "DOMAIN-SUFFIX,lan,DIRECT",
                "DOMAIN-SUFFIX,local,DIRECT",
                "IP-CIDR,127.0.0.0/8,DIRECT,no-resolve",
                "IP-CIDR,10.0.0.0/8,DIRECT,no-resolve",
                "IP-CIDR,172.16.0.0/12,DIRECT,no-resolve",
                "IP-CIDR,192.168.0.0/16,DIRECT,no-resolve",
                "IP-CIDR6,::1/128,DIRECT,no-resolve",
                "IP-CIDR6,fc00::/7,DIRECT,no-resolve"));
    if (tcp) rules.add("AND,((NETWORK,UDP),(DST-PORT,443)),REJECT");
    rules.add("MATCH," + GROUP);
    Map<String, Object> config =
        map(
            "mode",
            "rule",
            "mixed-port",
            17890,
            "allow-lan",
            false,
            "external-controller",
            "127.0.0.1:19090",
            "secret",
            secret,
            "ipv6",
            !in.ipv4,
            "log-level",
            log,
            "tcp-concurrent",
            !"off".equals(options.get("core.concurrent")),
            "unified-delay",
            "on".equals(options.get("core.delay")),
            "find-process-mode",
            "strict",
            "profile",
            map("store-selected", false, "store-fake-ip", true),
            "tun",
            map(
                "enable",
                tun,
                "device",
                "iris0",
                "mtu",
                mtu,
                "stack",
                stack,
                "auto-route",
                true,
                "auto-detect-interface",
                true,
                "dns-hijack",
                Arrays.asList("any:53", "tcp://any:53")),
            "dns",
            dns,
            "hosts",
            in.aliases,
            "proxies",
            nodes,
            "proxy-groups",
            Collections.singletonList(map("name", GROUP, "type", "select", "proxies", names)),
            "rules",
            rules);
    if (!tun) config.put("tproxy-port", 9898);
    DumperOptions opts = new DumperOptions();
    opts.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
    opts.setSplitLines(false);
    return new Yaml(opts).dump(config);
  }
}
