# Cluster Docker Swarm - Sistema de Solicitudes

## Incorporar un nuevo nodo Worker
1. En el nodo Manager, generar el token de union:
   docker swarm join-token worker

2. En la instancia EC2 Worker, ejecutar el comando entregado:
   docker swarm join --token <SWMTKN-TOKEN> <IP_PRIVADA_MANAGER>:2377

3. Verificar nodos activos y administrar replicas desde el Manager:
   docker node ls
   docker stack deploy -c docker-compose.swarm.yml solicitudes-stack
   docker service scale solicitudes-stack_ms-rutas=3
   docker service ps solicitudes-stack_ms-rutas
   docker service scale solicitudes-stack_ms-rutas=1
