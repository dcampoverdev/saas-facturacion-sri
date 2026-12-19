# SaaS de Facturación Electrónica SRI (CSE6052 · BIU)

API REST en **Java 21 + Spring Boot 3.5** que implementa el flujo completo de facturación electrónica del SRI de Ecuador, protegido con **JSON Web Tokens**:

```
ERP (JSON) → validación JSON → XML factura v2.1.0 → validación XSD → firma XAdES-BES
          → Recepción SRI (pruebas) → Autorización SRI → JSON + RIDE PDF
```

Autor: Ing. Darwin Campoverde · Módulo *Web Applications, Languages and Interchange Forms* (CSE6052).

## Endpoints

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| POST | `/api/v1/auth/login` | público | Login del cliente; devuelve el JWT Bearer |
| GET | `/swagger-ui.html`, `/v3/api-docs` | público | Documentación OpenAPI |
| GET | `/api/v1/auth/perfil` | JWT | Cliente, plan, cuota y claims del token |
| GET | `/api/v1/suscripcion` | JWT | Plan y cuota de facturas |
| POST | `/api/v1/facturas/validar` | JWT | Paso 1: valida el JSON y calcula totales |
| POST | `/api/v1/facturas/xml` | JWT | Pasos 2-3: JSON → XML + validación XSD |
| POST | `/api/v1/xml/validar` | JWT | Valida cualquier XML contra `factura_V2.1.0.xsd` |
| POST | `/api/v1/facturas/firmar` | JWT | Pasos 2-4: XML firmado XAdES-BES |
| POST | `/api/v1/facturas?incluirPdf=true&escenarioSri=REAL` | JWT | **Flujo completo** (pasos 1-7) |
| GET | `/api/v1/facturas` | JWT | Facturas del cliente |
| GET | `/api/v1/facturas/{clave}` | JWT | Detalle con la traza de etapas |
| GET | `/api/v1/facturas/{clave}/estado` | JWT | Re-consulta la autorización en el SRI |
| GET | `/api/v1/facturas/{clave}/xml` | JWT | XML firmado |
| GET | `/api/v1/facturas/{clave}/pdf` | JWT | RIDE en PDF (XSL-FO + Apache FOP) |

Errores con formato único (`timestamp, status, error, codigo, mensaje, path, detalles`): 400 JSON inválido, 401 token ausente/inválido/expirado, 422 reglas de negocio o XSD, 429 cuota agotada, 502 SRI no disponible.

## Estados y escenarios del SRI

El campo `estado` de la respuesta vale `RECIBIDA`, `DEVUELTA`, `AUTORIZADO` o `NO AUTORIZADO`.
`escenarioSri=REAL` envía el comprobante al SRI de pruebas (celcer). Con `SRI_SIMULADO=true` también se aceptan los
escenarios simulados `AUTORIZADO`, `NO_AUTORIZADO`, `DEVUELTA` y `EN_PROCESO` para demostrar cada estado.

## Clientes de demostración (sin base de datos)

| Usuario | Contraseña | Plan | Cuota |
|---|---|---|---|
| `cliente-demo` | `123456` | PREMIUM | 500 facturas |
| `cliente-basico` | `basico2026` | BASICO | 3 facturas |

El emisor de ambos es la empresa ficticia **SOLINFA** (RUC 1792345678001).

## Uso rápido

```bash
URL=http://localhost:8080
TOKEN=$(curl -s -X POST $URL/api/v1/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"cliente-demo","password":"123456"}' | jq -r .accessToken)

curl -s -X POST "$URL/api/v1/facturas" -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d @ejemplos/factura-solinfa.json | jq
```

## Ejecutar localmente

```bash
mvn spring-boot:run                       # http://localhost:8080/swagger-ui.html
SRI_SIMULADO=true mvn spring-boot:run     # sin acceso al SRI (respuestas simuladas)
mvn test                                  # pruebas de integración
```

## Configuración (variables de entorno)

| Variable | Uso |
|---|---|
| `JWT_SECRET` | Secreto HMAC (mín. 32 caracteres; se deriva una clave HS512) |
| `JWT_EXPIRATION` | Vigencia del token en segundos (por defecto 3600) |
| `DEMO_PASSWORD` | Contraseña de `cliente-demo` |
| `FIRMA_P12_BASE64` / `FIRMA_P12_PASSWORD` | Firma electrónica .p12 real en Base64. Si falta, se usa el certificado **autofirmado de prueba** incluido, que el SRI no reconoce |
| `SRI_SIMULADO` | `true` para no contactar al SRI |
| `EMISOR_*` | Datos del emisor (RUC, razón social, establecimiento, punto de emisión) |

## Despliegue en Render

1. Subir este repositorio a GitHub.
2. En Render: **New → Blueprint**, elegir el repositorio (usa `render.yaml` y el `Dockerfile`).
3. La URL pública queda como `https://saas-facturacion-sri.onrender.com/swagger-ui.html`.

## Estructura

```
controller/  AuthController, FacturaController     (endpoints REST)
security/    SecurityConfig (SecurityFilterChain), JwtService, JwtAuthenticationFilter,
             JwtAuthenticationEntryPoint (401 estandarizado)
service/     ValidadorFacturaService, ClaveAccesoService (módulo 11), XmlFacturaService,
             XsdValidatorService, RidePdfService, FacturacionService (orquestador)
signature/   CertificadoService (.p12), XadesBesSigner (XAdES-BES RSA-SHA1)
sri/         SriClient (SOAP RecepcionComprobantesOffline / AutorizacionComprobantesOffline)
resources/   xsd/factura_V2.1.0.xsd, xsl/ride-factura.xsl, application.yml
```

> Proyecto académico. El ambiente configurado es el de **pruebas** del SRI; los comprobantes no tienen validez tributaria.
