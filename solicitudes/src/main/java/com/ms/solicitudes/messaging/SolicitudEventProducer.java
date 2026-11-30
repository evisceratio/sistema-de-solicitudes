package com.ms.solicitudes.messaging;

import com.ms.solicitudes.model.SolicitudModel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

@Slf4j
@Component
@RequiredArgsConstructor
public class SolicitudEventProducer {

    private final SqsClient sqsClient;

    @Value("${aws.sqs.queue-url:}")
    private String queueUrl;

    public void publicarSolicitudCreada(SolicitudModel solicitud) {
        if (queueUrl == null || queueUrl.isBlank()) {
            log.warn("AWS_SQS_QUEUE_URL no configurada; se omite envio a SQS para solicitud {}", solicitud.getId());
            return;
        }

        String payload = String.format(
                "{\"evento\":\"SOLICITUD_CREADA\",\"solicitudId\":\"%s\",\"vecinoId\":%d,\"rutaId\":%d,\"vehiculoId\":%d}",
                solicitud.getId(),
                solicitud.getVecinoId(),
                solicitud.getRutaId(),
                solicitud.getVehiculoId()
        );

        try {
            SendMessageRequest request = SendMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .messageBody(payload)
                    .build();

            var response = sqsClient.sendMessage(request);
            log.info("Evento SOLICITUD_CREADA enviado a SQS. solicitudId={}, messageId={}",
                    solicitud.getId(), response.messageId());
        } catch (Exception ex) {
            log.error("Error al enviar mensaje a SQS para solicitud {}: {}",
                    solicitud.getId(), ex.getMessage(), ex);
        }
    }
}