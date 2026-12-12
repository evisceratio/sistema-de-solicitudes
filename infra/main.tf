terraform {
  required_version = ">= 1.5.0"
  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.0"
    }
    archive = {
      source  = "hashicorp/archive"
      version = "~> 2.4"
    }
  }
}

provider "aws" {
  region = var.aws_region
}

variable "aws_region" {
  description = "Región de AWS donde se desplegará la infraestructura"
  type        = string
  default     = "us-east-1"
}

variable "instance_type" {
  description = "Tipo de instancia EC2"
  type        = string
  default     = "t3.medium"
}

data "aws_caller_identity" "current" {}

locals {
  # Rol precreado por AWS Academy Learner Lab
  lab_role_arn = "arn:aws:iam::${data.aws_caller_identity.current.account_id}:role/LabRole"
}

# Obtener automáticamente la AMI más reciente de Ubuntu 22.04 LTS
data "aws_ami" "ubuntu" {
  most_recent = true
  owners      = ["099720109477"] # Canonical

  filter {
    name   = "name"
    values = ["ubuntu/images/hvm-ssd/ubuntu-jammy-22.04-amd64-server-*"]
  }
}

# ==============================================================================
# 5.2. AMAZON ECR: Repositorios para las imágenes de los 4 microservicios
# ==============================================================================
resource "aws_ecr_repository" "microservicios" {
  for_each             = toset(["ms-auth", "ms-flota", "ms-rutas", "ms-solicitudes"])
  name                 = each.key
  image_tag_mutability = "MUTABLE"
  force_delete         = true

  image_scanning_configuration {
    scan_on_push = true
  }
}

# ==============================================================================
# 5.3. AMAZON EC2 + DOCKER SWARM: Red, Security Group e Instancia Manager
# ==============================================================================
resource "aws_security_group" "swarm_sg" {
  name        = "solicitudes-swarm-sg"
  description = "Puertos para SSH, APIs de microservicios y cluster Docker Swarm"

  ingress {
    description = "SSH"
    from_port   = 22
    to_port     = 22
    protocol    = "tcp"
    cidr_blocks = [var.admin_cidr]
  }

  ingress {
    description = "Microservicios (8081-8084)"
    from_port   = 8081
    to_port     = 8084
    protocol    = "tcp"
    cidr_blocks = ["0.0.0.0/0"]
  }

  ingress {
    description = "Docker Swarm cluster management (solo nodos internos)"
    from_port   = 2377
    to_port     = 2377
    protocol    = "tcp"
    self        = true
  }

  ingress {
    description = "Docker Swarm node communication TCP (solo nodos internos)"
    from_port   = 7946
    to_port     = 7946
    protocol    = "tcp"
    self        = true
  }

  ingress {
    description = "Docker Swarm node communication UDP (solo nodos internos)"
    from_port   = 7946
    to_port     = 7946
    protocol    = "udp"
    self        = true
  }

  ingress {
    description = "Docker Swarm overlay network (solo nodos internos)"
    from_port   = 4789
    to_port     = 4789
    protocol    = "udp"
    self        = true
  }

  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }
}

# Nodo Manager de Docker Swarm
resource "aws_instance" "swarm_manager" {
  ami                    = data.aws_ami.ubuntu.id
  instance_type          = var.instance_type
  key_name               = "vockey"
  vpc_security_group_ids = [aws_security_group.swarm_sg.id]
  iam_instance_profile   = "LabInstanceProfile"

  user_data = <<-EOF
              #!/bin/bash
              fallocate -l 2G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
              apt-get update -y
              apt-get install -y docker.io awscli
              systemctl enable --now docker
              usermod -aG docker ubuntu
              PRIVATE_IP=$(hostname -I | awk '{print $1}')
              docker swarm init --advertise-addr $PRIVATE_IP
              EOF

  tags = {
    Name = "solicitudes-swarm-manager"
  }
}

# Nodo Worker de Docker Swarm
resource "aws_instance" "swarm_worker" {
  ami                    = data.aws_ami.ubuntu.id
  instance_type          = var.instance_type
  key_name               = "vockey"
  vpc_security_group_ids = [aws_security_group.swarm_sg.id]
  iam_instance_profile   = "LabInstanceProfile"

  user_data = <<-EOF
              #!/bin/bash
              fallocate -l 2G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
              apt-get update -y
              apt-get install -y docker.io awscli
              systemctl enable --now docker
              usermod -aG docker ubuntu
              EOF

  tags = {
    Name = "solicitudes-swarm-worker"
  }
}

# ==============================================================================
# AMAZON SQS + AWS LAMBDA + AMAZON API GATEWAY: Flujo asíncrono y entrada HTTP
# ==============================================================================
resource "aws_sqs_queue" "solicitudes_dlq" {
  name                      = "solicitudes-eventos-dlq"
  message_retention_seconds = 1209600 # 14 días
}

resource "aws_sqs_queue" "solicitudes_queue" {
  name                       = "solicitudes-eventos-queue"
  visibility_timeout_seconds = 30

  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.solicitudes_dlq.arn
    maxReceiveCount     = 3
  })
}

# Comentado en Fase 7 para que ms-solicitudes procese los mensajes de esta cola
# resource "aws_lambda_event_source_mapping" "sqs_trigger" {
#   event_source_arn = aws_sqs_queue.solicitudes_queue.arn
#   function_name    = aws_lambda_function.procesador_eventos.arn
#   batch_size       = 5
# }

data "archive_file" "lambda_zip" {
  type        = "zip"
  source_file = "${path.module}/lambda/handler.py"
  output_path = "${path.module}/lambda/handler.zip"
}

resource "aws_lambda_function" "procesador_eventos" {
  function_name    = "solicitudes-procesador-eventos"
  role             = local.lab_role_arn
  handler          = "handler.lambda_handler"
  runtime          = "python3.11"
  filename         = data.archive_file.lambda_zip.output_path
  source_code_hash = data.archive_file.lambda_zip.output_base64sha256
}

#resource "aws_lambda_event_source_mapping" "sqs_trigger" {
  #event_source_arn = aws_sqs_queue.solicitudes_queue.arn
  #function_name    = aws_lambda_function.procesador_eventos.arn
  #batch_size       = 5
#}

resource "aws_apigatewayv2_api" "api_entrada" {
  name          = "solicitudes-api-gateway"
  protocol_type = "HTTP"
}

resource "aws_apigatewayv2_integration" "lambda_integration" {
  api_id                 = aws_apigatewayv2_api.api_entrada.id
  integration_type       = "AWS_PROXY"
  integration_uri        = aws_lambda_function.procesador_eventos.invoke_arn
  payload_format_version = "2.0"
}

resource "aws_apigatewayv2_route" "post_eventos" {
  api_id    = aws_apigatewayv2_api.api_entrada.id
  route_key = "POST /eventos"
  target    = "integrations/${aws_apigatewayv2_integration.lambda_integration.id}"
}

resource "aws_apigatewayv2_stage" "default_stage" {
  api_id      = aws_apigatewayv2_api.api_entrada.id
  name        = "$default"
  auto_deploy = true
}

resource "aws_lambda_permission" "apigw_invoke" {
  statement_id  = "AllowExecutionFromAPIGateway"
  action        = "lambda:InvokeFunction"
  function_name = aws_lambda_function.procesador_eventos.function_name
  principal     = "apigateway.amazonaws.com"
  source_arn    = "${aws_apigatewayv2_api.api_entrada.execution_arn}/*/*"
}

variable "admin_cidr" {
  description = "Rango CIDR autorizado para administración por SSH (ej. tu IP pública /32)"
  type        = string
  default     = "0.0.0.0/0"
}