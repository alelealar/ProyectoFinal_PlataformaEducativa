# Panel Administrativo - Portal Nexus

Aplicación web administrativa y API REST desarrollada con Spring Boot para la gestión académica (alumnos, maestros, materias, clases e inscripciones) y autenticación mediante JWT.

## Requisitos previos

- Java 17 o superior
- Maven 3.8+
- MySQL 8.0+

## Configuración del entorno

1. Clona el repositorio y entra a la carpeta del proyecto.
2. En `src/main/resources/`, crea una copia del archivo de plantilla `application-example.properties` y renómbrala a `application.properties` (este archivo está ignorado en `.gitignore` para proteger tus credenciales locales).
3. Edita `src/main/resources/application.properties` con tus datos locales de MySQL y tu clave privada para firmar tokens JWT:

```properties
spring.application.name=PanelAdministrativo

# Base de datos MySQL
spring.datasource.url=jdbc:mysql://localhost:3306/panel_administrativo?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true
spring.datasource.username=tu_usuario_mysql
spring.datasource.password=tu_contrasena_mysql
spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver

# JPA / Hibernate
spring.jpa.hibernate.ddl-auto=update
spring.jpa.show-sql=true
spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.MySQLDialect

# Configuración JWT (expiración de 1 hora = 3600000 ms; máximo permitido: 2 horas)
jwt.secret=cambia-esta-clave-secreta-por-una-de-al-menos-32-caracteres
jwt.expiracion-ms=3600000

# Configuracion CORS para el Storefront (Live Server)
app.cors.allowed-origins=http://localhost:5500,http://127.0.0.1:5500