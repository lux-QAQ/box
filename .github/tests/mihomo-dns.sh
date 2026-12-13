#!/usr/bin/env bash
# Run from the repo root with mksh, busybox, Mike Farah yq v4 and mihomo on PATH.
set -eu
root=$(mktemp -d)
trap 'rm -rf "$root"' EXIT
export root
mkdir -p "$root"/{bin,mihomo,scripts}
ln -s "$(command -v mihomo)" "$root/bin/mihomo"
cp box/scripts/box.dns "$root/scripts/"
sed "s|/data/adb/box|$root|g" box/scripts/box.tool > "$root/scripts/box.tool"
sed "s|/data/adb/box|$root|g" box/settings.ini > "$root/settings.ini"
cat >> "$root/settings.ini" <<'SETTINGS'

update_subscription=true
subscription_url_mihomo=("https://example.test/a" "https://example.test/b")
name_provide_mihomo_config=("a.yaml" "b.yaml")
mihomo_dns_provider=b.yaml
auto_modify_config=false
SETTINGS
# No network or Android paths. Capture the actual reload request.
cat > "$root/bin/curl" <<'CURL'
#!/usr/bin/env bash
set -eu
if [[ " $* " == *" PUT "* ]]; then
  printf '%s' "${!#}" > "$root/payload"
  exit 0
fi
if [[ "${!#}" == "https://example.test/$(cat "$root/selected")" ]]; then
  [[ " $* " == *" --proto =https "* && " $* " != *" --insecure "* ]] || exit 1
fi
while [ "$1" != "-o" ]; do shift; done
url=${!#}
cp "$root/${url##*/}" "$2" || exit 1
printf 200
CURL
echo b > "$root/selected"
chmod +x "$root/bin/curl"
export PATH="$root/bin:$PATH"
tool() { mksh "$root/scripts/box.tool" "$@"; }
cfg="$root/mihomo/config.yaml"
runtime="$root/mihomo/.box-dns.yaml"
cat > "$cfg" <<'YAML'
external-controller: 127.0.0.1:9090
dns:
  enable: true
  listen: 127.0.0.1:1053
  enhanced-mode: fake-ip
  nameserver: [192.0.2.1]
  nameserver-policy:
    "+.local.test": [192.0.2.2]
rules: ["MATCH,DIRECT"]
YAML
cp "$cfg" "$cfg.orig"
echo 'proxies: [{name: A, type: direct}]
dns: {nameserver: [192.0.2.3]}' > "$root/a"
cat > "$root/b" <<'YAML'
proxies: [{name: B, type: direct}]
dns:
  listen: 0.0.0.0:53
  enhanced-mode: redir-host
  ipv6: true
  nameserver: [192.0.2.4]
  proxy-server-nameserver: [192.0.2.5]
  nameserver-policy:
    "+.provider.test": 192.0.2.6
rules: ["MATCH,REJECT"]
YAML
tool subs
tool reload
check_path() { test "$(yq -r .path "$root/payload")" = "$1"; }
check_path "$runtime"
cmp "$cfg" "$cfg.orig"
yq -e '
  (.dns.nameserver | length == 1) and .dns.nameserver[0] == "192.0.2.4" and
  .dns.proxy-server-nameserver[0] == "192.0.2.5" and
  .dns.nameserver-policy."+.provider.test" == "192.0.2.6" and
  .dns.nameserver-policy."+.local.test"[0] == "192.0.2.2" and
  .dns.listen == "127.0.0.1:1053" and .dns.enhanced-mode == "fake-ip" and
  .dns.ipv6 == null and .rules[0] == "MATCH,DIRECT"
' "$runtime"
yq -e 'length == 1 and .proxies[0].name == "B"' "$root/mihomo/proxy_provider/b.yaml"

# A failed update must preserve both the selected DNS and its last node list.
cp "$root/b" "$root/good"
echo 'proxies: []' > "$root/b"
if tool subs; then exit 1; fi
tool reload
check_path "$runtime"
yq -e '.proxies[0].name == "B"' "$root/mihomo/proxy_provider/b.yaml"

# Changing the source, turning off this feature or using full renew must bypass old DNS.
cp "$root/settings.ini" "$root/settings.orig"
for setting in 'subscription_url_mihomo[1]="https://example.test/c"' 'mihomo_dns_provider=""' 'renew=true'; do
  cp "$root/settings.orig" "$root/settings.ini"
  echo "$setting" >> "$root/settings.ini"
  tool reload
  check_path "$cfg"
done
cp "$root/settings.orig" "$root/settings.ini"

# Missing/disabled DNS and raw subscriptions must clear DNS for this provider.
for data in 'proxies: [{name: B, type: direct}]' \
            $'proxies: [{name: B, type: direct}]\ndns: {enable: false, nameserver: [192.0.2.7]}' \
            'trojan://example@example.test:443' \
            "$(printf 'trojan://example@example.test:443' | base64)"; do
  cp "$root/good" "$root/b"
  tool subs
  printf '%s\n' "$data" > "$root/b"
  tool subs
  tool reload
  check_path "$cfg"
  test -z "$(find "$root/run/state" -name 'dns-*.json')"
done

# Invalid upstream rejected by the real core. Local config remains usable.
sed 's/192.0.2.4/invalid-scheme:\/\/192.0.2.4/' "$root/good" > "$root/b"
tool subs
tool reload
check_path "$cfg"
cmp "$cfg" "$cfg.orig"

# Reject missing, duplicate and insecure DNS sources.
for invalid in 'mihomo_dns_provider=missing.yaml' 'name_provide_mihomo_config=("b.yaml" "b.yaml")' 'subscription_url_mihomo[1]="http://example.test/b"'; do
  cp "$root/settings.orig" "$root/settings.ini"
  echo "$invalid" >> "$root/settings.ini"
  if tool subs; then exit 1; fi
done
cp "$root/settings.orig" "$root/settings.ini"
# A different explicitly selected subscription can supply DNS with auto_modify_config.
echo a > "$root/selected"
echo 'mihomo_dns_provider=a.yaml
auto_modify_config=true' >> "$root/settings.ini"
tool subs
tool reload
check_path "$runtime"
yq -e '.dns.nameserver[0] == "192.0.2.3" and .proxy-providers.a.type == "http"' "$runtime"
yq -e '.proxy-providers.a.health-check.timeout == 8000 and .proxy-providers.b.health-check.timeout == 1000' "$runtime"

# The subscription uses its own DNS listener to resolve exact server aliases.
# A repeated entry should only yield one policy. Ignore unrelated/wildcard hosts.
cp "$root/settings.orig" "$root/settings.ini"
echo b > "$root/selected"
cp "$cfg.orig" "$cfg"
yq -i '
  .hosts = {"local.test": "192.0.2.7"} |
  .dns.fake-ip-filter = ["+.local.test", "node.test"] |
  .dns.proxy-server-nameserver = ["192.0.2.8"] |
  .dns.proxy-server-nameserver-policy = {"other.test": ["192.0.2.9"]}
' "$cfg"
cp "$cfg" "$cfg.alias"
cat > "$root/b" <<'YAML'
proxies:
  - {name: B1, type: http, server: node.test, port: 443}
  - {name: B2, type: http, server: node.test, port: 8443}
  - {name: B3, type: http, server: second.test, port: 443}
dns:
  enable: true
  listen: 0.0.0.0:7874
  proxy-server-nameserver: [udp://127.0.0.1:7874]
  nameserver: [192.0.2.10, 192.0.2.11]
  fake-ip-filter: ["+.test"]
  use-hosts: true
hosts:
  node.test: a.edge.test
  second.test: b.edge.test
  local.test: unrelated.test
  "+.test": wildcard.test
  unrelated.test: ignored.test
YAML
tool subs
tool reload
check_path "$runtime"
cmp "$cfg" "$cfg.alias"
yq -e '
  (.hosts | length) == 3 and .hosts."node.test" == "a.edge.test" and
  .hosts."local.test" == "192.0.2.7" and .hosts."second.test" == "b.edge.test" and
  .dns.use-hosts == true and .dns.listen == "127.0.0.1:1053" and
  .dns.proxy-server-nameserver[0] == "192.0.2.8" and
  .dns.proxy-server-nameserver-policy."other.test"[0] == "192.0.2.9" and
  .dns.proxy-server-nameserver-policy."node.test"[0] == "udp://127.0.0.1:1053" and
  .dns.nameserver[0] == "192.0.2.1" and
  .dns.nameserver-policy."+.local.test"[0] == "192.0.2.2" and
  .dns.nameserver-policy."a.edge.test"[1] == "192.0.2.11" and
  .dns.nameserver-policy."b.edge.test"[0] == "192.0.2.10" and
  (.dns.fake-ip-filter | sort | join(",")) == "+.local.test,a.edge.test,b.edge.test,node.test,second.test"
' "$runtime"
# No subscription refresh is needed when the local listener changes.
yq -i '.dns.listen = "0.0.0.0:15353" | del(.dns.proxy-server-nameserver) | del(.dns.proxy-server-nameserver-policy)' "$cfg"
tool reload
check_path "$runtime"
yq -e '.dns.proxy-server-nameserver-policy."second.test"[0] == "udp://127.0.0.1:15353" and
       .dns.proxy-server-nameserver[0] == "192.0.2.1"' "$runtime"
# Do not force hosts or a port when the template cannot serve loopback queries.
yq -i '.dns.use-hosts = false' "$cfg"
tool reload
check_path "$cfg"
yq -i 'del(.dns.use-hosts) | del(.dns.listen)' "$cfg"
tool reload
check_path "$cfg"

# Only performance mode follows an alias subscription that explicitly disables IPv6.
cp "$cfg.alias" "$cfg"
yq -i '
  .ipv6 = true |
  .find-process-mode = "always" |
  .tun = {"enable":true, "stack":"gvisor", "device":"meta", "auto-route":true} |
  .proxy-groups = [{"name":"manual","type":"select","use":["b"]}] |
  .proxy-providers = {
    "a":{"type":"file","path":"./proxy_provider/a.yaml"},
    "b":{"type":"file","path":"./proxy_provider/b.yaml","health-check":{"enable":true,"interval":300,"url":"https://cp.cloudflare.com"}}
  }
' "$cfg"
yq -i '.ipv6 = false' "$root/b"
cp "$cfg" "$cfg.perf"
tool subs
tool reload
check_path "$runtime"
yq -e '
  .ipv6 == true and .proxy-providers.a.override == null and
  .proxy-providers.b.override == null and
  .proxy-providers.b.health-check.interval == 300 and
  .find-process-mode == "always" and .tun.stack == "gvisor"
' "$runtime"

echo 'performance_mode=true' >> "$root/settings.ini"
tool reload
check_path "$runtime"
cmp "$cfg" "$cfg.perf"
yq -e '
  .tun.stack == "mixed" and .tun.auto-route == true and
  .find-process-mode == "strict" and .proxy-providers.b.health-check.enable == false and
  .proxy-providers.a.override == null and .proxy-providers.b.override.ip-version == "ipv4" and .hosts."node.test" == "a.edge.test"
' "$runtime"

# Match the download format used by box.tool without replacing a custom UA.
yq -i '.proxy-providers.b.type = "http" | .proxy-providers.b.url = "https://example.test/b"' "$cfg"
tool reload
check_path "$runtime"
yq -e '.proxy-providers.b.header.User-Agent[0] == "ClashMeta" and .proxy-providers.a.header == null' "$runtime"
yq -i '.global-ua = "custom"' "$cfg"
tool reload
yq -e '.proxy-providers.b.header == null' "$runtime"
yq -i 'del(.global-ua) | .proxy-providers.b.header = {"user-agent": ["custom"]}' "$cfg"
tool reload
yq -e '.proxy-providers.b.header.user-agent[0] == "custom" and (.proxy-providers.b.header | length) == 1' "$runtime"
cp "$cfg.perf" "$cfg"

# Existing installations can compare stacks without changing the other optimizations.
# Only the exact legacy rule is eligible for domain-first matching.
echo 'mihomo_mixed_stack=false' >> "$root/settings.ini"
yq -i '
  .rule-providers = {
    "cn_domain":{"type":"inline","behavior":"domain","payload":["+.cn"]},
    "private_domain":{"type":"inline","behavior":"domain","payload":["+.test"]},
    "cn_ip":{"type":"inline","behavior":"ipcidr","payload":["192.0.2.0/24"]},
    "private_ip":{"type":"inline","behavior":"ipcidr","payload":["10.0.0.0/8"]}
  } |
  .proxy-groups += [{"name":"国内直连","type":"select","proxies":["DIRECT"]}] |
  .rules = ["DOMAIN,example.test,manual",
    "OR,((RULE-SET,cn_ip),(RULE-SET,cn_domain),(RULE-SET,private_ip),(RULE-SET,private_domain)),国内直连",
    "OR,((RULE-SET,cn_ip),(RULE-SET,cn_domain),(RULE-SET,private_ip),(RULE-SET,private_domain)),manual",
    "MATCH,DIRECT"]
' "$cfg"
cp "$cfg" "$cfg.legacy"
tool reload
check_path "$runtime"
cmp "$cfg" "$cfg.legacy"
yq -e '
  .tun.stack == "gvisor" and .find-process-mode == "strict" and
  .proxy-providers.b.override.ip-version == "ipv4" and
  .rules[0] == "DOMAIN,example.test,manual" and
  .rules[1] == "OR,((RULE-SET,cn_domain),(RULE-SET,private_domain),(RULE-SET,cn_ip),(RULE-SET,private_ip)),国内直连" and
  .rules[2] == "OR,((RULE-SET,cn_ip),(RULE-SET,cn_domain),(RULE-SET,private_ip),(RULE-SET,private_domain)),manual" and
  .rules[3] == "MATCH,DIRECT" and (.rules | length) == 4
' "$runtime"
echo 'performance_mode=false' >> "$root/settings.ini"
tool reload
check_path "$runtime"
diff <(yq '.rules' "$cfg") <(yq '.rules' "$runtime")
echo 'performance_mode=true
mihomo_mixed_stack=true' >> "$root/settings.ini"
cp "$cfg.perf" "$cfg"

# Simulate a core rejecting mixed, then require a real validation of the DNS-only fallback.
cat > "$root/bin/validate" <<'VALIDATE'
#!/usr/bin/env bash
if yq -e '.tun.stack == "mixed"' "${!#}" >/dev/null; then
  touch "$root/mixed-rejected"
  exit 1
fi
exec "$root/bin/mihomo" "$@"
VALIDATE
chmod +x "$root/bin/validate"
echo 'bin_path="$root/bin/validate"' >> "$root/settings.ini"
tool reload
test -f "$root/mixed-rejected"
check_path "$runtime"
yq -e '.tun.stack == "gvisor" and .hosts."node.test" == "a.edge.test"' "$runtime"
echo 'bin_path="$root/bin/mihomo"' >> "$root/settings.ini"

# Refreshing with IPv6 support removes the override.
yq -i '.ipv6 = true' "$root/b"
tool subs
tool reload
check_path "$runtime"
yq -e '.tun.stack == "mixed" and .proxy-providers.b.override == null' "$runtime"
yq -i '.ipv6 = false' "$root/b"
tool subs

# Automatic groups must keep their probes.
yq -i '.proxy-groups[0].type = "url-test" | .proxy-groups[0].url = "https://example.test/"' "$cfg"
tool reload
check_path "$runtime"
yq -e '.proxy-providers.b.health-check.enable == true' "$runtime"
cp "$cfg.perf" "$cfg"

# Hand-set address family, intervals and CNIP routing take priority.
yq -i '.proxy-providers.b.override.ip-version = "dual" |
       .proxy-providers.b.health-check.interval = 120 |
       .find-process-mode = "off"' "$cfg"
echo 'bypass_cn_ip=true' >> "$root/settings.ini"
tool reload
check_path "$runtime"
yq -e '
  .tun.stack == "gvisor" and .find-process-mode == "off" and
  .proxy-providers.b.override.ip-version == "dual" and
  .proxy-providers.b.health-check.interval == 120
' "$runtime"

# Performance mode must also work without an active DNS cache. Opting out
# restores the original file, and other network modes keep their own settings.
cp "$cfg.perf" "$cfg"
echo 'bypass_cn_ip=false
mihomo_dns_provider=""' >> "$root/settings.ini"
tool reload
perf="$root/mihomo/.box-performance.yaml"
check_path "$perf"
yq -e '.tun.stack == "mixed" and .hosts."node.test" == null and
  .proxy-providers.b.override == null and .find-process-mode == "strict"' "$perf"
# TProxy gets shared optimizations, never TUN stack changes, even if a
# manually managed template still contains an enabled TUN.
echo 'network_mode=tproxy' >> "$root/settings.ini"
tool reload
check_path "$perf"
yq -e '.tun.stack == "gvisor" and .find-process-mode == "strict" and
  .proxy-providers.b.health-check.enable == false' "$perf"
echo 'mihomo_dns_provider=b.yaml' >> "$root/settings.ini"
tool reload
check_path "$runtime"
yq -e '.tun.stack == "gvisor" and .hosts."node.test" == "a.edge.test" and
  .proxy-providers.b.override.ip-version == "ipv4"' "$runtime"
echo 'mihomo_dns_provider=""
network_mode=redirect' >> "$root/settings.ini"
tool reload
check_path "$cfg"
echo 'network_mode=tun
performance_mode=false' >> "$root/settings.ini"
tool reload
check_path "$cfg"
cmp "$cfg" "$cfg.perf"

echo "Mihomo subscription DNS tests passed"
