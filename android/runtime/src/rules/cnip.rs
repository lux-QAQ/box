use super::*;
use std::io::{BufRead, BufReader};

struct EbpfConfigFile {
    path: PathBuf,
    fingerprint: String,
}

fn read_cnip_entries(source: &PathBuf, family: &str) -> Result<Vec<String>> {
    let file = fs::File::open(source)
        .map_err(|err| format!("open CNIP file {} failed: {err}", source.display()))?;
    let mut entries = Vec::new();
    for (index, line) in BufReader::new(file).lines().enumerate() {
        let line = line.map_err(|err| format!("read CNIP line failed: {err}"))?;
        let value = line.split('#').next().unwrap_or_default().trim();
        if value.is_empty() {
            continue;
        }
        let value = normalize_cnip_entry(value, family).ok_or_else(|| {
            format!(
                "invalid {family} CNIP entry at {}:{}: {value}",
                source.display(),
                index + 1
            )
        })?;
        entries.push(value);
    }
    entries.sort();
    entries.dedup();
    Ok(entries)
}

fn normalize_cnip_entry(value: &str, family: &str) -> Option<String> {
    match family {
        "inet" => normalize_ipv4_cidr(value).or_else(|| {
            value
                .parse::<std::net::Ipv4Addr>()
                .ok()
                .map(|address| format!("{address}/32"))
        }),
        "inet6" => normalize_ipv6_cidr(value).or_else(|| {
            value
                .parse::<std::net::Ipv6Addr>()
                .ok()
                .map(|address| format!("{address}/128"))
        }),
        _ => None,
    }
}

fn ipset_restore_input(name: &str, temporary: &str, family: &str, entries: &[String]) -> String {
    let mut input = format!(
        "create {name} hash:net family {family} hashsize 8192 maxelem 65536 -exist\n\
         create {temporary} hash:net family {family} hashsize 8192 maxelem 65536 -exist\n\
         flush {temporary}\n"
    );
    for entry in entries {
        input.push_str(&format!("add {temporary} {entry}\n"));
    }
    input.push_str(&format!("swap {temporary} {name}\ndestroy {temporary}\n"));
    input
}

impl<'a> RuleManager<'a> {
    pub(super) fn ipset_enabled_for_family(&self, family: Family) -> bool {
        if !self.cnip_uses_ipset() {
            return false;
        }
        if !self.probe_capabilities().ipset {
            return false;
        }
        self.cnip_bypass_enabled_for_family(family)
    }

    pub(super) fn cnip_matcher_enabled_for_family(&self, family: Family) -> bool {
        if !self.cnip_bypass_enabled_for_family(family) {
            return false;
        }
        if self.cnip_uses_ipset() {
            return self.ipset_enabled_for_family(family);
        }
        if self.cnip_uses_ebpf() {
            return self.probe_capabilities().bpf_match;
        }
        false
    }

    pub(super) fn cnip_match_args(
        &self,
        family: Family,
        chain: &str,
        mut base: Vec<String>,
    ) -> Option<Vec<String>> {
        if !self.cnip_matcher_enabled_for_family(family) {
            return None;
        }
        if self.cnip_uses_ipset() {
            base.extend([
                "-m".into(),
                "set".into(),
                "--match-set".into(),
                cnip_set_name(family).into(),
                "dst".into(),
            ]);
            return Some(base);
        }
        if self.cnip_uses_ebpf() {
            base.extend([
                "-m".into(),
                "bpf".into(),
                "--object-pinned".into(),
                cnip_ebpf_pin_path(family, chain).into(),
            ]);
            return Some(base);
        }
        None
    }

    pub(super) fn cnip_force_match_args(
        &self,
        family: Family,
        mut base: Vec<String>,
    ) -> Option<Vec<String>> {
        if !self.cnip_matcher_enabled_for_family(family) || !self.cnip_uses_ebpf() {
            return None;
        }
        base.extend([
            "-m".into(),
            "bpf".into(),
            "--object-pinned".into(),
            cnip_force_ebpf_pin_path(family).into(),
        ]);
        Some(base)
    }

    pub(super) fn app_uid_match_args(&self, family: Family, mut base: Vec<String>) -> Vec<String> {
        base.extend([
            "-m".into(),
            "bpf".into(),
            "--object-pinned".into(),
            app_uid_ebpf_pin_path(family).into(),
        ]);
        base
    }

    pub(super) fn app_uid_ebpf_active(&self, family: Family, context: &RuleContext) -> bool {
        self.app_uid_ebpf_requested(context) && self.app_uid_ebpf_pin_loaded(family)
    }

    pub(super) fn app_uid_ebpf_pin_loaded(&self, family: Family) -> bool {
        self.runner.dry_run() || Path::new(app_uid_ebpf_pin_path(family)).exists()
    }

    pub(super) fn app_uid_ebpf_requested(&self, context: &RuleContext) -> bool {
        self.config.performance_mode
            && !context.selected_uids.is_empty()
            && matches!(
                self.config.proxy_mode.as_str(),
                "blacklist" | "black" | "whitelist" | "white"
            )
    }

    pub(super) fn cnip_ebpf_requested(&self) -> bool {
        self.config.bypass_cn_ip && self.cnip_uses_ebpf()
    }

    pub(super) fn cnip_bypass_enabled_for_family(&self, family: Family) -> bool {
        if !self.config.bypass_cn_ip {
            return false;
        }
        match family {
            Family::V4 => self.config.bypass_cn_ip_v4,
            Family::V6 => self.config.ipv6 && self.config.bypass_cn_ip_v6,
        }
    }

    pub(super) fn cnip_uses_ipset(&self) -> bool {
        self.config.cnip_mode == crate::config::CnipMode::Ipset
    }

    pub(super) fn cnip_uses_ebpf(&self) -> bool {
        self.config.cnip_mode == crate::config::CnipMode::Ebpf
    }

    pub(super) fn ipset_available(&self) -> bool {
        if self.runner.dry_run() {
            return true;
        }
        self.runner.run_ok("ipset", &["--version"])
    }

    pub(super) fn ipset_has_entries(&self, name: &str) -> bool {
        let output = self
            .runner
            .run("ipset", &["list", "-terse", name])
            .ok()
            .filter(|output| output.ok)
            .map(|output| output.stdout)
            .unwrap_or_default();
        output.lines().any(|line| {
            line.trim()
                .strip_prefix("Number of entries:")
                .and_then(|value| value.trim().parse::<usize>().ok())
                .map(|count| count > 0)
                .unwrap_or(false)
        })
    }

    pub(super) fn ipset_should_reload(&self, name: &str, source: &Path) -> bool {
        if !self.ipset_has_entries(name) {
            return true;
        }
        let Some(current) = ipset_source_stamp(source) else {
            return true;
        };
        let old = fs::read_to_string(self.ipset_stamp_path(name)).unwrap_or_default();
        old.trim() != current
    }

    pub(super) fn write_ipset_stamp(&self, name: &str, source: &Path) {
        let Some(stamp) = ipset_source_stamp(source) else {
            return;
        };
        let path = self.ipset_stamp_path(name);
        if let Some(parent) = path.parent() {
            let _ = fs::create_dir_all(parent);
        }
        let _ = fs::write(path, format!("{stamp}\n"));
    }

    pub(super) fn ipset_stamp_path(&self, name: &str) -> PathBuf {
        self.config
            .paths
            .state
            .join("ipset.stamp")
            .join(format!("{name}.stamp"))
    }
}

pub(super) fn ebpf_failure_reason(stderr: &str) -> Option<logger::EbpfFailureReason> {
    let text = stderr.to_ascii_lowercase();
    if text.contains("ebpf program load rejected")
        || text.contains("load bpf program failed")
        || text.contains("invalid argument")
    {
        return Some(logger::EbpfFailureReason::ProgramRejected);
    }
    if text.contains("permission denied") || text.contains("operation not permitted") {
        return Some(logger::EbpfFailureReason::PermissionDenied);
    }
    if text.contains("no such file") {
        return Some(logger::EbpfFailureReason::PinnedPathUnavailable);
    }
    None
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn normalizes_cnip_entries_to_the_expected_family() {
        assert_eq!(
            normalize_cnip_entry("1.1.1.9/24", "inet"),
            Some("1.1.1.0/24".to_string())
        );
        assert_eq!(
            normalize_cnip_entry("1.1.1.1", "inet"),
            Some("1.1.1.1/32".to_string())
        );
        assert_eq!(
            normalize_cnip_entry("2001:db8::1", "inet6"),
            Some("2001:db8::1/128".to_string())
        );
        assert_eq!(normalize_cnip_entry("1.1.1.1", "inet6"), None);
        assert_eq!(normalize_cnip_entry("1.1.1.1 -j ACCEPT", "inet"), None);
    }

    #[test]
    fn ipset_update_uses_a_temporary_set_and_swap() {
        let input = ipset_restore_input("cnip", "cnip_next", "inet", &["1.1.1.0/24".to_string()]);

        assert!(input.contains("flush cnip_next\n"));
        assert!(input.contains("add cnip_next 1.1.1.0/24\n"));
        assert!(input.contains("swap cnip_next cnip\n"));
        assert!(!input.contains("flush cnip\n"));
    }
}
