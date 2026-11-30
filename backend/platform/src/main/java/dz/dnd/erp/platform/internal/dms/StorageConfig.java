package dz.dnd.erp.platform.internal.dms;

import io.minio.MinioClient;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class StorageConfig {

  @Bean
  BlobStorage blobStorage(@Value("${erp.storage.type:filesystem}") String type,
      @Value("${erp.storage.root:${java.io.tmpdir}/dd-erp-storage}") String root,
      @Value("${erp.storage.s3.endpoint:http://localhost:9000}") String endpoint,
      @Value("${erp.storage.s3.access-key:}") String accessKey,
      @Value("${erp.storage.s3.secret-key:}") String secretKey,
      @Value("${erp.storage.s3.bucket:dd-erp-documents}") String bucket,
      @Value("${erp.storage.s3.sse:false}") boolean sse) {
    if ("s3".equalsIgnoreCase(type)) {
      return new S3BlobStorage(MinioClient.builder().endpoint(endpoint).credentials(accessKey, secretKey).build(),
          bucket, sse);
    }
    return new FileSystemBlobStorage(Path.of(root).toAbsolutePath().normalize());
  }
}
