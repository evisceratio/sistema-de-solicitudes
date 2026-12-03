resource "aws_sqs_queue" "auditoria_queue" {
  name                       = "solicitudes-auditoria-queue"
  visibility_timeout_seconds = 30
  message_retention_seconds  = 86400
}

resource "aws_lambda_event_source_mapping" "auditoria_sqs_trigger" {
  event_source_arn = aws_sqs_queue.auditoria_queue.arn
  function_name    = aws_lambda_function.procesador_eventos.arn
  batch_size       = 5
  enabled          = true
}

output "sqs_auditoria_queue_url" {
  description = "URL de la cola SQS que dispara AWS Lambda"
  value       = aws_sqs_queue.auditoria_queue.url
}

output "lambda_function_name" {
  description = "Nombre de la funcion AWS Lambda desplegada"
  value       = aws_lambda_function.procesador_eventos.function_name
}