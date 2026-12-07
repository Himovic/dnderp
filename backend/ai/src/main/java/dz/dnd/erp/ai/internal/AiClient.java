package dz.dnd.erp.ai.internal;

import dz.dnd.erp.platform.api.BusinessException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Client of the AI service (internal network). An unavailable service disables the assistant (503
 * {@code AI_UNAVAILABLE}) without ever blocking a business process.
 */
@Component
class AiClient {

  private static final ParameterizedTypeReference<Map<String, Object>> JSON = new ParameterizedTypeReference<>() {
  };

  private final RestClient http;

  AiClient(@Value("${erp.ai.url:http://localhost:8000}") String url) {
    JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(3)).build());
    factory.setReadTimeout(Duration.ofSeconds(60));
    this.http = RestClient.builder().baseUrl(url).requestFactory(factory).build();
  }

  boolean available() {
    try {
      Map<String, Object> h = http.get().uri("/health").retrieve().body(JSON);
      return h != null && "UP".equals(h.get("status"));
    } catch (RestClientException e) {
      return false;
    }
  }

  private Map<String, Object> post(String path, Map<String, Object> body) {
    try {
      Map<String, Object> out = http.post().uri(path).contentType(MediaType.APPLICATION_JSON).body(body).retrieve()
          .body(JSON);
      if (out == null) {
        throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "AI_UNAVAILABLE");
      }
      return out;
    } catch (RestClientResponseException e) {
      if (e.getStatusCode().is4xxClientError()) {
        throw new BusinessException("AI_REQUEST_REFUSED", e.getStatusCode().value());
      }
      throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "AI_UNAVAILABLE");
    } catch (RestClientException e) {
      throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "AI_UNAVAILABLE");
    }
  }

  Map<String, Object> forecast(List<Double> series, int horizon, int season) {
    return post("/forecast", Map.of("series", series, "horizon", horizon, "season", season));
  }

  Map<String, Object> anomalies(List<Double> values, double threshold) {
    return post("/anomalies", Map.of("values", values, "threshold", threshold));
  }

  Map<String, Object> extract(String contentBase64) {
    return post("/extract", Map.of("content_base64", contentBase64));
  }
}
