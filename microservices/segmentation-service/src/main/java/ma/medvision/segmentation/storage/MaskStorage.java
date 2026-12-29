package ma.medvision.segmentation.storage;

import io.minio.*;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.Duration;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.http.Method;
import org.springframework.stereotype.Component;

@Component
public class MaskStorage {
    private final MinioClient client; private final String bucket;
    @org.springframework.beans.factory.annotation.Autowired
    public MaskStorage(org.springframework.core.env.Environment env) {
        this(MinioClient.builder().endpoint(env.getProperty("minio.url", "http://localhost:9100"))
          .credentials(env.getRequiredProperty("minio.user"), env.getRequiredProperty("minio.password")).build(),
          env.getProperty("minio.bucket", "masks"));
    }
    /** Client MinIO fourni directement : utilisé par les tests unitaires (client simulé). */
    MaskStorage(MinioClient client, String bucket) {
        this.client=client; this.bucket=bucket;
    }
    public void put(String key,byte[] value) throws Exception {
        if(!client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
        client.putObject(PutObjectArgs.builder().bucket(bucket).object(key).stream(new ByteArrayInputStream(value),value.length,-1).contentType("image/png").build());
    }
    public byte[] get(String key) throws Exception { try(InputStream in=client.getObject(GetObjectArgs.builder().bucket(bucket).object(key).build())) { return in.readAllBytes(); } }
    public byte[] get(String bucketName,String key) throws Exception { try(InputStream in=client.getObject(GetObjectArgs.builder().bucket(bucketName).object(key).build())) { return in.readAllBytes(); } }
    public String presignedUrl(String key) throws Exception {
        return client.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder().method(Method.GET).bucket(bucket).object(key)
                .expiry((int)Duration.ofHours(24).toSeconds()).build());
    }
    public byte[] getReference(String reference) throws Exception {
        java.net.URI uri=java.net.URI.create(reference);
        String path=uri.getPath(); if(path==null) path=reference;
        path=path.startsWith("/")?path.substring(1):path;
        int slash=path.indexOf('/');
        if(slash<1||slash==path.length()-1) throw new IllegalArgumentException("Invalid MinIO object reference");
        return get(path.substring(0,slash),path.substring(slash+1));
    }
}
