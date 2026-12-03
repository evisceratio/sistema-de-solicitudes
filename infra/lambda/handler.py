import json
import logging
import uuid
from datetime import datetime, timezone

logger = logging.getLogger()
logger.setLevel(logging.INFO)

def lambda_handler(event, context):
    records = event.get("Records", [])
    logger.info("Invocacion Lambda recibida. Total mensajes SQS en lote: %d", len(records))
    procesados = []

    for record in records:
        message_id = record.get("messageId", "sin-id")
        raw_body = record.get("body", "{}")
        try:
            payload = json.loads(raw_body)
        except json.JSONDecodeError:
            logger.warning("Mensaje SQS con JSON invalido descartado. messageId=%s, body=%s", message_id, raw_body)
            continue

        solicitud_id = payload.get("solicitudId", "desconocido")
        evento = payload.get("evento", "SOLICITUD_PROCESADA")
        estado = payload.get("estado", "CONFIRMADA")
        folio_auditoria = f"AUD-{uuid.uuid4().hex[:8].upper()}"
        timestamp = datetime.now(timezone.utc).isoformat()

        registro = {
            "folioAuditoria": folio_auditoria,
            "messageId": message_id,
            "solicitudId": solicitud_id,
            "evento": evento,
            "estado": estado,
            "procesadoPor": context.function_name if context else "solicitudes-procesador-eventos",
            "timestampUtc": timestamp
        }

        logger.info("AUDITORIA_SERVERLESS_OK: %s", json.dumps(registro, ensure_ascii=False))
        procesados.append(registro)

    return {
        "statusCode": 200,
        "procesados": len(procesados),
        "registros": procesados
    }