# CDY2204 Experiencia 3, Semana 8, Sumativa 3

Sistema de reservas de eventos y tickets. Continuación de las experiencias 1 y 2, con Java 17, Spring Boot 4.0.9, Spring Security, RabbitMQ en Docker, Oracle Cloud, AWS S3 y API Gateway con Azure AD B2C.

## Flujo asíncrono

Las operaciones GENERAR, SUBIR, MODIFICAR y ELIMINAR publican un mensaje JSON persistente en tickets.cola1 y esperan confirmación del broker. Cada mensaje tiene un messageId propio. Las lecturas y descargas no producen mensajes.

POST /api/colas/consumir?limite=10 obtiene hasta 10 mensajes (máximo 100), guarda cada uno en TICKETS_ASINCRONOS_S8 y confirma su recepción solamente después de la escritura. Los mensajes que fallan se rechazan sin reencolar; el dead letter exchange tickets.errores los lleva a tickets.cola2. GET /api/colas/estado muestra la cantidad disponible en ambas colas. Cola2 conserva los mensajes para diagnóstico y no se consume automáticamente.

El productor también envía a cola2 los tickets inválidos. Si el broker está caído no puede garantizarse el envío a ninguna cola: la operación devuelve error. La confirmación AMQP y la persistencia H2 no constituyen una transacción distribuida. La clave primaria del messageId evita duplicar una entrega ya guardada en Oracle.

## Roles y autenticación

Todos los endpoints de negocio requieren un access token B2C válido: firma RSA, emisor, audiencia, expiración y policy. Además del permiso eventos.access, se exige la claim firmada extension_Rol:

- DESCARGA: GET /api/tickets/descargar y GET /api/tickets/{id}/descargar.
- GESTOR: todos los demás endpoints, incluido el consumo de mensajes.

Sin token: 401. Token sin permiso o sin el rol apropiado: 403. Los roles no se asignan mediante parámetros de la petición ni mediante datos editables durante el registro del usuario. El administrador debe asignar el atributo en B2C y configurar su emisión en el flujo.

## Endpoints

| Método | Ruta | Rol |
|---|---|---|
| GET, POST | /api/eventos | GESTOR |
| POST | /api/reservas | GESTOR |
| GET | /api/eventos/{id}/estadisticas | GESTOR |
| POST | /api/tickets/generar/{reservaId} | GESTOR |
| POST | /api/tickets/{id}/subir | GESTOR |
| GET | /api/tickets/historial | GESTOR |
| PUT, DELETE | /api/tickets/{id} | GESTOR |
| GET | /api/tickets/{id}/descargar | DESCARGA |
| GET | /api/tickets/descargar?usuario=... o eventoId=... | DESCARGA |
| GET | /api/colas/estado | GESTOR |
| POST | /api/colas/consumir?limite=10 | GESTOR |

Los PDF se organizan en S3 por número de reserva. La operación de subida utiliza el SDK; las descargas posteriores leen el objeto de S3. Las modificaciones regeneran el PDF y actualizan el objeto previamente subido.

## Ejecución

1. Crear la tabla de Oracle ejecutando infra/oracle-s8.sql con un usuario de aplicación limitado a esa tabla.
2. Copiar env.example a .env y completar la conexión Oracle, contraseña de RabbitMQ y bucket. Conservar los secretos fuera de Git. ORACLE_URL debe utilizar JDBC con TLS y las opciones requeridas por la base disponible.
3. Ejecutar mvn -B verify para compilar y probar.
4. Ejecutar docker compose up -d --build. RabbitMQ queda accesible solamente en la red interna de Docker; la administración se enlaza al loopback del host.
5. Configurar en API Gateway las rutas de infra/api-eventos.openapi.json usando la IP real de EC2. Todas requieren el autorizador JWT B2C y eventos.access; Spring Security verifica además el rol.
6. Importar postman/CDY2204_S8_Sumativa3.postman_collection.json y completar localmente token_gestor y token_descarga. No exportar tokens al repositorio.

Los registros previos de reservas y tickets siguen en H2. El consumidor utiliza una conexión JDBC independiente hacia la tabla nueva de Oracle Cloud. Sin ORACLE_URL, el consumidor informa el error y envía el mensaje a cola2; no sustituye Oracle por una base local.

## Validación

Las pruebas de seguridad utilizan JWT firmados con claves efímeras y un servidor JWKS local. Las pruebas de tickets simulan S3 y la publicación AMQP. TicketQueueTests simula el canal para comprobar publicación persistente, confirmaciones, ACK posterior a la base de datos y rechazo de errores. OracleTicketStoreTests usa H2 en modo Oracle para verificar la escritura JDBC; no acredita conexión a Oracle Cloud.

Las evidencias de semanas anteriores conservan su fecha y no acreditan un despliegue de semana 8. La ejecución real con RabbitMQ, Oracle Cloud, AWS y Postman debe identificarse por separado en las evidencias actuales.

## Verificacion cloud de semana 8

El 12 de diciembre de 2026 aprobaron 22 solicitudes y 40 comprobaciones de la coleccion Postman completa, ejecutada mediante Newman contra servicios cloud reales. La consulta JDBC independiente a Oracle Cloud confirmo 12 filas y las cuatro operaciones del ticket final. La prueba controlada de un mensaje invalido verifico su transferencia de cola1 a cola2. Las evidencias JSON estan en evidencias/.

La base TICKETSS8 utiliza Oracle 19c Always Free en sa-santiago-1. S8_APP accede por TCPS con validacion del nombre del servidor; la ACL permite solamente la IP del EC2. Si la IP del laboratorio cambia, deben actualizarse las integraciones Gateway y la ACL de Oracle. Las credenciales se mantienen fuera del repositorio. La presentacion en Teams se prepara y entrega por separado.
