package dev.iris.box;

import android.content.res.AssetManager;
import java.io.*;
import java.math.BigInteger;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/** Standalone executables for su, never JNI libraries. Called only on the command worker. */
final class RuntimeAssets {
  private static final String PREFIX = "runtime/arm64-v8a/";

  static File prepare(AssetManager assets, File home, boolean needCore) throws IOException {
    Path dir = home.toPath().resolve("bin");
    try {
      Files.createDirectories(dir);
      File ctl = install(assets, dir, "irisctl", BuildConfig.IRISCTL_SHA256);
      if (needCore) install(assets, dir, "mihomo", BuildConfig.MIHOMO_SHA256);
      return ctl;
    } catch (IOException e) {
      throw new IOException("运行组件准备失败，请检查可用空间和安装包完整性", e);
    }
  }

  private static File install(AssetManager assets, Path dir, String name, String hash)
      throws IOException {
    Path target = dir.resolve(name);
    if (Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
      try (InputStream in = Files.newInputStream(target)) {
        if (hash.equals(digest(in, null))) {
          executable(target);
          return target.toFile();
        }
      }
    }
    Path temp = Files.createTempFile(dir, name, ".tmp");
    try {
      try (InputStream in = assets.open(PREFIX + name, AssetManager.ACCESS_STREAMING);
          FileOutputStream out = new FileOutputStream(temp.toFile())) {
        if (!hash.equals(digest(in, out))) throw new IOException("Invalid " + name);
        out.getFD().sync();
      }
      executable(temp);
      Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      return target.toFile();
    } finally {
      Files.deleteIfExists(temp);
    }
  }

  private static void executable(Path path) throws IOException {
    Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("r-x------"));
  }

  private static String digest(InputStream in, OutputStream copy) throws IOException {
    MessageDigest md;
    try {
      md = MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException e) {
      throw new AssertionError(e);
    }
    byte[] buffer = new byte[65536];
    int n;
    while ((n = in.read(buffer)) != -1) {
      md.update(buffer, 0, n);
      if (copy != null) copy.write(buffer, 0, n);
    }
    return String.format(Locale.ROOT, "%064x", new BigInteger(1, md.digest()));
  }
}
