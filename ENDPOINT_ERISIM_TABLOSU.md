# RefactorLab API — Uç Nokta (Endpoint) Erişim Tablosu

Bu belge, uygulamadaki tüm HTTP uç noktalarını, izinli rolleri ve beklenen `401` / `403` davranışlarını kaynak koda (`SecurityConfig`, controller sınıfları, servis yetki kontrolleri ve `application*.properties`) göre özetler.

## Genel Güvenlik ve Hata Davranışı

- **Kimlik doğrulama:** HTTP Basic (`SessionCreationPolicy.STATELESS`, CSRF kapalı). Kullanıcı ve roller veritabanından (`users`, `roles`) okunur.
- **401 Unauthorized:** Kimlik bilgisi gönderilmediğinde veya geçersiz olduğunda `RefactorLabSecurityErrorHandler` tarafından ortak JSON hata modeli (`status`, `message`, `timeStamp`) ile döner (`X-Requested-With: XMLHttpRequest` başlığı yoksa `WWW-Authenticate: Basic realm="RefactorLab"` başlığı eklenir).
- **403 Forbidden:**
  - *Güvenlik filtresi seviyesi:* Kimlik doğrulandı ancak rol yetersizse `RefactorLabSecurityErrorHandler` JSON `403` döner.
  - *Servis (iş kuralı) seviyesi:* Rol yeterli olsa bile sahiplik veya kendi analizini onaylama kuralı ihlal edildiğinde `SnippetAccessDeniedException` üzerinden `RefactorLabRestExceptionHandler` JSON `403` döner.
- **Kural önceliği (`SecurityConfig` sırası):**
  1. Statik web dosyaları (`GET`), `/actuator/health`, `/actuator/health/**`, `/actuator/info`, Swagger/OpenAPI ve `/error` → herkese açık (`permitAll`).
  2. Kalan tüm `/actuator/**` uçları → `REVIEWER`.
  3. `GET /api/rules` ve `/api/rules/**` → `VIEWER`; `/api/rules` üzerindeki diğer tüm metotlar (`POST`, `PUT`, `PATCH`, `DELETE`) → `REVIEWER` (genel `/api/**` kuralından önce geldiği için `DEVELOPER` erişemez).
  4. `GET /api/analyses` ve `/api/analyses/**` → `VIEWER`; `PATCH /api/analyses/**` → `REVIEWER` (genel `PATCH /api/**` kuralından önce gelir).
  5. `GET /api/stats` → `VIEWER`.
  6. Genel `/api/**`: `GET` → `VIEWER`, `POST`/`PUT`/`PATCH` → `DEVELOPER`, `DELETE` → `REVIEWER`.
  7. Diğer tüm eşleşmeyen istekler (`anyRequest`) → kimlik doğrulaması gerekir (`authenticated`).

## Tüm Uç Noktalar

| HTTP Metodu | Yol (Path) | Kısa Açıklama | İzinli Roller / Erişim | Beklenen 401 / 403 Davranışı |
|---|---|---|---|---|
| `GET` | `/api/snippets` | Kod parçalarını sayfalı ve filtreli (`language`, `complexity`, `bottleneck`, sıralama) listeler | `VIEWER` | Kimlik yok/yanlış → `401`; `VIEWER` rolü yok → `403` |
| `GET` | `/api/snippets/{snippetId}` | Kimliğe göre tek kod parçası getirir | `VIEWER` | Kimlik yok/yanlış → `401`; `VIEWER` rolü yok → `403` |
| `POST` | `/api/snippets` | Yeni kod parçası oluşturur (`201`) | `DEVELOPER` | Kimlik yok/yanlış → `401`; `DEVELOPER` rolü yok (ör. yalnızca `VIEWER`) → `403` |
| `PUT` | `/api/snippets/{snippetId}` | Kod parçasını tamamen günceller | `DEVELOPER` (yalnız kendi kaydı) veya `REVIEWER` (tümü) | Kimlik yok/yanlış → `401`; `DEVELOPER` rolü yok → `403`; `DEVELOPER` başkasının kaydını güncellerse → `403` |
| `PATCH` | `/api/snippets/{snippetId}` | Kod parçasını kısmen günceller | `DEVELOPER` (yalnız kendi kaydı) veya `REVIEWER` (tümü) | Kimlik yok/yanlış → `401`; `DEVELOPER` rolü yok → `403`; `DEVELOPER` başkasının kaydını güncellerse → `403` |
| `DELETE` | `/api/snippets/{snippetId}` | Kod parçasını ve analiz geçmişini siler | `REVIEWER` | Kimlik yok/yanlış → `401`; `REVIEWER` rolü yok (`VIEWER`/`DEVELOPER`) → `403` |
| `POST` | `/api/snippets/{snippetId}/analyses` | Kod parçasını kural tabanlı analiz edip kaydeder (`201`) | `DEVELOPER` (yalnız kendi kaydı) veya `REVIEWER` (tümü) | Kimlik yok/yanlış → `401`; `DEVELOPER` rolü yok → `403`; `DEVELOPER` başkasının kaydını analiz ederse → `403` |
| `GET` | `/api/snippets/{snippetId}/analyses` | Kod parçasının analiz geçmişini listeler | `VIEWER` | Kimlik yok/yanlış → `401`; `VIEWER` rolü yok → `403` |
| `POST` | `/api/snippets/{id}/ai-modernization` | Gemini + RAG (veya kural tabanlı yedek) ile modernizasyon önerisi üretir (`?persist=true` ile kaydeder) | `DEVELOPER` (yalnız kendi kaydı) veya `REVIEWER` (tümü) | Kimlik yok/yanlış → `401`; `DEVELOPER` rolü yok → `403`; `DEVELOPER` başkasının kaydı için çağırırsa → `403` |
| `GET` | `/api/analyses` | Analiz sonuçlarını sayfalı ve `?status=` filtresiyle listeler | `VIEWER` | Kimlik yok/yanlış → `401`; `VIEWER` rolü yok → `403` |
| `GET` | `/api/analyses/{id}` | Kimliğe göre tek analiz sonucu getirir | `VIEWER` | Kimlik yok/yanlış → `401`; `VIEWER` rolü yok → `403` |
| `GET` | `/api/analyses/{id}/export` | Analiz sonucunu Markdown dosyası olarak indirir (`?format=markdown\|md`) | `VIEWER` | Kimlik yok/yanlış → `401`; `VIEWER` rolü yok → `403` |
| `PATCH` | `/api/analyses/{id}/review` | `PENDING` analizi `APPROVED` veya `REJECTED` olarak işaretler | `REVIEWER` (kendi kod parçası hariç) | Kimlik yok/yanlış → `401`; `REVIEWER` rolü yok → `403`; `REVIEWER` kendi kod parçasının analizini incelerse → `403` |
| `GET` | `/api/rules` | Refactoring kurallarını sayfalı ve `?category=` filtresiyle listeler | `VIEWER` | Kimlik yok/yanlış → `401`; `VIEWER` rolü yok → `403` |
| `GET` | `/api/rules/{ruleId}` | Kimliğe göre tek refactoring kuralı getirir | `VIEWER` | Kimlik yok/yanlış → `401`; `VIEWER` rolü yok → `403` |
| `POST` | `/api/rules` | Yeni refactoring kuralı ekler (`201`) | `REVIEWER` | Kimlik yok/yanlış → `401`; `REVIEWER` rolü yok (`VIEWER`/`DEVELOPER`) → `403` |
| `PUT` | `/api/rules/{ruleId}` | Refactoring kuralını tamamen günceller | `REVIEWER` | Kimlik yok/yanlış → `401`; `REVIEWER` rolü yok (`VIEWER`/`DEVELOPER`) → `403` |
| `PATCH` | `/api/rules/{ruleId}` | Refactoring kuralını kısmen günceller | `REVIEWER` | Kimlik yok/yanlış → `401`; `REVIEWER` rolü yok (`VIEWER`/`DEVELOPER`) → `403` |
| `DELETE` | `/api/rules/{ruleId}` | Refactoring kuralını siler | `REVIEWER` | Kimlik yok/yanlış → `401`; `REVIEWER` rolü yok (`VIEWER`/`DEVELOPER`) → `403` |
| `GET` | `/api/stats` | Dil, karmaşıklık, inceleme durumu ve en sık 5 kod kokusu özetini döner | `VIEWER` | Kimlik yok/yanlış → `401`; `VIEWER` rolü yok → `403` |
| `GET` | `/actuator/health` ve `/actuator/health/**` | Uygulama sağlık durumu (`dev`: ayrıntı `when-authorized`; `prod`: ayrıntı `never`, `liveness`/`readiness` probları açık) | Herkese açık (`permitAll`) | `401`/`403` dönmez (ancak hatalı kimlik bilgisi gönderilirse HTTP Basic filtresi `401` dönebilir) |
| `GET` | `/actuator/info` | Uygulama ve derleme bilgisi (`info.app.*`, `build-info`) | Herkese açık (`permitAll`) | `401`/`403` dönmez |
| `GET` | `/actuator/metrics` ve `/actuator/metrics/{name}` | Micrometer metrikleri (`dev` ve `prod` profillerinde açık) | `REVIEWER` | Kimlik yok/yanlış → `401`; `REVIEWER` rolü yok → `403` |
| `GET` | `/actuator/beans` | Spring bean listesi (yalnızca `dev` profilinde açık; `prod`'da kapalı) | `REVIEWER` | Kimlik yok/yanlış → `401`; `REVIEWER` rolü yok → `403` (`prod`'da uç kapalı olduğu için yetkili kullanıcıya `404`) |
| `GET` | `/actuator/mappings` | HTTP uç eşleştirmeleri (yalnızca `dev` profilinde açık; `prod`'da kapalı) | `REVIEWER` | Kimlik yok/yanlış → `401`; `REVIEWER` rolü yok → `403` (`prod`'da uç kapalı olduğu için yetkili kullanıcıya `404`) |
| `GET` | `/actuator/env` ve `/actuator/env/{property}` | Ortam ve yapılandırma özellikleri (yalnızca `dev` profilinde açık; `prod`'da kapalı) | `REVIEWER` | Kimlik yok/yanlış → `401`; `REVIEWER` rolü yok → `403` (`prod`'da uç kapalı olduğu için yetkili kullanıcıya `404`) |
| `GET` | `/swagger-ui.html` ve `/swagger-ui/**` | Etkileşimli Swagger UI dokümantasyonu (yalnızca `dev` profilinde açık; `prod`'da kapalı) | Herkese açık (`permitAll`) | `dev`'de `401`/`403` dönmez (`prod`'da Springdoc devre dışı olduğu için `404`) |
| `GET` | `/v3/api-docs` ve `/v3/api-docs/**` | OpenAPI 3 şema dokümanı (yalnızca `dev` profilinde açık; `prod`'da kapalı) | Herkese açık (`permitAll`) | `dev`'de `401`/`403` dönmez (`prod`'da Springdoc devre dışı olduğu için `404`) |
| `GET` | `/`, `/index.html`, `/app.js`, `/style.css`, `/favicon.ico` | Statik tek sayfa web arayüzü dosyaları | Herkese açık (`permitAll`) | `401`/`403` dönmez |
| Tüm metotlar | `/error` | Spring Boot varsayılan hata ucu | Herkese açık (`permitAll`) | `401`/`403` dönmez |

## Durum Kodu Notları

- `201` dönen uçlar (`POST /api/snippets`, `POST /api/snippets/{id}/analyses`, `POST /api/rules`) `Location` başlığı gönderir.
- `PATCH /api/snippets/{id}` yalnızca `title`, `language`, `sourceCode`, `complexityLevel`, `bottleneckType` alanlarını; `PATCH /api/rules/{id}` yalnızca `smellName`, `category`, `technique`, `description`, `modernizedExample` alanlarını kabul eder, diğerleri `400`.
- Aynı `smellName` ile ikinci kural `409`.

## Profil Bazlı Erişilebilirlik Özeti

- **`dev` profili (varsayılan):** Actuator uçları `health`, `info`, `beans`, `mappings`, `metrics`, `env` açık (`/actuator/health` ayrıntıları `when-authorized`); Swagger UI ve `/v3/api-docs` açık.
- **`prod` profili:** Actuator uçları yalnızca `health` (`liveness`/`readiness` probları etkin, ayrıntı `never`), `info`, `metrics` açık; Swagger UI ve `/v3/api-docs` kapalı (`springdoc.*.enabled=false`).
