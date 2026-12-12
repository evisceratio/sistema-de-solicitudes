# Integraciones HTTP_PROXY hacia los microservicios en el nodo Manager de Docker Swarm
resource "aws_apigatewayv2_integration" "ms_auth_proxy" {
  api_id             = aws_apigatewayv2_api.api_entrada.id
  integration_type   = "HTTP_PROXY"
  integration_method = "ANY"
  integration_uri    = "http://${aws_instance.swarm_manager.public_ip}:8081/api/auth/{proxy}"
}

resource "aws_apigatewayv2_integration" "ms_rutas_root_proxy" {
  api_id             = aws_apigatewayv2_api.api_entrada.id
  integration_type   = "HTTP_PROXY"
  integration_method = "ANY"
  integration_uri    = "http://${aws_instance.swarm_manager.public_ip}:8082/api/rutas"
}

resource "aws_apigatewayv2_integration" "ms_rutas_proxy" {
  api_id             = aws_apigatewayv2_api.api_entrada.id
  integration_type   = "HTTP_PROXY"
  integration_method = "ANY"
  integration_uri    = "http://${aws_instance.swarm_manager.public_ip}:8082/api/rutas/{proxy}"
}

resource "aws_apigatewayv2_integration" "ms_solicitudes_root_proxy" {
  api_id             = aws_apigatewayv2_api.api_entrada.id
  integration_type   = "HTTP_PROXY"
  integration_method = "ANY"
  integration_uri    = "http://${aws_instance.swarm_manager.public_ip}:8083/api/solicitudes"
}

resource "aws_apigatewayv2_integration" "ms_solicitudes_proxy" {
  api_id             = aws_apigatewayv2_api.api_entrada.id
  integration_type   = "HTTP_PROXY"
  integration_method = "ANY"
  integration_uri    = "http://${aws_instance.swarm_manager.public_ip}:8083/api/solicitudes/{proxy}"
}

resource "aws_apigatewayv2_integration" "ms_flota_root_proxy" {
  api_id             = aws_apigatewayv2_api.api_entrada.id
  integration_type   = "HTTP_PROXY"
  integration_method = "ANY"
  integration_uri    = "http://${aws_instance.swarm_manager.public_ip}:8084/api/flota"
}

resource "aws_apigatewayv2_integration" "ms_flota_proxy" {
  api_id             = aws_apigatewayv2_api.api_entrada.id
  integration_type   = "HTTP_PROXY"
  integration_method = "ANY"
  integration_uri    = "http://${aws_instance.swarm_manager.public_ip}:8084/api/flota/{proxy}"
}

# Rutas unificadas en API Gateway
resource "aws_apigatewayv2_route" "ruta_auth" {
  api_id    = aws_apigatewayv2_api.api_entrada.id
  route_key = "ANY /api/auth/{proxy+}"
  target    = "integrations/${aws_apigatewayv2_integration.ms_auth_proxy.id}"
}

resource "aws_apigatewayv2_route" "ruta_rutas_root" {
  api_id    = aws_apigatewayv2_api.api_entrada.id
  route_key = "ANY /api/rutas"
  target    = "integrations/${aws_apigatewayv2_integration.ms_rutas_root_proxy.id}"
}

resource "aws_apigatewayv2_route" "ruta_rutas" {
  api_id    = aws_apigatewayv2_api.api_entrada.id
  route_key = "ANY /api/rutas/{proxy+}"
  target    = "integrations/${aws_apigatewayv2_integration.ms_rutas_proxy.id}"
}

resource "aws_apigatewayv2_route" "ruta_solicitudes_root" {
  api_id    = aws_apigatewayv2_api.api_entrada.id
  route_key = "ANY /api/solicitudes"
  target    = "integrations/${aws_apigatewayv2_integration.ms_solicitudes_root_proxy.id}"
}

resource "aws_apigatewayv2_route" "ruta_solicitudes_subrutas" {
  api_id    = aws_apigatewayv2_api.api_entrada.id
  route_key = "ANY /api/solicitudes/{proxy+}"
  target    = "integrations/${aws_apigatewayv2_integration.ms_solicitudes_proxy.id}"
}

resource "aws_apigatewayv2_route" "ruta_flota_root" {
  api_id    = aws_apigatewayv2_api.api_entrada.id
  route_key = "ANY /api/flota"
  target    = "integrations/${aws_apigatewayv2_integration.ms_flota_root_proxy.id}"
}

resource "aws_apigatewayv2_route" "ruta_flota" {
  api_id    = aws_apigatewayv2_api.api_entrada.id
  route_key = "ANY /api/flota/{proxy+}"
  target    = "integrations/${aws_apigatewayv2_integration.ms_flota_proxy.id}"
}

# Control de acceso externo: Stage /v1 con Rate Limiting (20 req/s, burst 40)
resource "aws_apigatewayv2_stage" "stage_v1" {
  api_id      = aws_apigatewayv2_api.api_entrada.id
  name        = "v1"
  auto_deploy = true

  default_route_settings {
    throttling_burst_limit = 40
    throttling_rate_limit  = 20
  }
}

output "api_gateway_base_url" {
  description = "Puerta de entrada unica HTTPS del sistema"
  value       = aws_apigatewayv2_stage.stage_v1.invoke_url
}