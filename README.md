# Portal Nexus — Plataforma Educativa

Sistema web universitario compuesto por un **Panel Administrativo** (construido con Spring Boot y Thymeleaf) y un **Portal del Alumno** (interfaz web que consume una API REST asegurada con tokens JWT).

---

## Tecnologías utilizadas

* **Backend y API REST:** Java 21, Spring Boot 4.1.0, Spring Security, JWT (JJWT), Spring Data JPA, Bean Validation.
* **Base de datos:** MySQL 8.
* **Frontend:** HTML5, CSS3, JavaScript (Fetch API) y Thymeleaf.
* **Almacenamiento de imágenes:** Cloudinary.
* **Pruebas de API:** Postman.
* **Gestión de dependencias:** Maven.
* **Control de versiones:** Git y GitHub.

---

## Arquitectura del sistema

El sistema está dividido en dos módulos principales:

### Panel Administrativo (`panel_administrativo`)

Aplicación desarrollada con Spring Boot y Thymeleaf para gestionar alumnos, maestros, carreras, materias, grupos, periodos escolares e inscripciones.

El backend utiliza una arquitectura por capas:

* **Controller:** recibe las solicitudes del usuario.
* **Service:** contiene la lógica de negocio.
* **Repository:** permite el acceso a la base de datos.
* **Model:** contiene las entidades del sistema.
* **DTO:** permite la transferencia de información.
* **Config:** contiene las configuraciones del sistema y de seguridad.
* **Exception:** permite gestionar las excepciones del sistema.

### Portal del Alumno (`storefront`)

Aplicación desarrollada con HTML, CSS y JavaScript Vanilla que consume los servicios de la API REST mediante Fetch API.

Utiliza tokens JWT para autenticar al alumno y permitir el acceso a los recursos protegidos.

---

## Requisitos e instalación

Para ejecutar el proyecto de manera local es necesario contar con las siguientes herramientas instaladas:

1. **Java Development Kit (JDK 21):** [Descargar Eclipse Temurin JDK 21](https://adoptium.net/temurin/releases/?version=21)
2. **MySQL Server y MySQL Workbench:** [Descargar MySQL Installer](https://dev.mysql.com/downloads/installer/)
3. **IDE para Java (recomendado IntelliJ IDEA):** [Descargar IntelliJ IDEA](https://www.jetbrains.com/idea/download/)
4. **Editor para el frontend (recomendado Visual Studio Code con la extensión Live Server):** [Descargar VS Code](https://code.visualstudio.com/)
5. **Cliente API (Postman):** [Descargar Postman](https://www.postman.com/downloads/)
6. **Git:** [Descargar Git](https://git-scm.com/downloads)
7. **Cloudinary:** [Crear cuenta](https://cloudinary.com/) para utilizar las funciones de almacenamiento de imágenes.

No es necesario instalar Maven por separado, ya que el proyecto incluye Maven Wrapper.

---

## Pasos de configuración

### 1. Configuración del Backend (`panel_administrativo`)

1. Clona el repositorio desde GitHub.
2. Asegúrate de tener el servicio de **MySQL Server** activo en tu computadora.
3. Abre **IntelliJ IDEA**, selecciona **Open** y elige la carpeta `panel_administrativo`. También puedes utilizar Visual Studio Code.
4. Espera a que Maven descargue las dependencias del archivo `pom.xml`.
5. Abre MySQL Workbench y ejecuta la siguiente consulta:

```sql
CREATE DATABASE IF NOT EXISTS portal_nexus;
```

6. Dado que `application.properties` está excluido del repositorio por seguridad (`.gitignore`), crea una copia del archivo `application-example.properties` dentro de `panel_administrativo/src/main/resources/` y renómbrala a `application.properties`.

7. Configura el archivo con el siguiente contenido y reemplaza los valores de ejemplo por tus credenciales locales:

```properties
spring.application.name=PanelAdministrativo
server.port=8080

# Conexion a MySQL
spring.datasource.url=jdbc:mysql://localhost:3306/portal_nexus?createDatabaseIfNotExist=true&useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true
spring.datasource.username=root
spring.datasource.password=tu_contrasena_mysql
spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver

# Hibernate / JPA
spring.jpa.hibernate.ddl-auto=update
spring.jpa.show-sql=true
spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.MySQLDialect

# Configuracion JWT
jwt.secret=cambia-esta-clave-secreta-por-una-de-al-menos-32-caracteres
jwt.expiracion-ms=3600000

# Configuracion CORS para el Storefront
app.cors.allowed-origins=http://localhost:5500,http://127.0.0.1:5500

# Configuracion Cloudinary
cloudinary.cloud_name=tu_cloud_name
cloudinary.api_key=tu_api_key
cloudinary.api_secret=tu_api_secret
```

La clave JWT debe ser privada, segura y contener al menos 32 bytes. La duración configurada del token es de una hora.

Para las pruebas locales que no requieren subir imágenes, se pueden utilizar valores de ejemplo en Cloudinary. Para utilizar todas sus funcionalidades es necesario proporcionar credenciales válidas.

No se debe subir el archivo `application.properties` al repositorio, ya que contiene información privada.

### Variables de entorno

Como alternativa, se pueden configurar las propiedades mediante variables de entorno:

| Variable | Descripción |
|---|---|
| SPRING_DATASOURCE_URL | Dirección de la base de datos |
| SPRING_DATASOURCE_USERNAME | Usuario de MySQL |
| SPRING_DATASOURCE_PASSWORD | Contraseña de MySQL |
| JWT_SECRET | Clave secreta para firmar los tokens JWT |

---

### 2. Ejecución del Backend

Desde la terminal, entra a la carpeta del panel administrativo:

```bash
cd panel_administrativo
```

En Windows, ejecuta:

```powershell
.\mvnw.cmd spring-boot:run
```

En Linux o macOS:

```bash
./mvnw spring-boot:run
```

Al iniciar el proyecto, Hibernate crea las tablas necesarias y los inicializadores generan los datos de prueba del sistema.

El panel administrativo estará disponible en:

http://localhost:8080/login

Es necesario mantener el backend ejecutándose mientras se utiliza el portal del alumno o se realizan las pruebas en Postman.

---

### 3. Configuración y ejecución del Frontend (`storefront`)

1. Abre la carpeta `storefront` en Visual Studio Code.
2. Instala la extensión **Live Server**.
3. Busca el archivo `index.html`.
4. Da clic derecho sobre el archivo y selecciona **Open with Live Server**.

El portal del alumno estará disponible en:

http://localhost:5500

También se puede acceder mediante:

http://127.0.0.1:5500

La dirección base de la API REST se encuentra configurada en el archivo:

```text
storefront/js/config.js
```

Por defecto, utiliza la siguiente dirección:

```javascript
const API_BASE = 'http://localhost:8080';
```

El backend y el frontend deben estar ejecutándose al mismo tiempo.

---

## Puertos utilizados

| Servicio | Puerto |
|---|---|
| Backend y Panel Administrativo | 8080 |
| Portal del Alumno (Live Server) | 5500 |
| MySQL Server | 3306 |

---

## Credenciales de prueba

Al ejecutar el proyecto por primera vez, los inicializadores generan usuarios y datos de prueba para facilitar la validación del sistema.

### Administrador

| Correo | Contraseña |
|---|---|
| admin@nexus.edu | Admin123! |

### Alumnos

| Matrícula | Contraseña | Descripción |
|---|---|---|
| 0021000099 | 123456 | Alumno con pago aprobado e historial académico |
| 0021000100 | 123456 | Alumno con pago pendiente |
| 0021000101 | 123456 | Alumno de nuevo ingreso |

### Docentes

| Número de empleado | Contraseña |
|---|---|
| EMP-1001 | Docente123! |
| EMP-1002 | Docente123! |
| EMP-1003 | Docente123! |
| EMP-1004 | Docente123! |

Estas credenciales corresponden únicamente a los datos de prueba generados por los inicializadores y no deben utilizarse en un entorno de producción.

---

## Funcionalidades del sistema

### Panel Administrativo

* Inicio de sesión del administrador.
* Gestión de alumnos y docentes.
* Gestión de carreras y planes de estudio.
* Gestión de materias.
* Administración de grupos y horarios.
* Gestión de periodos escolares.
* Gestión de avisos.

### Portal del Alumno

* Inicio de sesión mediante JWT.
* Consulta del perfil.
* Consulta de pagos.
* Consulta de materias disponibles.
* Inscripción y baja de materias.
* Validación de seriación de materias.
* Validación de empalmes de horarios.
* Consulta del horario escolar.
* Consulta del historial académico.
* Cambio de contraseña.

---

## Pruebas de la API REST con Postman

El proyecto incluye una colección de Postman para comprobar el funcionamiento de los endpoints de la API REST.

**Colección:** [Portal Nexus - API REST](./Portal%20Nexus%20-%20API%20REST.postman_collection.json)

### Ejecución de las pruebas

1. Asegúrate de que MySQL Server esté activo.
2. Ejecuta el backend de Spring Boot.
3. Abre Postman.
4. Importa el archivo de la colección incluido en el repositorio.
5. Selecciona la colección **Portal Nexus - API REST**.
6. Selecciona la opción **Run collection**.
7. Verifica que estén seleccionadas todas las peticiones.
8. Configura una iteración y selecciona **Start run**.

### Variables de colección

| Variable | Descripción |
|---|---|
| base_url | Dirección base del backend |
| token | Token JWT obtenido al iniciar sesión |
| claseId | Identificador de la clase seleccionada |
| inscripcionId | Identificador de la inscripción creada |

La colección utiliza scripts post-response para almacenar automáticamente el token y los identificadores necesarios durante la ejecución de las peticiones.

### Pruebas de error

Además de las peticiones exitosas, se incluyen pruebas para comprobar el comportamiento de la API ante los siguientes errores:

| Código HTTP | Descripción |
|---|---|
| 401 Unauthorized | Petición sin autenticación |
| 403 Forbidden | Origen CORS no permitido |
| 404 Not Found | Recurso inexistente |
| 409 Conflict | Conflicto por seriación de materias |

Las pruebas deben ejecutarse en una base de datos local con los datos de prueba generados por los inicializadores, debido a que algunas peticiones crean y modifican inscripciones.

### Resultados de las pruebas

En la ejecución local realizada el 7 de diciembre de 2026 mediante Collection Runner se obtuvieron los siguientes resultados:

| Resultado | Cantidad |
|---|---|
| Peticiones ejecutadas | 15 |
| Pruebas aprobadas | 20 |
| Pruebas fallidas | 0 |
| Errores de ejecución | 0 |

## Estructura del proyecto

```text
ProyectoFinal_PlataformaEducativa/
│
├── panel_administrativo/
│   ├── .mvn/
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/
│   │   │   └── resources/
│   │   │       ├── static/
│   │   │       ├── templates/
│   │   │       └── application-example.properties
│   │   └── test/
│   ├── mvnw
│   ├── mvnw.cmd
│   ├── pom.xml
│   └── README.md
│
├── storefront/
│   ├── css/
│   ├── js/
│   │   ├── api.js
│   │   ├── auth.js
│   │   ├── carga.js
│   │   ├── config.js
│   │   ├── historial.js
│   │   ├── horario.js
│   │   └── pagos.js
│   │   └── theme.js
│   │ 
│   ├── index.html
│   ├── login.html
│   ├── inicio.html
│   ├── carga-academica.html
│   ├── horario.html
│   ├── historial.html
│   ├── ajustes.html
│   └── cambiar-contrasena.html
│
├── .gitignore
├── Portal Nexus - API REST.postman_collection.json
└── README.md
```

El código Java del backend se encuentra dentro del paquete `com.example.PanelAdministrativo`.

---

## Seguridad

El sistema utiliza Spring Security y JWT para proteger el acceso a los recursos de la API REST.

Las contraseñas se almacenan de manera segura mediante BCrypt.

El archivo `.gitignore` evita que las configuraciones locales que contienen credenciales de MySQL, JWT y Cloudinary sean versionadas en el repositorio.

El archivo `application-example.properties` funciona como plantilla de configuración para los integrantes del equipo.

---

## Documentación adicional

Para consultar información específica sobre la configuración y ejecución del backend, revisar el siguiente documento:

[README del Panel Administrativo](./panel_administrativo/README.md)

---

## Información del proyecto

* **Proyecto:** Portal Nexus — Plataforma Educativa.
* **Carrera:** Ingeniería en Software.
* **Institución:** Instituto Tecnológico de Sonora (ITSON).
