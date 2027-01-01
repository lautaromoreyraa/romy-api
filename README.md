# romy-api

API del catálogo de precios de **Librería y Mercería Romy** (Resistencia, desde 2003). El cliente entra desde la descripción del WhatsApp Business de Romy, consulta precios y envía un pedido; la librería lo confirma en el panel y recién ahí se cobra con Mercado Pago, porque Romy no lleva stock. Los precios salen de las listas de proveedores que Romy administra en el panel; productos, fotos y categorías también se cargan ahí.

Es un clon de [catalogo-api](https://github.com/lautaromoreyraa/catalogo-api) y comparte su historia. Lo propio de Romy es el nombre del servicio, la base local (`romy_dev` en el puerto 3308) y los datos de ejemplo de `dev-seed.sql`, con los mismos códigos que la planilla modelo. Su cliente es [romy-frontend](https://github.com/lautaromoreyraa/romy-frontend).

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
├── config/        CORS, reloj, ejecutores de fotos, listas y avisos
├── controller/    HTTP: recibe, delega en un service y devuelve
├── domain/        entidades JPA, en singular
├── dto/
│   ├── request/   lo que entra, siempre con Bean Validation
│   └── response/  lo que sale
├── exception/     excepciones propias y GlobalExceptionHandler
├── mapper/<área>/ interfaz + impl/ a mano: entidad → DTO, sin lógica
├── repository/    Spring Data y fragmento de persistencia por lotes
├── security/      JWT del panel, filtro de Cloudflare Access, SecurityConfig
└── service/<área>/ interfaz + impl/ con la lógica de negocio

src/main/resources/
├── application.yml          valores comunes, todo leído de variables
├── application-dev.yml      base local de docker-compose.yml
├── application-prod.yml     base de producción por variables
└── db/
    ├── migration/           V1…V18 de Flyway en SQL (salvo V14)
    └── dev-seed.sql         datos de ejemplo, sólo para desarrollo

src/main/java/db/migration/      V14, en Java: armoniza los nombres de los productos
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
    FE -- POST /api/pedidos --> C
    S -- preferencia y consulta de pagos --> MP[Mercado Pago]
    MP -- POST /api/webhooks/mercadopago firmado --> C
    S -- aviso después del commit --> TG[Telegram de la librería]
```

**Flujo de una lectura pública:** `ProductController` → `ProductService` (filtra productos y variantes inactivos) → `ProductRepository` → `ProductMapper` → JSON.

**Flujo de una escritura del panel:** el pedido pasa primero por `AccessJwtFilter` (si `ACCESS_JWT_MODE=enforce`, exige el token de Cloudflare Access) y después por `JwtAuthenticationFilter` (token propio del login). El service valida y persiste; los errores salen siempre con el mismo `ErrorResponse`.

**Flujo de un pedido:** `POST /api/pedidos` exige el token de Turnstile y pasa por el límite por IP (`LimiteDePedidosService`) y por Turnstile (`service/verificacionHumana`, la misma que usa el login) antes de validar nada. Las llamadas a Cloudflare y a Mercado Pago corren fuera de toda transacción, para no retener conexiones de la base mientras esperan. `PedidoService` pone los precios del servidor (precio base más variantes), normaliza el celular y exige que sea un celular argentino real según libphonenumber, sin números de relleno como seis dígitos iguales o una escalera de seis al final (`util/TelefonoUtil`), exige con envío las coordenadas de la dirección elegida dentro del Gran Resistencia (`util/ZonaDeEnvioUtil`) y guarda el pedido en `NUEVO`; `AvisoService` avisa por Telegram después del commit, sin teléfono, dirección ni nota: texto plano sin vista previa de enlaces, con el número, el nombre en una sola línea y si retira o va con envío, una línea por producto, el total y el enlace al pedido en el panel («Ver y confirmar» en el nuevo, «Ver el pedido» en el pagado); un pedido largo se recorta por debajo del límite de Telegram con «y N productos más» (`util/MensajeDeTelegramUtil`). Desde el panel, confirmar baja cantidades, suma el envío y crea la preferencia de Checkout Pro (`service/mercadoPago`), que vence a las 24 h y excluye los medios en efectivo. Confirmar exige `MP_ACCESS_TOKEN` y `MP_WEBHOOK_SECRET`. El webhook de Mercado Pago se acepta sólo con la firma `x-signature` válida y reciente (`util/FirmaDeMercadoPagoUtil`); después se vuelve a consultar el pago y el pedido pasa a `PAGADO` sólo si está aprobado y el monto, la moneda y el estado coinciden. Cada pago aprobado se guarda una vez (`pago_de_mercado_pago`), porque Mercado Pago repite los avisos. Una tarea programada pasa a `VENCIDO` cada hora los confirmados que no se pagaron. `pedido.version` (`@Version`) evita que dos cambios simultáneos se pisen: el segundo da 409.

```mermaid
stateDiagram-v2
    [*] --> NUEVO
    NUEVO --> CONFIRMADO: confirmar
    NUEVO --> RECHAZADO: rechazar
    CONFIRMADO --> PAGADO: webhook aprobado
    CONFIRMADO --> RECHAZADO: rechazar
    CONFIRMADO --> VENCIDO: 24 h sin pagar
    PAGADO --> ENTREGADO: entregar
```

### Modelo

```mermaid
erDiagram
    business_config ||--o{ category : "un negocio"
    category ||--o{ product : agrupa
    product ||--o{ product_variant : "agregados opcionales"
    proveedor ||--o{ product : suministra
    proveedor ||--o{ articulo_de_proveedor : lista
    proveedor ||--o{ importacion_de_lista : importaciones
    business_config { string name; string logo_url; string whatsapp_number; string currency; string direccion; string localidad; string provincia; string horarios; datetime precios_actualizados_en; decimal margen_porcentaje }
    category { string name; int sort_order; bool active }
    product { bigint proveedor_id; string code; string name; string description; string image_url; decimal price; decimal costo; bool precio_editado_a_mano; bigint version; bool active; bool sin_stock }
    product_variant { string name; decimal price; bool active }
    proveedor { bigint id; string nombre; string url_de_planilla; string url_de_fotos; datetime creado_en }
    articulo_de_proveedor { bigint id; bigint proveedor_id; string codigo; string descripcion; string ean; decimal precio_con_iva }
    importacion_de_lista { bigint id; bigint proveedor_id; string estado; datetime iniciada_en; datetime terminada_en }
    pedido ||--|{ linea_de_pedido : "precios congelados"
    pedido { string id_publico; string estado; bigint version; string telefono; decimal costo_de_envio; decimal total; string link_de_pago }
    linea_de_pedido { bigint producto_id; string nombre; decimal precio_unitario; int cantidad }
    pago_de_mercado_pago { string pago_id; bigint pedido_numero; decimal monto; bool coincide }
```

`product.sin_stock` es un sí o no que Romy marca a mano: el producto sigue en el catálogo, pero no se puede pedir. `product.costo` guarda el costo con IVA recibido de la planilla o de la lista del proveedor; sobre ese costo se aplica el margen para calcular `product.price`, salvo cuando `product.precio_editado_a_mano` está en verdadero porque Romy fijó el precio a mano en el panel. `product.version` (`@Version`) evita que dos ediciones simultáneas o una edición frente a una actualización de precios se pisen: editar con una versión anterior da 409. Las líneas del pedido copian nombre y precio, así que no cambian si después cambia el producto o se lo borra.

`product.price` es el precio base. Las variantes son opcionales y se suman al precio base cuando el cliente las elige.

## Endpoints

### Públicos

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/config` | datos públicos del negocio: dirección, localidad, provincia, horarios y fecha de la última actualización de precios (sin el margen) |
| GET | `/api/categories` | categorías activas, ordenadas |
| GET | `/api/products` | productos activos con sus variantes activas, sin el código del proveedor; filtro opcional `?categoryId=` |
| GET | `/api/products/{id}` | detalle; 404 si no existe o está inactivo |
| POST | `/api/pedidos` | crea un pedido en `NUEVO` → 201 `{numero, idPublico, total}`; 400 sin token de Turnstile, 403 si Turnstile lo rechaza, 429 pasado el límite, 400 con `fieldErrors` si el celular o la dirección no sirven (con envío, la dirección lleva `latitud` y `longitud` dentro del Gran Resistencia) o con el nombre del producto si está sin stock |
| GET | `/api/pedidos/{idPublico}` | estado, líneas (sin el código del proveedor) y total, más el link de pago si está confirmado y dentro de las 24 h; sin datos del cliente |
| POST | `/api/webhooks/mercadopago` | aviso de Mercado Pago (`?data.id=&type=`, headers `x-signature` y `x-request-id`); 401 con firma inválida |
| GET | `/actuator/health` | `UP` o `DOWN`, sin detalles |

### Panel

Todos piden `Authorization: Bearer <token>`, salvo el login.

| Método | Ruta | Descripción |
|---|---|---|
| POST | `/api/admin/login` | `{username, password, turnstileToken, recordar}` → `{token, expiresAt}` |
| GET | `/api/admin/business-config` | datos del negocio y margen; moneda fija ARS |
| PUT | `/api/admin/business-config` | actualiza parcialmente los datos del negocio (nombre, logo, WhatsApp, dirección, localidad, provincia y horarios); campo ausente = sin cambio |
| PUT | `/api/admin/business-config/margen` | `{margenPorcentaje}` de 0 a 500; cambia el margen y recalcula los precios si cambió |
| POST | `/api/admin/imagenes/firma` | `{cloudName, apiKey, timestamp, carpeta, firma, formatosPermitidos}` para subir fotos (sólo jpg, png y webp) a Cloudinary; 503 si no está configurado |
| GET · POST | `/api/admin/categories` | lista todas (activas e inactivas) · crea |
| PUT · DELETE | `/api/admin/categories/{id}` | actualiza · borra (409 si tiene productos) |
| GET · POST | `/api/admin/products` | lista todos con todas sus variantes · crea con sus variantes |
| PUT · DELETE | `/api/admin/products/{id}` | actualiza y reconcilia variantes (con `version`; cambiar el precio marca `precioEditadoAMano`) · borra en cascada |
| PUT | `/api/admin/products/{id}/sin-stock` | `{sinStock}`: cambia sólo ese dato |
| POST | `/api/admin/products/{id}/precio-calculado` | vuelve al precio calculado desde `costo` y el margen vigente (`precioEditadoAMano = false`); 400 si no tiene costo o supera el máximo |
| GET, POST | `/api/admin/proveedores` | lista por nombre o crea con `nombre` obligatorio y dos URL HTTPS opcionales (`urlDePlanilla` y `urlDeFotos`) |
| PUT | `/api/admin/proveedores/{id}` | edita el nombre y las URL |
| POST | `/api/admin/lista-del-proveedor` | recibe `archivo` y `proveedorId` como multipart |
| GET | `/api/admin/lista-del-proveedor/importaciones/ultima?proveedorId=` | última importación del proveedor |
| GET | `/api/admin/lista-del-proveedor?proveedorId=&buscar=&pagina=&tamanio=` | artículos y estado de carga del proveedor |
| POST | `/api/admin/lista-del-proveedor/cargar` | crea productos con `proveedorId`, `codigos` y `categoryId` |
| POST | `/api/admin/precios/sincronizar` | acepta `?proveedorId=` o procesa todas las planillas configuradas |
| GET | `/api/admin/pedidos` | hasta 200 pedidos, con los nuevos y los pagados primero y por número descendente dentro de cada grupo; filtro opcional `?estado=` |
| GET | `/api/admin/pedidos/{numero}` | detalle con los datos del cliente y la historia de estados |
| POST | `/api/admin/pedidos/{numero}/confirmar` | `{lineas: [{lineaId, cantidad}], costoDeEnvio}`: crea el link de pago; 409 si no está nuevo, si falta Mercado Pago o si el pedido cambió mientras se confirmaba, 502 si Mercado Pago falla |
| POST | `/api/admin/pedidos/{numero}/rechazar` · `/entregar` | cambia el estado; 409 si la transición no corresponde |

**Proveedores.** Cada fila de `proveedor` tiene nombre único y dos URL HTTPS opcionales. Todo producto, artículo e importación pertenece a un proveedor (`proveedor_id` obligatorio). Las claves únicas son `(proveedor_id, codigo)` en `articulo_de_proveedor` y `(proveedor_id, code)` en `product`. El panel recibe `proveedorId` al crear o editar y devuelve también `proveedorNombre`, `version`, `costo` y `precioEditadoAMano`. Si se omite el proveedor, cualquier producto (con o sin código) queda asignado al proveedor principal (`1`). El catálogo público omite estos datos.

**Precios desde una planilla.** El CSV lleva columnas `Código` y `Precio` (costo mayorista con IVA). Guarda `costo` en cada producto del proveedor cuyo código coincide y calcula `price` aplicando `business_config.margen_porcentaje`, respetando los productos con `precio_editado_a_mano` (a los que sólo les actualiza el costo) y actualizando `precios_actualizados_en` cuando cambia algún precio. Acepta montos como `$ 1.234,50` o `1,234.50`. Al vencer la vigencia (`PRECIOS_PLANILLA_VIGENCIA`), el catálogo dispara la sincronización en segundo plano sin hacer esperar la consulta pública. La sincronización manual toma el bloqueo y descarga las planillas fuera de toda transacción, abriendo una transacción corta por proveedor sólo para aplicar los cambios. El panel recibe una lista de resultados con `proveedorId`, `nombre`, `actualizados`, `sinCambios`, `codigosSinProducto`, `filasInvalidas` y `error`. En la sincronización conjunta, si una planilla falla se registra el error y se continúa con las demás.

**Lista del proveedor.** Romy recibe de su proveedor la lista de precios en Excel (`.xls` o `.xlsx`, hasta 10 MB). `POST /api/admin/lista-del-proveedor` responde 202 con una importación (tabla `importacion_de_lista`) y la procesa en un hilo aparte, de a una importación vigente por vez; `GET /api/admin/lista-del-proveedor/importaciones/ultima` dice cómo terminó. Una carga vencida se interrumpe y deja paso a otra; al arrancar la API marca como fallida la que haya quedado a medias. La importación lee la lista con Apache POI (`util/ListaDelProveedorUtil`: busca la fila de títulos con «Código» y «Precio c/ IVA», y numera las filas inválidas como las muestra Excel), reemplaza solo los artículos de ese proveedor y, en la misma transacción, actualiza `costo` y le pone el precio público a cada producto del mismo proveedor cuyo `code` está en la lista (respetando los que tienen `precio_editado_a_mano`). El precio público es el precio con IVA más `business_config.margen_porcentaje`, redondeado al peso (`util/PrecioPublicoUtil`); el margen se edita en el panel, no sale en `GET /api/config` y, al cambiarlo, se recalcula cada producto con `costo` que no tenga `precio_editado_a_mano` (rechazando con 400 si algún precio supera el máximo). Procesar una lista o cambiar el margen registra `business_config.precios_actualizados_en`, la fecha que el catálogo muestra al pie. `GET /api/admin/lista-del-proveedor` busca en la lista por palabras de la descripción o por código o código de barras exactos, paginado, y marca lo que ya está cargado; `POST /api/admin/lista-del-proveedor/cargar` crea productos con los códigos elegidos en una categoría.

**Fotos del proveedor.** Al cargar artículos desde la lista, `service/foto` copia a Cloudinary la foto pública de cada producto nuevo, una sola vez: le pide a Cloudinary, con una subida firmada, que la traiga de la ficha del proveedor, y le pone la dirección al producto si sigue sin foto. Corre de a una foto por vez en un hilo aparte, así que la respuesta no espera; la cola vive en memoria. Sin URL de fotos del proveedor o sin las variables de Cloudinary, no se encola nada.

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
| `APP_CORS_ALLOWED_ORIGINS` | orígenes del frontend, separados por coma; para `/api/admin/**` sólo se habilitan los orígenes cuyo host empieza con `administracion.` |
| `JWT_SECRET` | firma del token del panel. **Obligatoria** |
| `JWT_EXPIRATION_HOURS` | vencimiento del token; default 8 |
| `JWT_DIAS_AL_RECORDAR` | vencimiento del token con «Recordar este dispositivo»; default 30 |
| `TURNSTILE_SECRET_KEY` | clave secreta del widget de Turnstile. **Obligatoria**; en `dev` va la de prueba de Cloudflare, que siempre aprueba |
| `TURNSTILE_HOSTNAMES` | nombres de host permitidos para Turnstile, separados por coma; default `localhost` |
| `LOGIN_INTENTOS_MAXIMOS`, `LOGIN_BLOQUEO` | fallos de clave por IP antes del bloqueo y cuánto dura |
| `ADMIN_USERNAME`, `ADMIN_PASSWORD_HASH` | credenciales del panel. **Obligatorias** |
| `ACCESS_JWT_MODE` | `off` (default), `report` o `enforce` |
| `ACCESS_TEAM_DOMAIN`, `ACCESS_AUDIENCE` | equipo y aplicación de Cloudflare Access |
| `PRECIOS_PLANILLA_URL` | planilla de Google publicada como CSV (sólo `https://`). Si está configurada y el proveedor principal no tiene URL propia al arrancar, se copia una sola vez a ese proveedor |
| `PRECIOS_PLANILLA_VIGENCIA` | cada cuánto el catálogo vuelve a leer la planilla; default `5m` |
| `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET` | cuenta de Cloudinary para las fotos del proveedor. Vacías, no se copian fotos |
| `CLOUDINARY_CARPETA` | carpeta de las fotos en Cloudinary; default `romy` |
| `MP_ACCESS_TOKEN` | access token de la aplicación de Mercado Pago de la librería. Vacío, no se puede confirmar un pedido |
| `MP_WEBHOOK_SECRET` | clave secreta de los webhooks de Mercado Pago. Vacía, todo aviso da 401 y no se puede confirmar un pedido |
| `TELEGRAM_BOT_TOKEN`, `TELEGRAM_CHAT_ID` | bot y chat que reciben los avisos de pedidos. Vacíos, no se avisa |
| `APP_SITIO_URL`, `APP_PANEL_URL`, `APP_API_URL` | direcciones públicas del sitio (vuelta de Mercado Pago), del panel (enlace del aviso) y de la API (webhook) |

`.env.example` muestra la forma; el `.env` local lo carga `spring-dotenv` y nunca se versiona. El hash de la contraseña se genera en la máquina, sin mandarla a ningún sitio:

```bash
./mvnw test -Dtest=PasswordHashGeneratorTool -Dpassword=tu-contraseña
```

## Correr en local

Requisitos: Java 21 y un motor de contenedores (Podman o Docker).

```bash
docker compose up -d          # MySQL 9 en 127.0.0.1:3308
cp .env.example .env          # completar JWT_SECRET y ADMIN_PASSWORD_HASH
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
