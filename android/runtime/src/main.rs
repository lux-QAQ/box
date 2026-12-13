// SPDX-License-Identifier: GPL-3.0-or-later
// A narrow process owner for Box Iris. Routing primitives are from boxproxy/boxproxy.
#![allow(dead_code)]
mod atomic_file;
mod config;
mod defaults;
mod exec;
mod logger;
mod platform;
mod rules;
use config::{BoxPaths, Config, ConfigOverrides, NetworkMode};
use exec::Runner;
use std::{
    env, fs,
    os::unix::process::CommandExt,
    path::Path,
    process::{Command, Stdio},
    thread,
    time::Duration,
};
type Result<T> = std::result::Result<T, String>;
mod core_config {
    use super::*;
    pub fn ensure_network_mode_supported(c: &Config) -> Result<()> {
        match c.network_mode {
            NetworkMode::Tun | NetworkMode::Tproxy => Ok(()),
            _ => Err("unsupported mode".into()),
        }
    }
}
fn main() {
    if let Err(e) = run() {
        eprintln!("{e}");
        std::process::exit(1);
    }
}
fn pid(c: &Config) -> Option<i32> {
    let id = fs::read_to_string(&c.box_pid)
        .ok()?
        .trim()
        .parse::<i32>()
        .ok()?;
    if id <= 1 {
        return None;
    }
    let path = format!("/proc/{id}/cmdline");
    let raw = fs::read(path).ok()?;
    let args: Vec<_> = raw.split(|b| *b == 0).collect();
    if args.len() < 5
        || args[0] != c.bin_path.as_os_str().as_encoded_bytes()
        || args[1] != b"-d"
        || args[2] != c.core_dir().as_os_str().as_encoded_bytes()
    {
        return None;
    }
    Some(id)
}
fn stop(c: &Config, r: &Runner) -> Result<()> {
    if !c.box_pid.is_file() {
        return Ok(());
    }
    let cleared = rules::clear(c, r);
    if let Some(id) = pid(c) {
        r.signal(id, libc::SIGTERM);
        for _ in 0..40 {
            if pid(c) != Some(id) {
                break;
            }
            thread::sleep(Duration::from_millis(50));
        }
        if pid(c) == Some(id) {
            return Err("core still running".into());
        }
    }
    cleared?;
    let _ = fs::remove_file(&c.box_pid);
    Ok(())
}
fn io(e: std::io::Error) -> String {
    e.to_string()
}
fn runtime(home: &str, mode: &str, bin: &Path) -> Result<Config> {
    let paths = BoxPaths::new(Some(home.to_owned()), None)?;
    let c = Config::load(
        paths,
        ConfigOverrides {
            bin_path: Some(bin.to_owned()),
            network_mode: Some(mode.to_string()),
            ..Default::default()
        },
    )?;
    core_config::ensure_network_mode_supported(&c)?;
    Ok(c)
}
fn run() -> Result<()> {
    let a: Vec<String> = env::args().collect();
    if a.len() != 5
        || !matches!(&*a[4], "fast" | "normal")
        || !matches!(&*a[1], "start" | "stop" | "restart")
    {
        return Err("usage: irisctl start|stop|restart HOME tproxy|tun fast|normal".into());
    }
    let dir = fs::canonicalize(&a[2]).map_err(io)?;
    if !dir.ends_with("dev.iris.box/files/iris") {
        return Err("invalid home".into());
    }
    let bin = env::current_exe()
        .map_err(io)?
        .with_file_name("libmihomo.so");
    let mut c = runtime(&a[2], &a[3], &bin)?;
    c.performance_mode = a[4] == "fast";
    let r = Runner::new(false, false);
    fs::create_dir_all(&c.paths.state).map_err(io)?;
    let lock = fs::File::create(c.paths.run.join("iris.lock")).map_err(io)?;
    platform::flock_exclusive(&lock, false).map_err(io)?;
    if a[1] == "stop" {
        return stop(&c, &r);
    }
    let mut check = Command::new(&bin);
    let args = [
        "-d".into(),
        c.core_dir().as_os_str().to_owned(),
        "-f".into(),
        c.source_config_path().as_os_str().to_owned(),
    ];
    if !check.arg("-t").args(&args).status().map_err(io)?.success() {
        return Err("invalid profile".into());
    }
    if a[1] == "restart" {
        stop(&c, &r)?;
    } else if pid(&c).is_some() {
        return Err("already running".into());
    }
    // Do not route through an unrelated local instance.
    for port in [19090u16, 17890, 1053, 9898] {
        if port == 9898 && c.network_mode == NetworkMode::Tun {
            continue;
        }
        std::net::TcpListener::bind(("127.0.0.1", port))
            .map_err(|_| format!("port in use: {port}"))?;
        if port != 19090 {
            std::net::UdpSocket::bind(("127.0.0.1", port))
                .map_err(|_| format!("UDP port in use: {port}"))?;
        }
    }
    if c.network_mode == NetworkMode::Tun && Path::new("/sys/class/net/iris0").exists() {
        return Err("TUN interface already exists".into());
    }
    let log = fs::File::create(&c.bin_log).map_err(io)?;
    let mut cmd = Command::new(bin);
    cmd.args(args)
        .gid(3005)
        .stdin(Stdio::null())
        .stdout(log.try_clone().map_err(io)?)
        .stderr(log);
    cmd.process_group(0);
    let mut child = cmd.spawn().map_err(io)?;
    if let Err(e) = fs::write(&c.box_pid, child.id().to_string()) {
        let _ = child.kill();
        return Err(io(e));
    }
    let ready = (0..60).any(|_| {
        if child.try_wait().ok().flatten().is_some() {
            return true;
        }
        if (c.network_mode != NetworkMode::Tun || Path::new("/sys/class/net/iris0").exists())
            && [19090u16, 17890, 1053, 9898].into_iter().all(|port| {
                (port == 9898 && c.network_mode == NetworkMode::Tun)
                    || std::net::TcpStream::connect(("127.0.0.1", port)).is_ok()
            })
        {
            return true;
        }
        thread::sleep(Duration::from_millis(100));
        false
    });
    if !ready || child.try_wait().map_err(io)?.is_some() {
        let _ = child.kill();
        let _ = fs::remove_file(&c.box_pid);
        return Err("core unavailable".into());
    }
    if let Err(e) = rules::apply(&c, &r) {
        let _ = stop(&c, &r);
        return Err(e);
    }
    Ok(())
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    #[ignore = "generated by tests/check.sh"]
    fn generated_yaml_matches_controller() {
        let dir = env::var("IRIS_TEST_DIR").unwrap();
        for mode in ["tun", "tproxy"] {
            let home = Path::new(&dir).join(mode);
            let c = runtime(home.to_str().unwrap(), mode, Path::new("/tmp/libmihomo.so")).unwrap();
            assert_eq!(c.source_config_path(), home.join("mihomo/config.yaml"));
            assert_eq!(c.tproxy_port, "9898");
            assert_eq!(c.mihomo_dns_port, "1053");
            assert_eq!(c.tun_device, "iris0");
            assert!(!c.clean_vendor_firewall);
            assert!(!c.bypass_cn_ip);
        }
    }
    #[test]
    fn modes_and_isolation() {
        for mode in ["tun", "tproxy"] {
            let c = runtime("/tmp/iris-test", mode, Path::new("/tmp/libmihomo.so")).unwrap();
            assert_eq!(c.network_mode.as_str(), mode);
            assert_eq!(c.tproxy_port, "9898");
            assert!(c.performance_mode);
            assert!(pid(&c).is_none());
        }
        assert!(runtime("/tmp/iris-test", "mixed", Path::new("none")).is_err());
    }
}
