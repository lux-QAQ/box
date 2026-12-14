package dev.iris.box;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;

public class ProfilesTest {
  public static void main(String[] args) throws Exception {
    Profiles.Input in = Profiles.parse(Files.readAllBytes(Paths.get(args[0])));
    System.out.println(
        "nodes "
            + in.nodes.size()
            + " aliases "
            + in.aliases.size()
            + " dns "
            + in.upstreams.size());
    for (String mode : new String[] {"tproxy", "tun"}) {
      String text =
          Profiles.generate(
              in,
              mode,
              "fixture-only",
              true,
              true,
              in.names.stream()
                  .filter(n -> n.contains("台湾 09"))
                  .findFirst()
                  .orElse(in.names.get(in.names.size() - 1)));
      if (!text.contains("127.0.0.1:19090")
          || !text.contains("127.0.0.1:1053")
          || !text.contains("MATCH,节点选择")) throw new AssertionError();
      if (text.contains("0.0.0.0:8888")
          || text.contains("routing-mark:")
          || text.contains("allow-lan: true")) throw new AssertionError();
      if (text.contains("tproxy-port:") != mode.equals("tproxy")) throw new AssertionError();
      if (!in.aliases.isEmpty()
          && !in.upstreams.isEmpty()
          && (!text.contains("proxy-server-nameserver-policy:")
              || !text.contains("udp://127.0.0.1:1053"))) throw new AssertionError();
      String normal = Profiles.generate(in, mode, "fixture-only", false, false, "");
      if (!normal.contains("stack: gvisor") || normal.contains("DST-PORT,443"))
        throw new AssertionError();
      String tuned =
          Profiles.generate(
              in,
              mode,
              "fixture-only",
              true,
              false,
              "",
              java.util.Map.of(
                  "core.stack",
                  "system",
                  "core.mtu",
                  "1400",
                  "core.log",
                  "info",
                  "core.delay",
                  "on",
                  "core.concurrent",
                  "off"));
      for (String option :
          new String[] {
            "stack: system",
            "mtu: 1400",
            "log-level: info",
            "unified-delay: true",
            "tcp-concurrent: false"
          }) if (!tuned.contains(option)) throw new AssertionError(option);
      Files.writeString(Paths.get(args[1], mode + "-custom.yaml"), tuned);
      Files.write(Paths.get(args[1], mode + ".yaml"), text.getBytes(StandardCharsets.UTF_8));
    }
    for (String bad :
        new String[] {
          "!!java.net.URL ['file:/invalid']",
          "proxies: []",
          "foo",
          "proxies: [{name: nested}]",
          "proxies: [{name: a, type: socks5, server: x, port: 123, port: 456}]",
          "proxies: [ &n {name: a, type: socks5, server: x, port: 123, value: *n} ]"
        }) {
      try {
        Profiles.parse(bad.getBytes(StandardCharsets.UTF_8));
        throw new AssertionError();
      } catch (java.io.IOException ok) {
      }
    }
  }
}
