# Sistema de Solicitudes de Retiro

Plataforma distribuida para gestionar solicitudes de retiro mediante cuatro microservicios REST desarrollados con **Java 21 y Spring Boot**. El proyecto integra persistencia independiente, contenedores Docker, orquestación con Docker Swarm, automatización CI/CD e infraestructura cloud declarada con Terraform.

> **Repositorio:** [evisceratio/sistema-de-solicitudes](https://github.com/evisceratio/sistema-de-solicitudes)  
> **Asignatura:** JVY0101 — Java: Diseño y Construcción de Soluciones Nativas en Nube

---

## Contenido

- [Descripción general](#descripción-general)
- [Arquitectura](#arquitectura)
- [Microservicios](#microservicios)
- [Tecnologías](#tecnologías)
- [Estructura del repositorio](#estructura-del-repositorio)
- [Requisitos previos](#requisitos-previos)
- [Ejecución local con Docker Compose](#ejecución-local-con-docker-compose)
- [Docker Swarm](#docker-swarm)
- [Infraestructura AWS con Terraform](#infraestructura-aws-con-terraform)
- [Mensajería con Amazon SQS](#mensajería-con-amazon-sqs)
- [Procesamiento con AWS Lambda](#procesamiento-con-aws-lambda)
- [Amazon API Gateway](#amazon-api-gateway)
- [Pipeline CI/CD](#pipeline-cicd)
- [Verificación y pruebas](#verificación-y-pruebas)
- [Configuración y seguridad](#configuración-y-seguridad)
- [Documentación adicional](#documentación-adicional)

---

## Descripción general

El sistema permite administrar usuarios, rutas de retiro, solicitudes y vehículos. Para separar las responsabilidades, la solución se organiza en cuatro microservicios independientes:

1. **Autenticación (`ms-auth`):** administración de usuarios e inicio de sesión con JWT.
2. **Rutas (`ms-rutas`):** administración de rutas y paradas.
3. **Solicitudes (`ms-solicitudes`):** registro y seguimiento de solicitudes de retiro.
4. **Flota (`ms-flota`):** administración de vehículos y movimientos.

Cada servicio mantiene su propia lógica de negocio y configuración de persistencia. La solución utiliza Docker para empaquetar los componentes y Docker Swarm para administrar su ejecución como servicios distribuidos.

Además, el proyecto incorpora mensajería asíncrona con Amazon SQS, procesamiento serverless con AWS Lambda y exposición HTTP mediante Amazon API Gateway.

## Arquitectura

La arquitectura combina cuatro áreas:

- **Aplicación:** microservicios Spring Boot.
- **Persistencia:** PostgreSQL, MongoDB y Oracle Database Free.
- **Contenedores y despliegue:** Docker, Docker Compose y Docker Swarm.
- **Servicios cloud:** EC2, ECR, SQS, Lambda, API Gateway y CloudWatch.

### Diagrama de componentes

```mermaid
flowchart TB
    CLIENTE[Cliente / consumidor HTTP]
    APIGW[Amazon API Gateway]

    subgraph AWS[Infraestructura AWS]
        EC2[Amazon EC2]
        ECR[Amazon ECR]
        SQS[Amazon SQS]
        DLQ[Dead-Letter Queue]
        AUDIT[Cola de auditoría]
        LAMBDA[AWS Lambda]
        CW[Amazon CloudWatch Logs]
    end

    subgraph SWARM[Entorno de microservicios]
        AUTH[ms-auth]
        ROUTES[ms-rutas]
        REQUESTS[ms-solicitudes]
        FLEET[ms-flota]
        PG_AUTH[(PostgreSQL Auth)]
        PG_ROUTES[(PostgreSQL Rutas)]
        MONGO[(MongoDB)]
        ORACLE[(Oracle Free)]
        RABBIT[RabbitMQ]
    end

    CLIENTE --> APIGW
    APIGW --> AUTH
    APIGW --> ROUTES
    APIGW --> REQUESTS
    APIGW --> FLEET

    AUTH --> PG_AUTH
    ROUTES --> PG_ROUTES
    REQUESTS --> MONGO
    FLEET --> ORACLE

    REQUESTS <--> RABBIT
    FLEET <--> RABBIT

    REQUESTS --> SQS
    SQS --> REQUESTS
    SQS -. reintentos agotados .-> DLQ
    REQUESTS --> AUDIT
    AUDIT --> LAMBDA
    LAMBDA --> CW

    EC2 --- SWARM
    ECR --- SWARM
```

*El diagrama representa las integraciones definidas en el proyecto. La disponibilidad real de cada conexión debe verificarse en el entorno desplegado.*

### Flujo asíncrono de solicitudes

El procesamiento asíncrono documentado sigue esta secuencia:

1. El microservicio registra una solicitud en MongoDB con estado inicial `PENDIENTE`.
2. El productor publica el evento `SOLICITUD_CREADA` en `solicitudes-eventos-queue`.
3. El consumidor consulta la cola y procesa los mensajes recibidos.
4. Cuando encuentra la solicitud correspondiente, actualiza su estado a `CONFIRMADA`.
5. El servicio publica un evento secundario en `solicitudes-auditoria-queue`.
6. La cola de auditoría activa AWS Lambda.
7. Lambda genera información de auditoría y la registra en CloudWatch Logs.

La cola principal tiene configurada una política de redrive hacia una Dead-Letter Queue (DLQ), para aislar mensajes que superen el número máximo de recepciones configurado.

## Microservicios

| Microservicio | Responsabilidad | Base de datos | Puerto publicado |
|---|---|---|---:|
| `ms-auth` | Usuarios y autenticación JWT | PostgreSQL (`auth_db`) | `8081` |
| `ms-rutas` | Rutas y paradas | PostgreSQL (`rutas_db`) | `8082` |
| `ms-solicitudes` | Solicitudes y procesamiento asíncrono | MongoDB (`solicitudes-db`) | `8083` |
| `ms-flota` | Vehículos y movimientos | Oracle Database Free (`FREEPDB1`) | `8084` |

Los puertos corresponden a las asignaciones del archivo `docker-compose.yml`. Las rutas HTTP específicas deben contrastarse con los controladores de cada microservicio.

### Persistencia

| Motor | Uso en el proyecto |
|---|---|
| PostgreSQL | Usuarios y rutas, en bases de datos independientes |
| MongoDB | Documentos de solicitudes |
| Oracle Database Free | Vehículos y movimientos |

RabbitMQ también está incluido en el entorno Docker Compose para la comunicación entre servicios que lo utilizan.

## Tecnologías

| Área | Tecnología |
|---|---|
| Lenguaje | Java 21 |
| Framework | Spring Boot |
| Persistencia relacional | Spring Data JPA |
| Bases relacionales | PostgreSQL y Oracle Database Free |
| Base documental | MongoDB |
| Autenticación | JWT |
| Mensajería | RabbitMQ y Amazon SQS |
| Serverless | AWS Lambda con Python 3.11 |
| API | Amazon API Gateway |
| Contenedores | Docker y Docker Compose |
| Orquestación | Docker Swarm |
| Infraestructura como código | Terraform |
| CI/CD | GitHub Actions |
| Registro de imágenes | Docker Hub y Amazon ECR |
| Pruebas HTTP | Postman |

## Estructura del repositorio

```text
sistema-de-solicitudes/
├── auth/
│   ├── src/
│   ├── pom.xml
│   └── Dockerfile
├── flota/
│   ├── src/
│   ├── pom.xml
│   └── Dockerfile
├── rutas/
│   ├── src/
│   ├── pom.xml
│   └── Dockerfile
├── solicitudes/
│   ├── src/
│   ├── pom.xml
│   └── Dockerfile
├── infra/
│   ├── lambda/
│   │   └── handler.py
│   ├── fase8_lambda.tf
│   ├── fase9_apigateway.tf
│   ├── main.tf
│   └── outputs.tf
├── docs/
│   └── ARQUITECTURA_INTEGRACION.md
├── .github/
│   └── workflows/
│       └── ci-cd.yml
├── docker-compose.yml
├── docker-compose.swarm.yml
├── docker-compose.local-swarm.yml
├── SWARM.md
└── README.md
```

Cada microservicio contiene su propio `pom.xml`, código fuente y `Dockerfile`.

## Requisitos previos

### Entorno local

- JDK 21.
- Maven.
- Docker Engine o Docker Desktop.
- Docker Compose.
- Git.
- Postman u otra herramienta para realizar peticiones HTTP.

### Entorno cloud

- Cuenta AWS con permisos suficientes para los recursos definidos en Terraform.
- Terraform 1.5 o superior.
- Credenciales AWS configuradas de forma segura.
- Acceso al registro de imágenes utilizado por el despliegue.

Comprobar las herramientas instaladas:

```bash
java -version
mvn -version
docker --version
docker compose version
terraform version
git --version
```

## Ejecución local con Docker Compose

### 1. Clonar el repositorio

```bash
git clone https://github.com/evisceratio/sistema-de-solicitudes.git
cd sistema-de-solicitudes
```

### 2. Configurar las variables de entorno

El archivo `docker-compose.yml` admite variables de entorno para configurar bases de datos, credenciales y parámetros de integración.

| Variable | Descripción |
|---|---|
| `POSTGRES_AUTH_DB` | Nombre de la base de autenticación |
| `POSTGRES_RUTAS_DB` | Nombre de la base de rutas |
| `POSTGRES_USER` | Usuario PostgreSQL |
| `POSTGRES_PASSWORD` | Contraseña PostgreSQL |
| `ORACLE_PASSWORD` | Contraseña administrativa de Oracle |
| `ORACLE_APP_USER` | Usuario de aplicación Oracle |
| `ORACLE_APP_USER_PASSWORD` | Contraseña del usuario de aplicación Oracle |
| `MONGO_DB` | Nombre de la base MongoDB |
| `RABBITMQ_USER` | Usuario RabbitMQ |
| `RABBITMQ_PASS` | Contraseña RabbitMQ |
| `AWS_REGION` | Región AWS |
| `AWS_SQS_QUEUE_URL` | URL de la cola SQS principal |

Los valores predeterminados definidos en Compose están destinados al desarrollo local. Para cambiar los valores, se pueden establecer variables de entorno o utilizar un archivo `.env` local, que no debe subirse al repositorio.

### 3. Iniciar los contenedores

Desde la raíz del proyecto:

```bash
docker compose up -d
```

Comprobar el estado de los contenedores:

```bash
docker compose ps
```

Consultar los registros de todos los servicios:

```bash
docker compose logs -f
```

Consultar los registros de un microservicio específico:

```bash
docker compose logs -f ms-solicitudes
```

Para salir de la visualización de registros, utilizar `Ctrl + C`. Esto no detiene los contenedores.

### 4. Detener el entorno

Detener y eliminar los contenedores y la red creada por Compose:

```bash
docker compose down
```

Para eliminar también los volúmenes persistentes:

```bash
docker compose down -v
```

> **Advertencia:** `docker compose down -v` elimina los volúmenes del entorno local y, con ellos, los datos persistidos en esos volúmenes. Utilizarlo solo cuando se desee reiniciar el entorno desde cero.

## Docker Swarm

Docker Swarm permite administrar contenedores como servicios distribuidos dentro de un clúster.

### Roles de los nodos

| Nodo | Responsabilidad |
|---|---|
| Manager | Administra el clúster y coordina los servicios |
| Worker | Ejecuta las tareas asignadas por el manager |

La infraestructura Terraform define instancias EC2 para los nodos. El procedimiento de incorporación de workers y los comandos operativos se documentan en `SWARM.md`.

### Inicializar el clúster

En el nodo manager, si Swarm todavía no está inicializado:

```bash
docker swarm init --advertise-addr <IP_PRIVADA_MANAGER>
```

### Obtener el comando de unión para workers

```bash
docker swarm join-token worker
```

Ejecutar el comando de unión generado en el nodo worker.

### Consultar los nodos

```bash
docker node ls
```

### Desplegar el stack

Desde el nodo manager y en la ubicación donde se encuentre el archivo de stack:

```bash
docker stack deploy -c docker-compose.swarm.yml solicitudes-stack
```

### Consultar servicios y tareas

```bash
docker stack services solicitudes-stack
docker service ls
docker service ps solicitudes-stack_ms-rutas
```

### Escalar un servicio

Aumentar el número de réplicas:

```bash
docker service scale solicitudes-stack_ms-rutas=3
```

Volver a una réplica:

```bash
docker service scale solicitudes-stack_ms-rutas=1
```

> **Importante:** `docker-compose.yml`, `docker-compose.swarm.yml` y `docker-compose.local-swarm.yml` tienen propósitos distintos. El archivo de Swarm no es una copia exacta del entorno local completo. Antes de desplegarlo en otro entorno, revisar sus servicios, variables, redes y dependencias.

## Infraestructura AWS con Terraform

La infraestructura cloud se define mediante Terraform dentro de la carpeta `infra/`.

### Recursos declarados

| Servicio AWS | Función |
|---|---|
| Amazon EC2 | Instancias para los nodos de Docker Swarm |
| Amazon ECR | Repositorios para las imágenes de los microservicios |
| Amazon SQS | Colas para el procesamiento asíncrono |
| AWS Lambda | Procesamiento serverless de eventos |
| Amazon API Gateway | Entrada HTTP e integración con los servicios |
| AWS IAM | Roles y permisos de ejecución |
| Amazon CloudWatch | Registros de ejecución de Lambda |

La región predeterminada configurada en Terraform es `us-east-1`. El tipo de instancia declarado por defecto es `t3.medium`.

### Inicializar y validar Terraform

Desde la raíz del repositorio:

```bash
cd infra
terraform init -backend=false
terraform fmt -check -recursive
terraform validate
```

### Revisar el plan

Con las credenciales AWS configuradas y los permisos necesarios:

```bash
terraform init
terraform plan
```

### Aplicar los cambios

Después de revisar los recursos que se crearán o modificarán:

```bash
terraform apply
```

Para eliminar los recursos administrados por esa configuración:

```bash
terraform destroy
```

> **Advertencia de costos:** las operaciones de Terraform pueden crear recursos que generan cargos en AWS. Revisar el plan antes de aplicar cambios y comprobar que no existan datos o recursos que deban conservarse antes de destruir infraestructura.

### Outputs

Los outputs declarados permiten consultar información como:

- URLs de repositorios ECR.
- IP pública del nodo manager.
- IP pública del nodo worker.
- URL de la cola SQS principal.
- Endpoint de API Gateway.
- URL de la cola de auditoría.
- Nombre de la función Lambda.

Los valores concretos dependen de la ejecución y deben obtenerse mediante los outputs de Terraform o desde la consola AWS.

## Mensajería con Amazon SQS

Amazon Simple Queue Service (SQS) permite desacoplar el registro de solicitudes de su procesamiento posterior.

### Colas utilizadas

| Cola | Propósito |
|---|---|
| `solicitudes-eventos-queue` | Recibir eventos de solicitudes creadas |
| `solicitudes-auditoria-queue` | Recibir eventos secundarios destinados a auditoría |
| `solicitudes-eventos-dlq` | Conservar mensajes que agotaron sus reintentos |

La cola principal tiene una política de redrive hacia la DLQ con un máximo de tres recepciones configurado en Terraform.

### Productor

La clase `SolicitudEventProducer`, ubicada en el microservicio de solicitudes, publica el evento `SOLICITUD_CREADA` después de guardar una solicitud.

El mensaje incluye el identificador de la solicitud y otros datos asociados.

### Consumidor

La clase `SolicitudEventConsumer` consulta SQS periódicamente y procesa los mensajes recibidos.

Sus responsabilidades incluyen:

- Recibir mensajes mediante long polling.
- Extraer el identificador de la solicitud.
- Buscar la solicitud en MongoDB.
- Comprobar si ya fue confirmada.
- Actualizar el estado a `CONFIRMADA`.
- Publicar el evento secundario de auditoría.
- Eliminar el mensaje cuando el procesamiento termina correctamente.

Cuando ocurre un error, el mensaje no se elimina, permitiendo que SQS aplique sus mecanismos de nueva entrega y redrive según la configuración de la cola.

## Procesamiento con AWS Lambda

La función serverless se encuentra en:

`infra/lambda/handler.py`

**Nombre configurado:** `solicitudes-procesador-eventos`  
**Runtime:** Python 3.11

La función procesa los registros recibidos desde la cola de auditoría. Para cada mensaje válido construye un registro que contiene:

- Folio de auditoría.
- Identificador del mensaje.
- Identificador de la solicitud.
- Tipo de evento.
- Estado procesado.
- Nombre de la función ejecutora.
- Marca temporal UTC.

Los resultados se registran mediante CloudWatch Logs.

La conexión entre la cola de auditoría y Lambda se define mediante un event source mapping en `infra/fase8_lambda.tf`.

## Amazon API Gateway

Amazon API Gateway proporciona un punto de entrada HTTP para los componentes expuestos.

La infraestructura declara una HTTP API y distintas integraciones:

- `infra/main.tf`: define la API, su integración con Lambda y la ruta `POST /eventos`.
- `infra/fase9_apigateway.tf`: define integraciones HTTP_PROXY y rutas hacia los microservicios.

### Rutas documentadas

| Método | Ruta | Destino |
|---|---|---|
| `ANY` | `/api/auth/{proxy+}` | `ms-auth` |
| `ANY` | `/api/flota/{proxy+}` | `ms-flota` |
| `ANY` | `/api/rutas/{proxy+}` | `ms-rutas` |
| `ANY` | `/api/solicitudes` | `ms-solicitudes` |
| `ANY` | `/api/solicitudes/{proxy+}` | `ms-solicitudes` |
| `POST` | `/eventos` | AWS Lambda |

La configuración también contempla CORS y limitación de solicitudes en el stage definido para la integración.

El endpoint concreto debe obtenerse desde los outputs de Terraform o desde la consola de API Gateway. No se debe reemplazar el identificador de API por un valor supuesto.

## Pipeline CI/CD

El workflow se encuentra en:

`.github/workflows/ci-cd.yml`

Se ejecuta cuando se generan eventos `push` o `pull_request` dirigidos a las ramas `main` o `master`.

### Etapas del pipeline

1. Descarga del repositorio mediante GitHub Actions.
2. Configuración de Java 21 y caché Maven.
3. Ejecución matricial para los cuatro microservicios: `auth`, `flota`, `rutas` y `solicitudes`.
4. Compilación de cada servicio.
5. Ejecución de las pruebas configuradas.
6. En eventos `push`, autenticación en Docker Hub.
7. Construcción y publicación de imágenes Docker con etiquetas `latest` y el SHA del commit.
8. Preparación y publicación del artefacto `deployment-bundle`.
9. Inicialización y validación de la configuración Terraform.

### Secrets requeridos

Para publicar imágenes en Docker Hub, configurar los siguientes secretos en:

**GitHub → Settings → Secrets and variables → Actions**

| Secret | Descripción |
|---|---|
| `DOCKERHUB_USERNAME` | Usuario de Docker Hub |
| `DOCKERHUB_TOKEN` | Token de acceso de Docker Hub |

> **Alcance de la automatización:** el workflow actual valida Terraform utilizando `terraform init -backend=false` y `terraform validate`. No ejecuta automáticamente `terraform apply` ni realiza por sí solo un despliegue completo de infraestructura AWS. La generación de un artefacto de despliegue tampoco significa que el stack remoto ya haya sido actualizado.

## Verificación y pruebas

Las verificaciones deben realizarse en el entorno correspondiente, local o cloud.

### Estado de Docker Compose

```bash
docker compose ps
docker compose logs --tail=100
```

### Estado de Docker Swarm

```bash
docker node ls
docker service ls
docker stack services solicitudes-stack
```

### GitHub Actions

Desde la pestaña **Actions** del repositorio se puede revisar:

- Resultado de cada servicio de la matriz.
- Compilación Maven.
- Pruebas ejecutadas.
- Construcción y publicación de imágenes.
- Validación de Terraform.
- Artefactos generados por el workflow.

### Componentes AWS

Desde la consola AWS, comprobar:

| Servicio | Qué verificar |
|---|---|
| EC2 | Estado de las instancias manager y worker |
| ECR | Repositorios e imágenes publicadas |
| SQS | Mensajes, recepciones y mensajes en la DLQ |
| Lambda | Invocaciones y resultado de ejecución |
| CloudWatch | Registros de auditoría |
| API Gateway | Rutas, integraciones, stage y respuestas HTTP |

### Verificación del flujo de extremo a extremo

Para comprobar la integración completa:

1. Crear una solicitud mediante el endpoint expuesto.
2. Comprobar que se haya persistido en MongoDB.
3. Verificar que se publique el evento en SQS.
4. Observar la recepción y el procesamiento del mensaje.
5. Comprobar la actualización del estado de la solicitud.
6. Verificar la publicación del evento de auditoría.
7. Comprobar la activación de Lambda.
8. Revisar el registro generado en CloudWatch Logs.

La existencia de archivos de configuración demuestra que la integración está declarada, pero la ejecución satisfactoria debe comprobarse en el entorno desplegado.

## Configuración y seguridad

- No subir credenciales AWS, tokens, contraseñas ni claves privadas al repositorio.
- Mantener los archivos `.env` fuera del control de versiones.
- Utilizar GitHub Secrets para las credenciales del pipeline.
- Utilizar roles IAM o perfiles de instancia cuando corresponda.
- No exponer bases de datos ni colas directamente a Internet.
- Revisar las reglas de Security Groups antes de publicar servicios.
- Reemplazar las credenciales predeterminadas de Compose antes de cualquier despliegue público.

Los valores predeterminados del entorno local son solo para desarrollo y pruebas.

## Documentación adicional

| Archivo | Descripción |
|---|---|
| [`docs/ARQUITECTURA_INTEGRACION.md`](docs/ARQUITECTURA_INTEGRACION.md) | Arquitectura y flujo integral de las fases 7 a 10 |
| [`SWARM.md`](SWARM.md) | Incorporación de nodos y administración de Docker Swarm |
| [`infra/main.tf`](infra/main.tf) | Infraestructura AWS principal |
| [`infra/fase8_lambda.tf`](infra/fase8_lambda.tf) | Integración de SQS y Lambda |
| [`infra/fase9_apigateway.tf`](infra/fase9_apigateway.tf) | Rutas e integraciones de API Gateway |
| [`.github/workflows/ci-cd.yml`](.github/workflows/ci-cd.yml) | Pipeline de integración y entrega continua |

---

**Asignatura:** JVY0101 — Java: Diseño y Construcción de Soluciones Nativas en Nube  
**Proyecto:** Sistema de Solicitudes de Retiro  
**Arquitectura:** Microservicios distribuidos con Docker, Docker Swarm y AWS
