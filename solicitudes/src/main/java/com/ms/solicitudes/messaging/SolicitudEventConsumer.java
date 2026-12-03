package com.ms.solicitudes.messaging;

import com.ms.solicitudes.model.SolicitudModel;
import com.ms.solicitudes.repository.SolicitudRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Component
@RequiredArgsConstructor
public class SolicitudEventConsumer {

    private static final Pattern SOLICITUD_ID_PATTERN = Pattern.compile("\"solicitudId\"\\s*:\\s*\"([^\"]+)\"");

    private final SqsClient sqsClient;
    private final SolicitudRepository solicitudRepository;

    @Value("${aws.sqs.queue-url:}")
    private String queueUrl;

    @Scheduled(fixedDelay = 5000)
    public void consumirMensajes() {
        if (queueUrl == null || queueUrl.isBlank()) {
            return;
        }

        try {
            ReceiveMessageRequest receiveRequest = ReceiveMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .maxNumberOfMessages(5)
                    .waitTimeSeconds(10)
                    .build();

            List<Message> messages = sqsClient.receiveMessage(receiveRequest).messages();
            for (Message message : messages) {
                procesarMensaje(message);
            }
        } catch (Exception ex) {
            log.error("Error consultando mensajes desde SQS: {}", ex.getMessage(), ex);
        }
    }

    private void procesarMensaje(Message message) {
        String body = message.body();
        try {
            if (body != null && body.contains("FORZAR_ERROR")) {
                throw new IllegalStateException("Fallo simulado para validar reintentos y Dead-Letter Queue");
            }

            String solicitudId = extraerSolicitudId(body);
            if (solicitudId == null) {
                log.warn("Mensaje sin solicitudId valido, descartando messageId={}", message.messageId());
                eliminarMensaje(message);
                return;
            }

            Optional<SolicitudModel> optSolicitud = solicitudRepository.findById(solicitudId);
            if (optSolicitud.isEmpty()) {
                log.warn("Solicitud {} no encontrada en MongoDB; eliminando mensaje huerfano", solicitudId);
                eliminarMensaje(message);
                return;
            }

            SolicitudModel solicitud = optSolicitud.get();
            if ("CONFIRMADA".equalsIgnoreCase(solicitud.getEstado())) {
                log.info("Idempotencia: solicitud {} ya estaba CONFIRMADA. Eliminando mensaje duplicado.", solicitudId);
                eliminarMensaje(message);
                return;
            }

            solicitud.setEstado("CONFIRMADA");
            solicitud.setDetalleProcesamiento("Procesada asincronamente via AWS SQS a las " + Instant.now());
            solicitudRepository.save(solicitud);

            enviarEventoAuditoriaLambda(solicitud);
            eliminarMensaje(message);
            log.info("Solicitud {} actualizada a CONFIRMADA y mensaje eliminado de SQS (messageId={})",
                    solicitudId, message.messageId());
        } catch (Exception ex) {
            log.error("Error procesando messageId={} (se reintentara y/o ira a DLQ): {}",
                    message.messageId(), ex.getMessage());
        }
    }

    private void enviarEventoAuditoriaLambda(SolicitudModel solicitud) {
        if (!queueUrl.contains("solicitudes-eventos-queue")) {
            return;
        }
        String auditQueueUrl = queueUrl.replace("solicitudes-eventos-queue", "solicitudes-auditoria-queue");
        String auditPayload = String.format(
                "{\"evento\":\"SOLICITUD_CONFIRMADA_AUDITORIA\",\"solicitudId\":\"%s\",\"estado\":\"%s\",\"direccion\":\"%s\",\"timestamp\":\"%s\"}",
                solicitud.getId(), solicitud.getEstado(), solicitud.getDireccion(), Instant.now()
        );
        sqsClient.sendMessage(SendMessageRequest.builder()
                .queueUrl(auditQueueUrl)
                .messageBody(auditPayload)
                .build());
        log.info("Evento secundario enviado a SQS de auditoria para AWS Lambda. solicitudId={}", solicitud.getId());
    }

    private String extraerSolicitudId(String body) {
        if (body == null) {
            return null;
        }
        Matcher matcher = SOLICITUD_ID_PATTERN.matcher(body);
        return matcher.find() ? matcher.group(1) : null;
    }

    private void eliminarMensaje(Message message) {
        DeleteMessageRequest deleteRequest = DeleteMessageRequest.builder()
                .queueUrl(queueUrl)
                .receiptHandle(message.receiptHandle())
                .build();
        sqsClient.deleteMessage(deleteRequest);
    }
}