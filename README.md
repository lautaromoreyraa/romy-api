# catalogo-api

Backend de una plantilla reusable de catálogo online con pedidos por WhatsApp. Sin pasarela de pagos: el cliente arma su pedido y lo envía por WhatsApp; el cobro lo gestiona el dueño del negocio por fuera de la app.

Este repo es agnóstico del rubro: todo lo específico de un negocio (nombre, logo, WhatsApp, colores, catálogo) vive en la base de datos, nunca en el código. Ver [catalogo-frontend](../catalogo-frontend) para el cliente web.

## Stack

- Java 21, Spring Boot 3.5, Maven (con Maven Wrapper, no hace falta tener Maven instalado)
- MySQL + Flyway (el esquema lo maneja Flyway; Hibernate solo valida, `ddl-auto: validate`)
- Bean Validation, `@RestControllerAdvice` para errores centralizados
- JUnit 5 + Mockito para tests

## Levantar en local

Requisitos: Java 21 y Docker.

```bash
# 1. Base de datos local
docker compose up -d

# 2. Secretos de auth (obligatorios en TODO profile, sin default hardcodeado)
cp .env.example .env
# Editá .env: generá JWT_SECRET con `openssl rand -base64 32` y
# ADMIN_PASSWORD_HASH con la herramienta de más abajo.

# 3. Backend (usa el profile "dev" por defecto)
./mvnw spring-boot:run
```

La API queda en `http://localhost:8080`. Flyway crea el esquema automáticamente al arrancar. `.env` lo carga `spring-dotenv` automáticamente (no hace falta exportarlo a mano); nunca se commitea.

### Cargar datos de prueba (Tano)

```bash
docker exec -i catalogo-api-mysql mysql --default-character-set=utf8mb4 -ucatalogo -pcatalogo catalogo_dev < src/main/resources/db/dev-seed.sql
```

> El flag `--default-character-set=utf8mb4` es necesario: el cliente `mysql` por defecto usa `latin1` y rompe tildes/ñ aunque la tabla ya sea `utf8mb4`.

### Tests

```bash
./mvnw test
```

Corre contra la base de `docker compose` (los tests de contexto completo necesitan MySQL arriba); los tests de servicio/controller usan Mockito y no requieren base de datos.

> Los tests de `com.catalogo.api.security` y `com.catalogo.api.integration` escriben datos reales contra la base de `docker compose` (login real, categorías/productos de prueba) porque verifican la reconciliación de variantes y la cadena de seguridad contra MySQL real, no contra mocks. Corren repetidas veces sin romperse, pero van dejando filas de prueba (`Librería test ...`, `Pizzas con producto`) en `catalogo_dev` — es un trade-off consciente para no montar una base de test aislada en esta etapa del proyecto. Si el volumen de esas filas te empieza a estorbar en el admin local, un `TRUNCATE` de `product`, `product_variant` y `category` (excepto los ids del seed) y volver a correr `dev-seed.sql` lo resuelve.

## Configuración

| Variable | Uso | Dónde se setea |
|---|---|---|
| `APP_CORS_ALLOWED_ORIGINS` | orígenes permitidos para el frontend, separados por coma | `dev`: default `http://localhost:5173`. `prod`: variable de entorno |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | conexión a MySQL | solo profile `prod` (Railway u otro host) |
| `PORT` | puerto HTTP | inyectado por la plataforma de deploy (Railway); default `8080` en local |
| `SPRING_PROFILES_ACTIVE` | perfil activo | `dev` en local (default), `prod` en deploy |
| `JWT_SECRET` | firma los tokens del admin | **obligatoria en todo profile, sin default** — la app no arranca sin ella |
| `JWT_EXPIRATION_HOURS` | vencimiento del token | opcional, default `8` |
| `ADMIN_USERNAME` | usuario del panel admin | **obligatoria en todo profile** |
| `ADMIN_PASSWORD_HASH` | hash bcrypt de la contraseña del admin (nunca la contraseña en texto plano) | **obligatoria en todo profile** |

Ver `.env.example` para el detalle completo, incluida la variable `.env` de dev (gitignoreada, cargada automáticamente por `spring-dotenv`).

### Generar `ADMIN_PASSWORD_HASH`

Sin depender de un generador bcrypt de terceros (no le mandes la contraseña real a una web):

```bash
./mvnw test -Dtest=PasswordHashGeneratorTool -Dpassword=tu-contraseña
```

Imprime `ADMIN_PASSWORD_HASH=...` por stdout — copiá esa línea a tu `.env` (o a las env vars de Railway al clonar para otro negocio). Sin `-Dpassword`, este test se salta solo; no corre como parte de `./mvnw test` normal.

## Estructura

```
controller/  -> HTTP, sin lógica de negocio
service/     -> lógica de negocio, una interfaz por dominio (ver convención abajo)
mapper/      -> mapeo entidad ↔ DTO, misma convención que service/
repository/  -> acceso a datos (Spring Data JPA)
entity/      -> entidades JPA (nunca expuestas directamente)
dto/         -> contratos de entrada/salida, separados en request/ y response/
exception/   -> manejo de errores centralizado
config/      -> CORS
security/    -> JWT (emisión/validación), SecurityConfig, filtro y entry point de auth
```

### Convención: DTOs por dirección

`dto/` no mezcla entrada y salida en la misma carpeta:

```
dto/request/<Nombre>Request.java    -> lo que el cliente manda (siempre con Bean Validation)
dto/response/<Nombre>Response.java  -> lo que la API devuelve
```

Ejemplo: `dto/request/ProductRequest.java` (payload de `POST`/`PUT /api/admin/products`, con `@NotEmpty` en `variants`) vs. `dto/response/ProductResponse.java` y `dto/response/AdminProductResponse.java` (dos formas de salida distintas para el mismo dominio: la pública filtra a variantes activas, la de admin no). Un DTO nunca sirve para las dos direcciones a la vez, aunque el payload se parezca — mantiene explícito qué campos son obligatorios al escribir vs. qué campos existen al leer.

### Convención: interfaz + implementación

Este repo está pensado como **plantilla para clonar**, así que `service/` y `mapper/` siguen siempre el mismo patrón, sin excepciones, para que un dominio nuevo sea copiar-pegar-renombrar:

```
service/<dominio>/<Dominio>Service.java          -> interfaz (el contrato; qué hace, no cómo)
service/<dominio>/impl/<Dominio>ServiceImpl.java -> implementación (@Service, la lógica real)

mapper/<dominio>/<Dominio>Mapper.java             -> interfaz (entidad -> DTO)
mapper/<dominio>/impl/<Dominio>MapperImpl.java    -> implementación (@Component)
```

Ejemplo real en el repo: `service/product/ProductService.java` (interfaz) + `service/product/impl/ProductServiceImpl.java` (`@Service`, ahí vive `reconcileVariants`); `mapper/product/ProductMapper.java` + `mapper/product/impl/ProductMapperImpl.java`.

- Los controllers dependen del **tipo interfaz** (`private final ProductService productService`), nunca de la clase `Impl` — Spring inyecta la única implementación existente. Agregar una segunda implementación (ej. para testear, o un modo alternativo) no toca ningún controller.
- Los mappers son **pura conversión entidad→DTO**, sin lógica de negocio (filtros, validaciones, excepciones) — eso vive en el `ServiceImpl`, que inyecta el mapper. Ejemplo: `ProductMapper.toResponse()` arma el DTO con solo las variantes activas; decidir si el producto entero se excluye del listado por quedar con cero variantes es responsabilidad de `ProductServiceImpl`, no del mapper.
- Los tests de `ServiceImpl` instancian la clase real a mano (`new XServiceImpl(mockedRepo, new XMapperImpl())`) en vez de `@InjectMocks` — así el mapper real se ejecuta de verdad en el test (es una función pura, no I/O) y no hay que mantener sincronizados dos mocks. Los mappers también tienen sus propios tests directos en `mapper/<dominio>/impl/`.
- Si un dominio nuevo no necesita mapeo (ej. `jwt`, que devuelve un record simple) o no tiene una entidad detrás, no hace falta forzarle un mapper — pero si mapea entidad→DTO, sigue esta convención siempre.

## Cómo clonar esto para otro rubro

1. Cloná el repo, creá una base de datos MySQL nueva.
2. Corré la app: Flyway crea el esquema.
3. Insertá una fila en `business_config` con los datos del nuevo negocio (nombre, logo, WhatsApp, color, moneda).
4. Cargá categorías/productos/variantes desde el panel admin (Fase 3) o SQL directo.
5. No se toca código en ningún paso de este proceso.

## Endpoints públicos

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/config` | datos del negocio |
| GET | `/api/categories` | categorías activas, ordenadas |
| GET | `/api/products` | productos activos con variantes anidadas. Filtro opcional `?categoryId=` |
| GET | `/api/products/{id}` | detalle de un producto. 404 si no existe, está inactivo, o quedó sin variantes activas |

## Endpoints de administración

Requieren `Authorization: Bearer <token>` (obtenido en el login), salvo el propio login. Ver la sección de auth más abajo.

| Método | Ruta | Descripción |
|---|---|---|
| POST | `/api/admin/login` | público. `{username, password}` → `{token, expiresAt}` |
| PUT | `/api/admin/business-config` | actualiza los datos del negocio |
| GET | `/api/admin/categories` | todas las categorías, activas **e inactivas** (a diferencia del endpoint público) |
| POST | `/api/admin/categories` | crea una categoría |
| PUT | `/api/admin/categories/{id}` | actualiza una categoría |
| DELETE | `/api/admin/categories/{id}` | borra una categoría. 409 si todavía tiene productos asociados (activos o inactivos) |
| GET | `/api/admin/products` | todos los productos, activos e inactivos, con todas sus variantes |
| POST | `/api/admin/products` | crea un producto + sus variantes en una operación |
| PUT | `/api/admin/products/{id}` | actualiza un producto y **reconcilia** su lista de variantes (ver abajo). 400 si `categoryId` no existe |
| DELETE | `/api/admin/products/{id}` | borra un producto (cascada a sus variantes — `ON DELETE CASCADE`) |

### Reconciliación de variantes

`PUT /api/admin/products/{id}` recibe la lista completa de variantes deseada, no operaciones individuales. Cada elemento se resuelve contra lo que ya hay en la base por su `id`:

- **con `id` existente** → se actualiza esa fila en el lugar (mismo `id` después del guardado, nunca se borra y recrea).
- **con `id: null`** → se crea una variante nueva.
- **una variante que estaba en la base pero no vino en el payload** → se borra.

Los tres casos se resuelven en la misma llamada (`ProductService.reconcileVariants`). **Desde 2026-08-12 (ver `handoff.md` sección 4b) las variantes son opcionales y aditivas**, no obligatorias: `product.price` es el precio base, cada variante activa/seleccionada se SUMA sobre ese precio, y un array vacío es válido (ya no hay `@NotEmpty` en `ProductRequest.variants`).

## Autenticación del admin

JWT stateless vía header `Authorization: Bearer`, no cookie/sesión — backend y frontend viven en orígenes distintos (Railway/Vercel), y una cookie cross-site necesita `SameSite=None; Secure`, frágil en dev sin HTTPS. Un admin único por instancia, sin tabla `admin_user`: las credenciales son enteramente `ADMIN_USERNAME` / `ADMIN_PASSWORD_HASH` por variable de entorno (ver Configuración arriba). Clonar para otro rubro es setear otras env vars, no tocar código ni la base.

- Login inválido y token faltante/inválido devuelven el mismo `ErrorResponse` (401, mensaje genérico, sin indicar qué campo estaba mal).
- CSRF deshabilitado a propósito: sin cookie/credencial ambiente, no hay nada que un sitio malicioso pueda forzar a enviar.

## Estado del proyecto

- ✅ Fase 0 — Cimientos reusables (`business_config` + `GET /api/config`)
- ✅ Fase 1 — Catálogo público (`category`, `product`, `product_variant` + endpoints de lectura)
- ✅ Fase 2 — Carrito y checkout por WhatsApp (100% frontend — este repo no cambió: el pedido no se persiste, ver [catalogo-frontend](../catalogo-frontend))
- ✅ Fase 3 — Panel de administración completo: login JWT, editar `business_config`, CRUD de categorías (409 de "categoría con productos"), CRUD de productos con reconciliación de variantes.
- ⬜ Fase 4 — Pulido y deploy
