package ma.medvision.segmentation.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.retry.annotation.Retry;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import java.io.IOException;
import java.util.Map;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.client5.http.entity.mime.MultipartEntityBuilder;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import jakarta.annotation.PreDestroy;

@Component
public class InferenceClient {
    private final CloseableHttpClient client=HttpClients.custom().setDefaultRequestConfig(RequestConfig.custom()
            .setConnectionRequestTimeout(org.apache.hc.core5.util.Timeout.ofSeconds(10))
            .setConnectTimeout(org.apache.hc.core5.util.Timeout.ofSeconds(10))
            .setResponseTimeout(org.apache.hc.core5.util.Timeout.ofSeconds(10)).build()).build();
    private final ObjectMapper mapper;
    private final String baseUrl;
    public InferenceClient(Environment env,ObjectMapper mapper) {
        this.mapper=mapper; this.baseUrl=env.getProperty("ai-inference.url","http://localhost:8000");
    }
    @Retry(name="aiInference") @CircuitBreaker(name="aiInference")
    public Prediction predict(String model,String dataset,String contentType,byte[] image) {
        return predict(model,dataset,contentType,image,null);
    }
    @Retry(name="aiInference") @CircuitBreaker(name="aiInference")
    public Prediction predict(String model,String dataset,String contentType,byte[] image,String correlationId) {
        try {
            HttpPost request=new HttpPost(baseUrl+"/api/v1/predict");
            if(correlationId!=null&&!correlationId.isBlank()) request.setHeader("X-Correlation-Id",correlationId);
            ContentType imageType=ContentType.parse(contentType);
            request.setEntity(MultipartEntityBuilder.create()
                    .addTextBody("modele",model,ContentType.TEXT_PLAIN.withCharset(java.nio.charset.StandardCharsets.UTF_8))
                    .addTextBody("dataset",dataset,ContentType.TEXT_PLAIN.withCharset(java.nio.charset.StandardCharsets.UTF_8))
                    .addBinaryBody("image",image,imageType,"exam-image")
                    .build());
            return client.execute(request,response -> {
                int status=response.getCode(); byte[] body=EntityUtils.toByteArray(response.getEntity());
                if(status>=500) throw new RetryableInferenceException("ai-inference returned "+status);
                if(status>=400) throw new IllegalArgumentException("ai-inference rejected request: "+status+" "+new String(body,java.nio.charset.StandardCharsets.UTF_8));
                Map<?,?> result=mapper.readValue(body,Map.class);
                return new Prediction((String)result.get("masque_png"),((Number)result.get("latence_ms")).doubleValue(),
                        ((Number)result.get("surface_px")).longValue(),((Number)result.get("largeur")).intValue(),((Number)result.get("hauteur")).intValue());
            });
        } catch(IOException e) { throw new RetryableInferenceException("Cannot reach ai-inference",e); }
    }
    @PreDestroy public void close() throws IOException { client.close(); }
    public record Prediction(String maskBase64,double latencyMs,long area,int width,int height) {}
    public static class RetryableInferenceException extends RuntimeException { public RetryableInferenceException(String message){super(message);} public RetryableInferenceException(String message,Throwable cause){super(message,cause);} }
}
