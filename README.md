# BCK-OBRIQ-MOV

API móvil de Obriq, con despliegue propio. Usa Java 25, Spring Boot 4.2.0, Spring Security OAuth2 Resource Server, Spring Data JPA, Hibernate y PostgreSQL.

## Inicio de sesión

`POST /api/movil/login` con `Content-Type: application/json`.

```json
{
  "usuario": "supervisor.prueba",
  "contrasena": "contraseña-de-prueba"
}
```

Una cuenta en estado `activo`, de una empresa activa y con una contraseña definitiva válida recibe `200 OK`.

```json
{
  "accessToken": "<JWT firmado>",
  "tokenType": "Bearer",
  "expiresIn": 86400
}
```

El token se firma con RS256 y `exp` se fija 24 horas después de `iat`. El identificador de `acceso.usuario` se envía como texto en `sub`. La audiencia es `bck-obriq-mov` y `amr` indica autenticación por contraseña. La API verifica la firma, el emisor, la audiencia y el vencimiento de los tokens Bearer. El login funciona sin cookies ni sesión web y devuelve `Cache-Control: no-store`.

| HTTP | Respuesta |
| --- | --- |
| 400 | `{"codigo":"SOLICITUD_INVALIDA"}` para JSON inválido o campos vacíos, de tipo incorrecto o fuera del límite. |
| 401 | `{"codigo":"CREDENCIALES_INVALIDAS"}` para usuario o contraseña incorrectos, cuenta sin activar o inactiva, o empresa inactiva. |
| 415 | Tipo de contenido incompatible. |

El servicio busca el nombre de usuario tal como está registrado. Admite hasta 254 caracteres en `usuario` y 1024 en `contrasena`. Verifica el mismo formato `{argon2id}$argon2id$…` que usa BCK-OBRIQ.

El endpoint es un login propio de la app. Spring Security utiliza el soporte OAuth2 Resource Server para validar JWT Bearer. Para producción queda pendiente decidir si se requiere un proveedor OAuth2/OIDC con Authorization Code y PKCE.

## Configuración

Provisiona un usuario PostgreSQL dedicado con `USAGE` en los esquemas `acceso` y `catalogos` y `SELECT` en `acceso.usuario` y `catalogos.empresa`. Hibernate valida las columnas utilizadas al arrancar. La aplicación usa conexiones de solo lectura y un pool independiente.

| Variable | Uso |
| --- | --- |
| `OBRIQ_MOV_DB_URL` | URL JDBC de PostgreSQL, por ejemplo `jdbc:postgresql://localhost:5432/obriq`. |
| `OBRIQ_MOV_DB_USER` | Usuario de base de datos de la API móvil. |
| `OBRIQ_MOV_DB_PASSWORD` | Contraseña del usuario de base de datos. |
| `OBRIQ_MOV_DB_POOL_MAX` | Máximo de conexiones del pool. El valor predeterminado es `5`. |
| `OBRIQ_MOV_JWT_PRIVATE_KEY` | Recurso que apunta a la clave privada RSA en PEM PKCS#8. El valor predeterminado es `file:./secrets/jwt-private.pem`. |
| `OBRIQ_MOV_JWT_ISSUER` | Identificador del emisor. El valor predeterminado es `bck-obriq-mov`. |
| `OBRIQ_MOV_PORT` | Puerto HTTP. El valor predeterminado es `8081`. |

Para desarrollo, genera una clave local desde la carpeta del proyecto con OpenSSL.

```powershell
New-Item -ItemType Directory -Path secrets -Force | Out-Null
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out secrets/jwt-private.pem
```

Con las variables de base de datos definidas, compila y arranca con Java 25.

```powershell
.\mvnw.cmd clean verify
java -jar target/bck-obriq-mov.jar
```

Comprueba el servicio con `GET http://localhost:8081/actuator/health`.

### Contenedor

```powershell
docker build -t bck-obriq-mov:0.1.0 .
$clave = (Resolve-Path .\secrets\jwt-private.pem).Path
docker run --name bck-obriq-mov --env-file mov.env -e OBRIQ_MOV_JWT_PRIVATE_KEY=file:/run/secrets/jwt-private.pem --mount "type=bind,source=$clave,target=/run/secrets/jwt-private.pem,readonly" -p 127.0.0.1:8081:8081 bck-obriq-mov:0.1.0
```

El archivo local `mov.env` debe definir las variables de base de datos. Si PostgreSQL se expone desde el equipo anfitrión de Docker Desktop, usa `host.docker.internal` en la URL JDBC. Monta la clave con permisos de lectura para el usuario del contenedor (UID 10001), mantenla entre réplicas del mismo entorno y publica la API detrás de HTTPS.

## Decisiones para producción

- Confirmar si móvil requiere el segundo factor de la web y si todas las cuentas activas pueden iniciar sesión o se restringe el acceso por rol.
- Definir renovación y revocación. Esta versión emite un token de 24 horas al iniciar sesión. La desactivación de la cuenta impide nuevos tokens y el vencimiento limita la vigencia de los ya emitidos.
- Definir el emisor, la rotación de claves y los límites de intentos de login en el punto de entrada. La autenticación de PowerSync se definirá al integrar ese servicio.
