output "ecr_repositories_urls" {
  description = "URLs de los repositorios ECR creados"
  value       = { for k, v in aws_ecr_repository.microservicios : k => v.repository_url }
}

output "ec2_swarm_manager_public_ip" {
  description = "IP pública del nodo Manager de Docker Swarm"
  value       = aws_instance.swarm_manager.public_ip
}

output "sqs_queue_url" {
  description = "URL de la cola Amazon SQS"
  value       = aws_sqs_queue.solicitudes_queue.url
}

output "api_gateway_endpoint" {
  description = "Endpoint público de API Gateway (POST /eventos)"
  value       = "${aws_apigatewayv2_api.api_entrada.api_endpoint}/eventos"
}

output "ec2_swarm_worker_public_ip" {
  description = "IP pública del nodo Worker de Docker Swarm"
  value       = aws_instance.swarm_worker.public_ip
}


