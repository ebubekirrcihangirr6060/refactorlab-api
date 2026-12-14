# RefactorLab API — Çalıştırma Rehberi

Legacy kod parçalarını ve SQL sorgularını alıp **kod kokularını (code smells)** tespit eden, Martin Fowler refactoring kataloğuyla eşleştiren ve **refactoring önerisi + Big-O tahmini** üreten Spring Boot REST API'si.

Mimari: `Controller → Service → DAO (EntityManager) → MySQL` (canlıda TiDB Cloud, MySQL uyumlu)

## Canlı ortam
Uygulama yayında: **https://efactorlab.web.app**

Akış: Firebase Hosting → Cloud Run (`refactorlab-api`, `europe-west1`) → TiDB Cloud. Ayrıntılar, yeni sürüm yayınlama ve Gemini'yi açma adımları: [`deploy/DEPLOY.md`](deploy/DEPLOY.md).

| Konu | Canlıda (`prod` profili) |
|---|---|
| Web arayüzü | Açık: `https://efactorlab.web.app/` (giriş için kullanıcı adı/parola ister) |
| Swagger UI / OpenAPI | **Kapalı** (`springdoc` devre dışı) |
| Actuator | Yalnızca `health`, `info`, `metrics` açık; sağlık ayrıntısı gizli |
| Demo kullanıcılar | **Yok** (`refactorlab.seed.demo-users=false`) |
| Giriş | Secret Manager'daki admin hesabı (`rl-admin-username` ve parola); VIEWER+DEVELOPER+REVIEWER rollerine sahiptir |
| Gemini / AI | **Kapalı** (`aiUsed=false`, kural tabanlı örnekler); açmak için `deploy/DEPLOY.md` |
| Şema | Flyway ile yönetilir, `ddl-auto=validate` |
| CI | `.github/workflows/ci.yml` (Maven verify + Docker build) |

Canlı ortam için Postman: `postman/RefactorLab-canli.postman_environment.json` (bkz. Postman bölümü).

## 1. Gerekli yazılımlar
| Yazılım | Sürüm | Not |
|---|---|---|
| JDK | 25 (Eclipse Temurin önerilir) | `java -version` ile kontrol |
| MySQL Server | 8.x veya üstü | 3306 portunda çalışmalı |
| Maven | **Gerekmez** | Proje içindeki `mvnw` / `mvnw.cmd` kullanılır |
| Postman | güncel | `postman/` klasöründeki koleksiyon içe aktarılır |
| IDE (opsiyonel) | IntelliJ IDEA | `pom.xml` açılarak proje olarak yüklenir |

Spring Boot **4.1.2**, Hibernate 7, Jackson 3, Spring Security 7, Spring AI **2.1.0**.

## 2. Veritabanı ayarları
1. MySQL'de uygulama kullanıcısını oluştur (bir kez, root ile):
   ```bash
   mysql -u root -p < sql/01-create-user.sql
   ```
   (MySQL Workbench kullanıyorsan dosyayı açıp çalıştırman yeterli.)
2. Veritabanı (`refactorlab`) uygulama ilk açıldığında oluşur (`createDatabaseIfNotExist=true`). **Tablolar Flyway ile oluşturulur ve güncellenir** (`src/main/resources/db/migration`: `V1__init.sql`, `V2__upgrade_existing_schema.sql`); Hibernate `ddl-auto=validate` ile yalnızca şemayı doğrular, değiştirmez. Elle kurulum istersen: `sql/02-refactorlab-schema.sql`.
3. Bağlantı ayarları `src/main/resources/application-dev.properties` (canlıda `application-prod.properties`) dosyasında:
   | Ayar | Varsayılan | Ortam değişkeni ile değiştirme |
   |---|---|---|
   | URL | `jdbc:mysql://localhost:3306/refactorlab` | `DB_URL` |
   | Kullanıcı | `springstudent` | `DB_USERNAME` |
   | Şifre | `springstudent` | `DB_PASSWORD` |

Veriler MySQL'de kalıcıdır; uygulama yeniden başlatılınca korunur.

## 3. Uygulamayı başlatma
Windows:
```bash
mvnw.cmd spring-boot:run
```
macOS / Linux / Git Bash:
```bash
./mvnw spring-boot:run
```
IntelliJ: `RefactorlabApiApplication` sınıfını çalıştır.

Uygulama `http://localhost:8080` adresinde açılır. İlk açılışta (`dev` profili) örnek kullanıcılar, kurallar ve iki örnek kod parçası otomatik eklenir. Statik web arayüzü kök adreste (`/`) sunulur.

## 4. Adresler (yerel / dev)
Aşağıdaki adresler yerelde `dev` profiliyle geçerlidir; canlıda Swagger ve OpenAPI kapalıdır.

| Ne | Adres | Kimlik |
|---|---|---|
| Web arayüzü | http://localhost:8080/ | Gerekmez (sayfa), API çağrıları giriş ister |
| Swagger UI | http://localhost:8080/swagger-ui.html | Gerekmez (denemek için "Authorize") |
| OpenAPI JSON | http://localhost:8080/v3/api-docs | Gerekmez |
| Sağlık | http://localhost:8080/actuator/health | Gerekmez |
| Uygulama bilgisi | http://localhost:8080/actuator/info | Gerekmez |
| Diğer actuator uçları (`/actuator/beans`, `/mappings`…) | | `reviewer` |
| Kod parçaları | http://localhost:8080/api/snippets | aşağıya bak |
| Analiz incelemeleri | http://localhost:8080/api/analyses | aşağıya bak |
| Refactoring kuralları | http://localhost:8080/api/rules | aşağıya bak |
| İstatistikler | http://localhost:8080/api/stats | `viewer` |

## 5. Örnek kullanıcılar ve roller (HTTP Basic, yalnızca dev)
Bu kullanıcılar yalnızca `dev` profilinde eklenir; canlıda yoktur (bkz. Canlı ortam).

Parolalar veritabanında **Argon2id** hash'i olarak saklanır.

| Kullanıcı | Parola | Roller | Yapabildikleri |
|---|---|---|---|
| `viewer` | `test123` | VIEWER | Sadece okuma (GET) |
| `developer` | `test123` | VIEWER, DEVELOPER | Okuma + snippet ekleme/güncelleme (POST, PUT, PATCH) + analiz + AI modernizasyon |
| `reviewer` | `test123` | VIEWER, DEVELOPER, REVIEWER | Hepsi + silme (DELETE) + analiz inceleme onayı/reddi + kural yönetimi + actuator |

## 6. API uç noktaları
| Metot | URL | Rol | Açıklama |
|---|---|---|---|
| GET | `/api/snippets` | VIEWER | Sayfalı liste: `?page=0&size=10&sort=id&direction=asc&language=SQL&complexity=HIGH&bottleneck=N+1` (`language`: JAVA/SQL/JPQL/KOTLIN/CSHARP/PYTHON; `complexity`: LOW/MEDIUM/HIGH; `bottleneck`: analiz `detectedSmells` içinde metin araması, en fazla 50 karakter; geçersiz değer → 400; `sort`: id/title/language/createdAt; `size` 1-100; yanıt `PageResponse`: content, page, size, totalElements, totalPages) |
| GET | `/api/snippets/{id}` | VIEWER | Tek kayıt |
| POST | `/api/snippets` | DEVELOPER | Ekle (201, gövdedeki id yok sayılır) |
| PUT | `/api/snippets/{id}` | DEVELOPER | Tam güncelleme (DEVELOPER yalnızca kendi kaydını; REVIEWER hepsini; aksi 403) |
| PATCH | `/api/snippets/{id}` | DEVELOPER | Kısmi güncelleme (gövdede `id`/`ownerUsername`/`createdAt` → 400; sahiplik kuralı PUT ile aynı) |
| DELETE | `/api/snippets/{id}` | REVIEWER | Sil |
| POST | `/api/snippets/{id}/analyses` | DEVELOPER | Analiz et (koku, teknik, Big-O); yanıt `AnalysisResultResponse` DTO'sudur (`snippetId`, `reviewStatus`, `reviewedBy`, `reviewedAt`, `reviewComment` içerir) |
| GET | `/api/snippets/{id}/analyses` | VIEWER | Analiz geçmişi (`AnalysisResultResponse` listesi, `snippetId` ve inceleme alanları ile) |
| GET | `/api/analyses/{id}` | VIEWER | Tek analiz sonucu (`AnalysisResultResponse`) |
| GET | `/api/analyses/{id}/export?format=markdown` | VIEWER | Analizi Markdown raporu olarak indirir (`analysis-{id}.md`; desteklenen biçim: `markdown`) |
| GET | `/api/stats` | VIEWER | Dil, karmaşıklık, inceleme durumu dağılımı ve en sık 5 kod kokusu özeti |
| GET | `/api/analyses` | VIEWER | Analiz sonuçlarını sayfalı listele (`?page=0&size=10&status=PENDING\|APPROVED\|REJECTED`, geçersiz → 400, yanıt `PageResponse`) |
| PATCH | `/api/analyses/{id}/review` | REVIEWER | Analiz sonucunu onayla/reddet (`{"status":"APPROVED\|REJECTED","comment":"..."}`; `PENDING` → 400, DEVELOPER → 403, olmayan id → 404) |
| POST | `/api/snippets/{id}/ai-modernization` | DEVELOPER | Spring AI (Gemini) + RAG destekli modernizasyon önerisi (AI etkin değilse `aiUsed=false` ile kural tabanlı örnekler döner). `?persist=true` verilirse sonuç `PENDING` analiz olarak inceleme kuyruğuna kaydedilir |
| GET | `/api/rules`, `/api/rules/{id}` | VIEWER | Kurallar (liste sayfalı: `?page=0&size=10&category=Bloaters`, yanıt `PageResponse`) |
| POST/PUT/PATCH/DELETE | `/api/rules...` | REVIEWER | Kural yönetimi |

Hata gövdesi her zaman aynı formattadır:
```json
{ "status": 404, "message": "Code snippet id not found - 999", "timeStamp": 1762700000000 }
```
`400` geçersiz istek · `401` kimlik yok/yanlış · `403` yetki yok · `404` bulunamadı · `409` çakışma.

## 7. Postman
`postman/RefactorLab.postman_collection.json` dosyasını Postman'e **Import** et. `baseUrl` ve kullanıcı bilgileri koleksiyon değişkenlerindedir (varsayılan: yerel `dev`). İstekleri yukarıdan aşağıya sırayla çalıştırabilirsin.

Canlı ortam için `postman/RefactorLab-canli.postman_environment.json` dosyasını da import edip ortam olarak seç: `baseUrl=https://efactorlab.web.app` hazırdır; `viewerUser`, `developerUser`, `reviewerUser` ve `password` boştur. Secret Manager'daki admin kullanıcı adını üç kullanıcı değişkenine, parolayı `password`'e kendin yaz (bu dosyaya parola yazma). Canlıda demo kullanıcı olmadığı için tek admin hesabı tüm rolleri karşılar.

### Tek akışlı demo
1. **Kod parçası ekle:** `POST /api/snippets` (DEVELOPER)
2. **Analiz et:** `POST /api/snippets/{id}/analyses` (DEVELOPER) — yanıttaki `id` analiz kimliğidir, `reviewStatus=PENDING`
3. **İncele:** `PATCH /api/analyses/{id}/review` (REVIEWER) — `{"status":"APPROVED","comment":"..."}`; kendi analizini onaylama 403, tekrar inceleme 409
4. **Dışa aktar:** `GET /api/analyses/{id}/export?format=markdown`
5. İsteğe bağlı: `GET /api/stats` ile özet, ya da kök adresteki web arayüzü.

## 8. Profiller ve Docker
Uygulama `dev` (varsayılan, yerel MySQL, `ddl-auto=validate`, demo kullanıcılar, Swagger açık, ayrıntılı SQL logları) ve `prod` (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD` ortam değişkenleri, `ddl-auto=validate`, demo kullanıcı yok, Swagger kapalı, actuator yalnızca health/info/metrics, minimal loglama; admin hesabı `ADMIN_USERNAME`/`ADMIN_PASSWORD` ile) profillerini destekler.

Geliştirme profilinde (`dev`) yerel çalıştırma:
```bash
# Windows
mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=dev

# macOS / Linux / Git Bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

Docker Compose ile (`prod` profili + MySQL 8.4) derleme ve çalıştırma:
```bash
docker compose up --build
```

## 9. Spring AI (Gemini) ve RAG etkinleştirme
`POST /api/snippets/{id}/ai-modernization` ucu **Spring AI 2.1.0** (`ChatClient` + `.entity(...)` yapılandırılmış çıktı) ve **Google GenAI (Gemini)** kullanır. Tespit edilen kod kokularına göre MySQL `refactoring_rule` tablosundan ve `RefactoringCatalog`'dan çekilen kural/örnekler prompt'a RAG bağlamı olarak eklenir (anahtar kelime tabanlı retrieval; vektör veritabanı kullanılmaz, `SimpleVectorStore`/`PGVector` geçişi gelecek çalışmadır). Sistem prompt'u rastgele sınır belirteçleri (`<<CODE_...>>`) arasındaki kodu yalnızca veri olarak işler ve kod içindeki `<code>`/`</code>` etiketlerini etkisizleştirir (mevcut `sourceCode` doğrulamasına ek prompt-injection koruması).

Ortam değişkenleri ayarlanmadığında AI kapalıdır (`AI_CHAT_MODEL=none`) ve uç `aiUsed=false` ile kural tabanlı modernize örnekleri döner. Etkinleştirmek için:

| Değişken | Değer / Varsayılan | Açıklama |
|---|---|---|
| `AI_CHAT_MODEL` | `google-genai` (varsayılan `none`) | Gemini sohbet modelini etkinleştirir |
| `GEMINI_API_KEY` | `<API anahtarınız>` | Google GenAI API anahtarı |
| `GEMINI_MODEL` | `gemini-2.5-flash` (opsiyonel) | Kullanılacak Gemini modeli |

Windows (PowerShell):
```powershell
$env:AI_CHAT_MODEL="google-genai"
$env:GEMINI_API_KEY="anahtariniz"
.\mvnw.cmd spring-boot:run
```
macOS / Linux / Git Bash:
```bash
AI_CHAT_MODEL=google-genai GEMINI_API_KEY=anahtariniz ./mvnw spring-boot:run
```

## NoSQL Ödevi (İlişkisel Olmayan Veritabanları)

RefactorLab verisi Cassandra, MongoDB, Riak KV ve Neo4j üzerinde Docker ile dağıtık kuruldu. Ayrıntı: [nosql/README.md](nosql/README.md), rapor: [nosql/rapor/NoSQL_Rapor.pdf](nosql/rapor/NoSQL_Rapor.pdf).
