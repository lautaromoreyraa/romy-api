# romy-api

API del catálogo de precios de **Librería y Mercería Romy** (Resistencia, desde 2003). El cliente entra desde la descripción del WhatsApp Business de Romy, consulta precios y manda una lista por WhatsApp. Los precios salen de una planilla de Google que Romy actualiza; productos, fotos y categorías se cargan en el panel.

Es un clon de [catalogo-api](https://github.com/lautaromoreyraa/catalogo-api) y comparte su historia: todo lo que sigue describe la plantilla, que este repo usa sin cambios de código. Lo propio de Romy es el nombre del servicio, la base local (`romy_dev` en el puerto 3308) y los datos de ejemplo de `dev-seed.sql`, con los mismos códigos que la planilla modelo. Su cliente es [romy-frontend](https://github.com/lautaromoreyraa/romy-frontend).

## Stack

| Pieza | Elección |
|---|---|
| Lenguaje y framework | Java 21, Spring Boot 4.1, Maven Wrapper |
| Base | MySQL 9; Flyway es el único dueño del esquema (`ddl-auto: none`) |
| Seguridad | JWT propio (HS256) para el panel, Cloudflare Turnstile y límite de intentos en el login; Cloudflare Access opcional |
| Tests | JUnit 5, Mockito, Testcontainers (MySQL 9), ArchUnit |
| Despliegue | Imagen de dos etapas (`Dockerfile`), Railway con `.railway/railway.ts` |

## Estructura

```
src/main/java/com/catalogo/api/
├── config/        CORS
├── controller/    HTTP: recibe, delega en un service y devuelve
├── domain/        entidades JPA, en singular
├── dto/
│   ├── request/   lo que entra, siempre con Bean Validation
│   └── response/  lo que sale
├── exception/     excepciones propias y GlobalExceptionHandler
├── mapper/<área>/ interfaz + impl/ a mano: entidad → DTO, sin lógica
├── repository/    Spring Data, sin lógica
├── security/      JWT del panel, filtro de Cloudflare Access, SecurityConfig
└── service/<área>/ interfaz + impl/ con la lógica de negocio

src/main/resources/
├── application.yml          valores comunes, todo leído de variables
├── application-dev.yml      base local de docker-compose.yml
├── application-prod.yml     base de producción por variables
└── db/
    ├── migration/           V1…V6 de Flyway
    └── dev-seed.sql         datos de ejemplo, sólo para desarrollo

src/test/java/com/catalogo/api/  espeja main, más fixture/ y las reglas de ArchUnit
.railway/                        configuración del servicio en Railway y el SDK que la evalúa
.github/workflows/               verificación de cada PR
```

### Taxonomía

- **Interfaz + implementación** en `service/` y `mapper/`, siempre: `service/product/ProductService.java` y `service/product/impl/ProductServiceImpl.java`. Los controllers dependen de la interfaz. Un área nueva se agrega copiando el patrón.
- **Un DTO por dirección.** `ProductRequest` es lo que se escribe; `ProductResponse` y `AdminProductResponse` son dos lecturas distintas del mismo dominio (la pública sólo muestra lo activo).
- **Los mappers no deciden.** Arman el DTO; si un producto se excluye del listado lo decide el service.
- **Las reglas se cumplen con tests.** `ReglasDeCapasTest`, `ReglasDeNombresTest` y `ReglasDeConfiguracionTest` (ArchUnit) rompen el build si un controller toca un repository, si una clase lleva un sufijo que no corresponde, si `ddl-auto` deja de ser `none`, si `open-in-view` se enciende, si la zona no es UTC o si un secreto tiene default.

## Arquitectura

API REST en capas, sin estado de sesión. Dos superficies: la pública, de sólo lectura, y la del panel, protegida.

```mermaid
flowchart LR
    V[Visitante] --> FE[catalogo-frontend]
    A[Dueño] --> FE
    FE -- GET /api/config, /categories, /products --> C[controller]
    FE -- Bearer JWT /api/admin/** --> F[AccessJwtFilter + JwtAuthenticationFilter]
    F --> C
    C --> S[service]
    S --> M[mapper]
    S --> R[repository]
    R --> DB[(MySQL)]
    FE -- wa.me con el pedido --> W[WhatsApp del negocio]
```

**Flujo de una lectura pública:** `ProductController` → `ProductService` (filtra productos y variantes inactivos) → `ProductRepository` → `ProductMapper` → JSON.

**Flujo de una escritura del panel:** el pedido pasa primero por `AccessJwtFilter` (si `ACCESS_JWT_MODE=enforce`, exige el token de Cloudflare Access) y después por `JwtAuthenticationFilter` (token propio del login). El service valida y persiste; los errores salen siempre con el mismo `ErrorResponse`.

**El pedido no se persiste.** El carrito y el mensaje de WhatsApp los arma el frontend.

### Modelo

```mermaid
erDiagram
    business_config ||--o{ category : "un negocio"
    category ||--o{ product : agrupa
    product ||--o{ product_variant : "agregados opcionales"
    business_config { string name; string logo_url; string whatsapp_number; string currency }
    category { string name; int sort_order; bool active }
    product { string code; string name; string description; string image_url; decimal price; bool active }
    product_variant { string name; decimal price; bool active }
```

`product.price` es el precio base. Las variantes son opcionales y se suman al precio base cuando el cliente las elige.

## Endpoints

### Públicos

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/config` | datos del negocio |
| GET | `/api/categories` | categorías activas, ordenadas |
| GET | `/api/products` | productos activos con sus variantes activas; filtro opcional `?categoryId=` |
| GET | `/api/products/{id}` | detalle; 404 si no existe o está inactivo |
| GET | `/actuator/health` | `UP` o `DOWN`, sin detalles |

### Panel

Todos piden `Authorization: Bearer <token>`, salvo el login.

| Método | Ruta | Descripción |
|---|---|---|
| POST | `/api/admin/login` | `{username, password}` → `{token, expiresAt}` |
| PUT | `/api/admin/business-config` | actualiza los datos del negocio |
| GET · POST | `/api/admin/categories` | lista todas (activas e inactivas) · crea |
| PUT · DELETE | `/api/admin/categories/{id}` | actualiza · borra (409 si tiene productos) |
| GET · POST | `/api/admin/products` | lista todos con todas sus variantes · crea con sus variantes |
| PUT · DELETE | `/api/admin/products/{id}` | actualiza y reconcilia variantes · borra en cascada |
| POST | `/api/admin/precios/sincronizar` | trae los precios de la planilla y devuelve qué cambió |

**Precios desde una planilla.** Cada producto puede tener un `code` único (sin distinguir mayúsculas). Si `PRECIOS_PLANILLA_URL` apunta a una planilla de Google publicada como CSV, con columnas `Código` y `Precio` (las demás se ignoran), `service/precio` la descarga, la interpreta entera y recién entonces pisa el precio base de cada producto cuyo código aparece; las variantes no se tocan. Los precios se leen como los escribe una planilla en es-AR (`$ 1.234,50`) o en en-US (`1,234.50`). El catálogo público vuelve a leerla cuando venció la vigencia y, si Google no responde, sigue con los precios de la base. El panel la fuerza con `POST /api/admin/precios/sincronizar`, que devuelve los precios actualizados y sin cambios, los códigos que no tiene ningún producto y las filas para revisar. La descarga sigue redirecciones y tiene tope de 5 segundos y 2 MB.

**Lista del proveedor.** Romy recibe de su proveedor la lista de precios en Excel (`.xls` o `.xlsx`, hasta 10 MB). `POST /api/admin/lista-del-proveedor` responde 202 con una importación (tabla `importacion_de_lista`) y la procesa en un hilo aparte, de a una por vez; `GET /api/admin/lista-del-proveedor/importaciones/ultima` dice cómo terminó, y al arrancar la API marca como fallida la que haya quedado a medias. La importación lee la lista con Apache POI (`util/ListaDelProveedorUtil`: busca la fila de títulos con «Código» y «Precio c/ IVA», y numera las filas inválidas como las muestra Excel), reemplaza la tabla `articulo_de_proveedor` entera y, en la misma transacción, le pone el precio público a cada producto cuyo `code` está en la lista. El precio público es el precio con IVA más `business_config.margen_porcentaje`, redondeado al peso (`util/PrecioPublicoUtil`); el margen se edita en el panel, no sale en `GET /api/config` y, al cambiarlo, se recalculan los productos de la lista. `GET /api/admin/lista-del-proveedor` busca en la lista por palabras de la descripción o por código o código de barras exactos, paginado, y marca lo que ya está cargado; `POST /api/admin/lista-del-proveedor/cargar` crea productos con los códigos elegidos en una categoría.

**Fotos del proveedor.** Al cargar artículos desde la lista, `service/foto` copia a Cloudinary la foto pública de cada producto nuevo, una sola vez: le pide a Cloudinary, con una subida firmada, que la traiga de la ficha del proveedor, y le pone la dirección al producto si sigue sin foto. Corre de a una foto por vez en un hilo aparte, así que la respuesta no espera; la cola vive en memoria. Sin las variables de Cloudinary, no se encola nada.

**Reconciliación de variantes.** `PUT /api/admin/products/{id}` recibe la lista completa deseada: una variante con `id` existente se actualiza en el lugar, una con `id: null` se crea y una que estaba en la base pero no vino se borra.

**Autenticación.** Un único administrador por despliegue, sin tabla de usuarios: `ADMIN_USERNAME` y `ADMIN_PASSWORD_HASH` (bcrypt). El token viaja en un header y no en una cookie, porque frontend y API viven en orígenes distintos. Credenciales inválidas y token faltante dan el mismo 401. El login, en este orden: `LimiteDeIntentosService` rechaza con 429 una IP con demasiados fallos recientes (la IP sale de `CF-Connecting-IP`, porque la API sólo se publica detrás de Cloudflare); `VerificacionHumanaService` valida el token de Turnstile contra Cloudflare y rechaza con 403; recién ahí se compara la clave. Con `recordar: true` el token dura días en vez de horas, para la opción «Recordar este dispositivo» del panel.

## Configuración

Todo se lee de variables. Los secretos no tienen default: sin ellos la aplicación no arranca.

| Variable | Uso |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `dev` (default) o `prod` |
| `PORT` | puerto HTTP; default `8080` |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | base de producción (perfil `prod`) |
| `DB_POOL_MAX`, `DB_POOL_MIN` | tamaño del pool de Hikari; default 5 y 1 |
| `APP_CORS_ALLOWED_ORIGINS` | orígenes del frontend, separados por coma |
| `JWT_SECRET` | firma del token del panel. **Obligatoria** |
| `JWT_EXPIRATION_HOURS` | vencimiento del token; default 8 |
| `JWT_DIAS_AL_RECORDAR` | vencimiento del token con «Recordar este dispositivo»; default 30 |
| `TURNSTILE_SECRET_KEY` | clave secreta del widget de Turnstile. **Obligatoria**; en `dev` va la de prueba de Cloudflare, que siempre aprueba |
| `LOGIN_INTENTOS_MAXIMOS`, `LOGIN_BLOQUEO` | fallos de clave por IP antes del bloqueo y cuánto dura |
| `ADMIN_USERNAME`, `ADMIN_PASSWORD_HASH` | credenciales del panel. **Obligatorias** |
| `ACCESS_JWT_MODE` | `off` (default), `report` o `enforce` |
| `ACCESS_TEAM_DOMAIN`, `ACCESS_AUDIENCE` | equipo y aplicación de Cloudflare Access |
| `PRECIOS_PLANILLA_URL` | planilla de Google publicada como CSV (sólo `https://`). Vacía, no hay sincronización |
| `PRECIOS_PLANILLA_VIGENCIA` | cada cuánto el catálogo vuelve a leer la planilla; default `5m` |
| `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET` | cuenta de Cloudinary para las fotos del proveedor. Vacías, no se copian fotos |
| `CLOUDINARY_CARPETA` | carpeta de las fotos en Cloudinary; default `romy` |

`.env.example` muestra la forma; el `.env` local lo carga `spring-dotenv` y nunca se versiona. El hash de la contraseña se genera en la máquina, sin mandarla a ningún sitio:

```bash
./mvnw test -Dtest=PasswordHashGeneratorTool -Dpassword=tu-contraseña
```

## Correr en local

Requisitos: Java 21 y un motor de contenedores (Podman o Docker).

```bash
docker compose up -d          # MySQL 9 en 127.0.0.1:3308
cp .env.example .env          # completar JWT_SECRET y ADMIN_*
./mvnw spring-boot:run        # API en http://localhost:8080
```

Datos de ejemplo:

```bash
docker exec -i romy-api-mysql mysql --default-character-set=utf8mb4 \
  -uromy -promy romy_dev < src/main/resources/db/dev-seed.sql
```

## Tests

```bash
./mvnw verify
```

Los tests de controller y de service usan Mockito. Los que levantan el contexto entero arrancan su propio MySQL 9 con Testcontainers, así que no dependen de la base local ni del `.env`.

Cada PR corre en GitHub Actions: `./mvnw verify`, Gitleaks sobre los commits, Trivy sobre las dependencias de Maven y `pnpm audit` sobre el SDK de Railway.

## Despliegue

La imagen se construye con el `Dockerfile` de dos etapas: compila con Maven, separa el jar en las capas de Spring Boot y corre con un usuario sin privilegios (UID 10001), Temurin 21 fijado y un techo de memoria explícito.

En Railway, `.railway/railway.ts` declara el servicio: builder Dockerfile, sonda en `/actuator/health` y la API dormida cuando no recibe pedidos. Se aplica con:

```bash
cd .railway && pnpm install --frozen-lockfile && railway config apply
```

## Crear un catálogo para un negocio nuevo

Cada negocio es un repo propio que comparte la historia de la plantilla, para poder traer sus mejoras después:

```bash
git clone https://github.com/lautaromoreyraa/catalogo-api.git <negocio>-api
cd <negocio>-api
git remote rename origin plantilla
git remote add origin https://github.com/lautaromoreyraa/<negocio>-api.git
git push -u origin main develop
```

En el clon se cambian el nombre del servicio en `.railway/railway.ts` y en `pom.xml`, y el negocio se carga en `business_config` y desde el panel. Para traer una mejora de la plantilla: `git fetch plantilla && git merge plantilla/main` en una rama `feature/`.
