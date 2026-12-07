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

# Configuracion Cloudinary
cloudinary.cloud_name=tu_cloud_name
cloudinary.api_key=tu_api_key
cloudinary.api_secret=tu_api_secret
```

El archivo `application.properties` está excluido mediante `.gitignore` para proteger las credenciales locales. No se deben subir contraseñas ni claves privadas al repositorio.

Para realizar pruebas locales que no involucren la carga de imágenes, se pueden utilizar valores de ejemplo en Cloudinary.

## Ejecución del proyecto

Desde la carpeta `panel_administrativo`, ejecutar el siguiente comando en Windows:

```powershell
.\mvnw.cmd spring-boot:run
```

Para Linux o macOS:

```bash
./mvnw spring-boot:run
```

Una vez iniciado el proyecto, el servidor estará disponible en:

http://localhost:8080

Hibernate genera automáticamente las tablas de la base de datos y los inicializadores del sistema crean los datos necesarios para realizar pruebas.

## Credenciales de prueba

### Alumnos

| Matrícula | Contraseña | Descripción |
|---|---|---|
| 0021000099 | 123456 | Alumno con pago aprobado e historial académico |
| 0021000100 | 123456 | Alumno con pago pendiente |
| 0021000101 | 123456 | Alumno de nuevo ingreso |

Estas credenciales son únicamente para pruebas locales.

## Pruebas de la API REST

Para comprobar el funcionamiento de la API REST, importar en Postman la colección incluida en el repositorio:

[Portal Nexus - API REST](../Portal%20Nexus%20-%20API%20REST.postman_collection.json)

La colección contiene 15 peticiones y 20 pruebas automatizadas, incluyendo la autenticación, consulta de información académica, inscripciones y validación de errores HTTP.

Las variables de colección permiten guardar automáticamente el token JWT y los identificadores necesarios para ejecutar las peticiones sin modificar los valores manualmente.

## Documentación general

Para consultar la arquitectura completa del sistema, la configuración del Storefront y las demás instrucciones de instalación, revisar el [README principal del proyecto](../README.md).