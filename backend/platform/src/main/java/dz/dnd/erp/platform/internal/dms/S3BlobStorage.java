package dz.dnd.erp.platform.internal.dms;

import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.ServerSideEncryptionS3;
import java.io.ByteArrayInputStream;
import java.io.InputStream;

/** MinIO / S3 storage with server-side encryption. */
class S3BlobStorage implements BlobStorage {

  private final MinioClient client;
  private final String bucket;
  private final boolean encrypt;
  private volatile boolean bucketReady;

  S3BlobStorage(MinioClient client, String bucket, boolean encrypt) {
    this.client = client;
    this.bucket = bucket;
    this.encrypt = encrypt;
  }

  @Override
  public void put(String key, byte[] content, String contentType) {
    try {
      ensureBucket();
      PutObjectArgs.Builder args = PutObjectArgs.builder().bucket(bucket).object(key)
          .stream(new ByteArrayInputStream(content), content.length, -1).contentType(contentType);
      if (encrypt) {
        args.sse(new ServerSideEncryptionS3());
      }
      client.putObject(args.build());
    } catch (Exception e) {
      throw new IllegalStateException("Object storage write failed", e);
    }
  }

  @Override
  public byte[] get(String key) {
    try (InputStream in = client.getObject(GetObjectArgs.builder().bucket(bucket).object(key).build())) {
      return in.readAllBytes();
    } catch (Exception e) {
      throw new IllegalStateException("Object storage read failed", e);
    }
  }

  private void ensureBucket() throws Exception {
    if (!bucketReady) {
      if (!client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
        client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
      }
      bucketReady = true;
    }
  }
}
