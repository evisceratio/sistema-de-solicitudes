# Arquitectura Integral y Flujos del Sistema (Fases 7, 8, 9 y 10)

## 1. Puerta de Entrada Única (AWS API Gateway)
- **URL Base:** `https://<api-id>.execute-api.us-east-1.amazonaws.com/v1`
- **Rutas expuestas:**
  - `ANY /api/auth/{proxy+}` -> `ms-auth` (`:8081`)
  - `ANY /api/flota/{proxy+}` -> `ms-flota` (`:8082`)
  - `ANY /api/rutas/{proxy+}` -> `ms-rutas` (`:8083`)
  - `ANY /api/solicitudes` y `ANY /api/solicitudes/{proxy+}` -> `ms-solicitudes` (`:8084`)
  - `POST /eventos` -> AWS Lambda (`solicitudes-procesador-eventos`)
- **Control de acceso:** CORS habilitado, *rate limiting* en stage `/v1` (20 req/s, burst 40) y aislamiento de servicios internos (`mongo:27017` y colas SQS sin exposición pública).

## 2. Flujo Principal de Negocio (De Punta a Punta)
1. **Ingreso externo:** El cliente envía `POST /v1/api/solicitudes` a través de AWS API Gateway.
2. **Persistencia inicial y publicación:** `ms-solicitudes` guarda la solicitud en MongoDB en estado `PENDIENTE` y publica el evento `SOLICITUD_CREADA` en la cola `solicitudes-eventos-queue`.
3. **Procesamiento asíncrono e idempotente:** El consumidor en `ms-solicitudes` lee el mensaje mediante *Long Polling*, verifica idempotencia, actualiza el registro en MongoDB a `CONFIRMADA` y publica un evento secundario en `solicitudes-auditoria-queue`.
4. **Auditoría serverless:** `solicitudes-auditoria-queue` dispara automáticamente la función AWS Lambda `solicitudes-procesador-eventos` (Python 3.11, rol `LabRole`), generando un folio `AUD-XXXXXXXX` en CloudWatch Logs (`/aws/lambda/solicitudes-procesador-eventos`).

## 3. Tolerancia a Fallos y Aislamiento
- **Reintentos y DLQ:** Si un mensaje falla 3 veces (`maxReceiveCount = 3`), SQS lo deriva automáticamente a `solicitudes-eventos-dlq` sin bloquear la cola principal ni afectar la disponibilidad de los microservicios en Docker Swarm.
- **Red interna:** Los microservicios se comunican mediante resolución DNS interna en la red overlay de Docker Swarm.