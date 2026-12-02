package org.wispcrm.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.Map;


@Slf4j
@Service
public class WhatsappMessageService {

    private static final String AREA_CODE = "+57";
    private static final String AUTHORIZATION = "Authorization";
    private static final String TYPE = "Content-Type";
    private static final String APPLICATION_JSON = "application/json";

    @Value("${message.uriWhatsappApiSender}")
    private String uriWhatsappApiSender;

    @Value("${message.tokenBearerWhatsappApiSender}")
    private String tokenBearerWhatsappApiSender;

    private static final HttpClient client = HttpClient.newHttpClient();
    private static final ObjectMapper mapper = new ObjectMapper();

    // -------------------- MENSAJE SIMPLE --------------------
    @Async("threadPoolTaskExecutor")
    public void sendSimpleMessageWasenderapi(String clientNumber, String msg) {
        Map<String, String> payload = new HashMap<>();
        payload.put("to", AREA_CODE + clientNumber);
        payload.put("text", msg);

        sendHttpRequest(payload, "mensaje simple");
    }

    // -------------------- LOTE FIRE AND FORGET --------------------
    @Async("threadPoolTaskExecutor")
    public void sendBatchMessages(java.util.List<String[]> mensajes) {
        for (String[] entry : mensajes) {
            Map<String, String> payload = new HashMap<>();
            payload.put("to", AREA_CODE + entry[0]);
            payload.put("text", entry[1]);
            sendHttpRequest(payload, "lote");
        }
    }

    // -------------------- MENSAJE A GRUPO --------------------
    @Async("threadPoolTaskExecutor")
    public void sendSimpleMessageToGroupWasApiSender(String groupId, String msg) {
        Map<String, String> payload = new HashMap<>();
        payload.put("to", groupId);
        payload.put("text", msg);

        sendHttpRequest(payload, "mensaje a grupo");
    }

    // -------------------- DOCUMENTO + MENSAJE --------------------
    @Async("threadPoolTaskExecutor")
    public void sendDocumentAndMessageWasenderapi(String clientNumber, String msg, String pathDocument, String fileName) {
        Map<String, String> payload = new HashMap<>();
        payload.put("to", AREA_CODE + clientNumber);
        payload.put("text", msg);
        payload.put("documentUrl", pathDocument);
        payload.put("fileName", fileName);

        sendHttpRequest(payload, "documento + mensaje");
    }

    // -------------------- IMAGEN + MENSAJE ASÍNCRONO --------------------
    @Async("threadPoolTaskExecutor")
    public void sendImageAndMessageWasenderapi(String clientNumber, String msg, String imageUrl) {
        Map<String, String> payload = new HashMap<>();
        payload.put("to", AREA_CODE + clientNumber);
        payload.put("text", msg);
        payload.put("imageUrl", imageUrl);

        sendHttpRequest(payload, "imagen + mensaje");
    }

    // -------------------- MÉTODO GENÉRICO DE ENVÍO HTTP --------------------
    private void sendHttpRequest(Map<String, String> payload, String tipoMensaje) {
        try {
            String jsonPayload = mapper.writeValueAsString(payload);
            log.debug("[WhatsApp] Intentando enviar {} a {} | url={}", tipoMensaje, payload.get("to"), uriWhatsappApiSender);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(uriWhatsappApiSender))
                    .header(AUTHORIZATION, tokenBearerWhatsappApiSender)
                    .header(TYPE, APPLICATION_JSON)
                    .method("POST", HttpRequest.BodyPublishers.ofString(jsonPayload))
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            log.info("[WhatsApp] tipo={} | to={} | status={} | body={}",
                    tipoMensaje, payload.get("to"), response.statusCode(), response.body());
            if (response.statusCode() >= 400) {
                log.error("[WhatsApp] Fallo HTTP {} al enviar {}: {}", response.statusCode(), tipoMensaje, response.body());
            }

        } catch (UnknownHostException e) {
            log.error("No se pudo resolver el host {}. Verificar DNS: {}", uriWhatsappApiSender, e.toString());
        } catch (IOException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            log.error("Error de conexión al enviar {}: {}", tipoMensaje, cause.toString());
        } catch (InterruptedException e) {
            log.error("Envío de {} interrumpido: {}", tipoMensaje, e.toString());
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.error("Error inesperado al enviar {}: {}", tipoMensaje, e.toString());
        }
    }
}
