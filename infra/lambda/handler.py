import json
import logging

logger = logging.getLogger()
logger.setLevel(logging.INFO)

def lambda_handler(event, context):
    logger.info("Evento recibido en AWS Lambda: %s", json.dumps(event))

    # Si viene desde Amazon SQS, recorre los mensajes en cola
    records = event.get("Records", [])
    for record in records:
        body = record.get("body")
        logger.info("Procesando mensaje asíncrono de SQS: %s", body)

    return {
        "statusCode": 200,
        "headers": {"Content-Type": "application/json"},
        "body": json.dumps({
            "mensaje": "Evento procesado correctamente por AWS Lambda",
            "mensajes_procesados": len(records)
        })
    }