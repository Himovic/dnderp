package dz.dnd.erp.platform.internal.dms;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Stores blobs under a root directory. */
class FileSystemBlobStorage implements BlobStorage {

  private final Path root;

  FileSystemBlobStorage(Path root) {
    this.root = root;
  }

  @Override
  public void put(String key, byte[] content, String contentType) {
    try {
      Path target = resolve(key);
      Files.createDirectories(target.getParent());
      Files.write(target, content);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Override
  public byte[] get(String key) {
    try {
      return Files.readAllBytes(resolve(key));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private Path resolve(String key) {
    Path target = root.resolve(key).normalize();
    if (!target.startsWith(root)) {
      throw new IllegalArgumentException("Invalid key");
    }
    return target;
  }
}
