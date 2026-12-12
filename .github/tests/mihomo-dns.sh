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
echo "Mihomo subscription DNS tests passed"
