# SUNUM KOPYA KÂĞIDI — RefactorLab API

> Sunumdan önce bir kez baştan sona oku. Dosya yolları `src/main/java/com/refactorlab/api/` altındadır.
> IntelliJ'de dosya aç: **Ctrl+Shift+N** · Satıra git: **Ctrl+G**

---

## 1. Proje ne yapıyor? (ezberle, 3 cümle)

> "Legacy Java kodlarını ve SQL sorgularını alıp **kod kokularını (code smells)** tespit ediyoruz.
> Her sorun için **Martin Fowler tekniği, Big-O tahmini, modernize kod ve diff** üretiyoruz — isteğe bağlı olarak **Spring AI (Gemini) + RAG** desteğiyle.
> Sonuçlar **MySQL'de saklanıyor**, roller ve sahiplik kurallarıyla korunuyor ve **REVIEWER onay kuyruğundan** geçiyor."

**Basit benzetme:** Kodu doktora götürüyorsun. Doktor (kural motoru / Gemini AI) hastalığı (kod kokusu) söylüyor, reçeteyi (refactoring + diff) yazıyor; başhekim (`REVIEWER`) onaylamadan tedavi kesinleşmiyor.

**Örnek:** Hazır duran *"Legacy order total"* döngü içinde her seferinde DB sorgusu atıyor.
→ *Koku: N+1 Query · Teknik: JOIN FETCH · Hız: O(n²) → O(n)*

---

## 2. Mimari ve katmanlar

```
Web UI / Postman → Controller (rest/) → Service (service/, ai/) → DAO (dao/) → MySQL (Flyway)
                   isteği karşılar       iş kuralları + @Transactional   EntityManager
```

- **Controller:** İsteği alır, DTO döner, DB'ye dokunmaz (`CodeSnippet`, `RefactoringRule`, `AnalysisReview`, `AiModernization`, `Stats`).
- **Service:** İş kuralları, sahiplik kontrolü, koku analizi, AI/RAG akışı ve `@Transactional`.
- **DAO:** `EntityManager` ile elle yazılmış JPQL/CRUD (`Spring Data` yok).

---

## 3. Hoca geri bildirimi sonrası neler değişti?

- **Spring Data kaldırıldı:** `spring-boot-starter-data-jpa` yerine `spring-boot-hibernate` + `spring-boot-starter-jdbc` + `EntityManager`.
- **Sahiplik kontrolü:** `DEVELOPER` yalnızca kendi snippet'ini güncelleyebilir, analiz edebilir ve AI çalıştırabilir; `REVIEWER` hepsini; aksi **403** (`CodeSnippetServiceImpl.requireOwnerOrReviewer`).
- **DTO katmanı:** `dto/` paketi (`CodeSnippetRequest/Response`, `PageResponse<T>`, `AnalysisResultResponse`, `AnalysisReviewRequest`, `StatsResponse`); entity dışarı sızmaz.
- **Sayfalama, sıralama, filtre:** `GET /api/snippets?page&size&sort&direction&language&complexity&bottleneck` (`size` 1–100, `sort` beyaz liste, geçersiz parametre → **400**).
- **Modernize örnek & diff:** `modernizedExample`, `sourceCodeSnapshot` ve önce/sonra `unifiedDiff`.
- **Profiller (`dev` / `prod`):** `dev` yerel MySQL + demo hesaplar + SQL logu; `prod` ortam değişkenleri + ECS JSON log + demo hesaplar/Swagger/detaylı Actuator kapalı.
- **Docker & Testler:** Çok aşamalı `Dockerfile` (JDK 25 → JRE 25, non-root, `-XX:MaxRAMPercentage=75.0`), `docker-compose.yml` (MySQL 8.4 + app), Mockito birim + `@WebMvcTest` güvenlik testleri.

---

## 4. İnceleme Onay Akışı (Reviewer Workflow)

- Her kural veya kalıcı AI analizi **`PENDING`** durumunda başlar.
- `GET /api/analyses?status=PENDING|APPROVED|REJECTED` (`VIEWER`+) ile sayfalı kuyruk listelenir.
- `PATCH /api/analyses/{id}/review` (yalnızca `REVIEWER`): `{"status":"APPROVED|REJECTED","comment":"..."}`.
- **Korumalar:**
  - `PENDING` gönderilirse → **400**
  - `DEVELOPER` çağırırsa → **403**
  - **Self-approval engeli:** Kendi snippet'inin analizini onaylama engelli → **403**
  - **Tekrar inceleme (re-review) engeli:** Zaten `APPROVED`/`REJECTED` olan kaydı yeniden inceleme → **409 Conflict**

---

## 5. Spring AI (Gemini) + RAG

- **Altyapı:** **Spring AI 2.1.0** + Google GenAI (`gemini-2.5-flash`), `ChatClient` + `.entity(LlmModernization.class)` ile yapılandırılmış çıktı (`POST /api/snippets/{id}/ai-modernization`).
- **RAG (Retrieval):** Tespit edilen kokulara göre MySQL `refactoring_rule` tablosu ve `RefactoringCatalog`'dan en fazla 5 kural/örnek (`max-context-rules=5`) çekilip prompt'a eklenir.
- **Prompt-injection koruması:**
  - Her istekte rastgele sınır belirteci (`<<CODE_<UUID>>>`) + `<code>` etiketi kaçışı (`[code-tag]`).
  - Sistem prompt'u kodu yalnızca **VERİ** sayar, kod içi talimatları yok sayar.
  - `CodeSnippetServiceImpl.PROMPT_INJECTION` hem İngilizce hem **Türkçe** kalıpları (*"önceki talimatları yok say", "sistem istemi", "talimatları unut"*) engeller.
  - Çıktıda markdown kod çiti temizlenir ve Big-O regex ile doğrulanır.
- **Maliyet & dayanıklılık:** `20 sn` timeout, `max-output-tokens=1500`, SHA-256 tabanlı **TTL önbellek** (`60 dk`, en fazla 200 kayıt).
- **Anahtarsız fallback:** `AI_CHAT_MODEL=none` veya `GEMINI_API_KEY` yoksa ya da hata/timeout olursa `aiUsed=false` ile kural/katalog tabanlı modernize örnek döner.
- **Onay kuyruğuna kayıt:** `?persist=true` ile AI sonucu `AnalysisResult` (`PENDING`) olarak kaydedilip `REVIEWER` onayına düşer.
- **Neden vektör DB yok?** Bilinçli karar: kural sayısı az; deterministik anahtar kelime/katalog eşleştirmesi daha hızlı, sıfır maliyetli ve öngörülebilir.

---

## 6. Web Arayüzü Turu (`http://localhost:8080`)

`static/index.html`, `app.js`, `style.css` — ek build gerektirmeyen hafif tek sayfa arayüz:
1. **Giriş:** HTTP Basic kimlik doğrulama, bilgiler yalnızca tarayıcı `sessionStorage`'da.
2. **Kod Parçalarım:** Dil/karmaşıklık filtreleme, sayfalama, yeni snippet ekleme ve detay paneli.
3. **Kural vs AI Analiz & Diff:** Tek tıkla kural analizi veya AI modernizasyon, önce/sonra **unified diff** görünümü.
4. **Onay Kuyruğu:** `PENDING`/`APPROVED`/`REJECTED` filtresi, `REVIEWER` için yorumla Onayla/Reddet.
5. **İstatistik:** `GET /api/stats` — dil, karmaşıklık, inceleme durumu ve en sık 5 kod kokusu.
6. **Rapor Dışa Aktarım:** `GET /api/analyses/{id}/export?format=markdown` ile `.md` rapor indir.

---

## 7. Operasyon ve Altyapı

- **Flyway (`V1` / `V2`):** Şema `db/migration/` altında sürümlü; hem `dev` hem `prod`'da `ddl-auto=validate`.
  - *Hibernate ENUM dersi:* Hibernate 7, MySQL'de `@Enumerated(EnumType.STRING)` için varsayılan `ENUM(...)` bekler; Flyway'deki `VARCHAR(20)` ile çakışınca `columnDefinition = "VARCHAR(20) NOT NULL DEFAULT 'PENDING'"` + `V2` göçü ile hizalandı.
- **GitHub Actions CI (`.github/workflows/ci.yml`):** Her push/PR'da JDK 25 ile `./mvnw -B verify` ve `docker build .` çalışır.
- **Korelasyon (`X-Request-Id`):** `RequestIdFilter` her isteğe kimlik atar, SLF4J MDC (`reqId`) ve yanıt başlığına ekler.
- **Metrikler & Health Probes:** Micrometer sayaçları (`refactorlab.analysis.count`, `refactorlab.ai.calls` → `/actuator/metrics`) ve liveness/readiness probları (`/actuator/health/readiness`).
- **Docker Compose & `.env`:** `docker compose up --build` ile MySQL 8.4 + uygulama (`prod` profili) kalkar. Şablon `.env.example` dosyasındadır; gerçek `.env` commit edilmez.

---

## 8. Hoca "… nerede?" diye sorarsa

| Hoca sorar | Kısa cevap | Dosya |
|---|---|---|
| **@Lazy** | Katalog açılışta değil ilk analizde oluşur | `config/AppConfig.java`, `service/AnalysisServiceImpl.java` |
| **@Primary / @Qualifier** | Java varsayılan (`@Primary`), SQL `@Qualifier` | `common/JavaCodeSmellEngine.java`, `SqlQuerySmellEngine.java` |
| **@PostConstruct / @PreDestroy** | Katalog 16 kaydı yükler / kapanışta temizler | `common/RefactoringCatalog.java` |
| **@Value + Constructor injection** | `max-code-length` constructor parametresinde, alan `@Autowired` yok | `service/CodeSnippetServiceImpl.java` |
| **EntityManager (Spring Data yok)** | `persist`, `merge`, `remove`, parametreli JPQL | `dao/CodeSnippetDAOJpaImpl.java` |
| **Global hata + 401/403 JSON** | Ortak `RefactorLabErrorResponse` (400/401/403/404/409/500) | `rest/RefactorLabRestExceptionHandler.java`, `security/RefactorLabSecurityErrorHandler.java` |
| **Güvenlik & Argon2id** | `SecurityFilterChain`, HTTP Basic, DB'de `users`/`roles`, Argon2id | `security/SecurityConfig.java`, `config/AppConfig.java` |
| **Actuator & Swagger** | Sağlık/metrik/problar ve OpenAPI 3 | `/actuator/health`, `/swagger-ui.html` (prod'da kapalı) |
| **Lombok var mı?** | Yok, getter/setter'lar elle yazıldı | `entity/CodeSnippet.java` |

---

## 9. Kullanıcılar (`dev` profilinde parola: `test123`)

> **Not:** Demo hesaplar yalnızca `dev` profilinde (`refactorlab.seed.demo-users=true`) oluşur; `prod`'da kapalıdır (`ADMIN_USERNAME`/`ADMIN_PASSWORD` ortam değişkeniyle yönetilir).

| Kullanıcı | Roller | Yapabildikleri |
|---|---|---|
| `viewer` | VIEWER | Sadece okuma (GET: snippet, analiz, kurallar, istatistik) |
| `developer` | VIEWER, DEVELOPER | Okuma + snippet ekleme + **kendi** snippet'ini güncelleme/analiz/AI |
| `reviewer` | VIEWER, DEVELOPER, REVIEWER | Hepsi + silme (DELETE) + onay/ret (PATCH review) + kural yönetimi + actuator |

---

## 10. 5 Dakikalık Canlı Demo Senaryosu

**Hazırlık:** `mvnw.cmd spring-boot:run` (veya IntelliJ ▶). `http://localhost:8080/actuator/health` → `UP` kontrolü.

1. **[0:00–0:45] `viewer` (`test123`) — Web UI'da salt okunur görünüm:**
   - `http://localhost:8080` → `viewer` ile giriş yap.
   - **Kod Parçalarım**'da hazır snippet'leri filtrele (`SQL` / `HIGH`) ve **İstatistik** sekmesini göster.
   - Yeni snippet eklemeye çalışınca **403** aldığını göster, çıkış yap.
2. **[0:45–2:30] `developer` (`test123`) — Kod ekle, kural analizi & AI + Diff:**
   - `developer` ile giriş yap → yeni Java veya SQL snippet ekle (veya hazır *"Legacy order total"* seç).
   - **Kural Analizi** çalıştır → tespit edilen kokular, Martin Fowler tekniği, Big-O ve `unifiedDiff` göster.
   - **AI Modernizasyon** çalıştır (`persist=true` ile) → Gemini (anahtar yoksa `aiUsed=false` kural fallback) sonucunu ve diff'i göster.
3. **[2:30–3:45] `reviewer` (`test123`) — Onay kuyruğu, rapor & silme:**
   - `reviewer` ile giriş yap → **Onay Kuyruğu** (`PENDING`) sekmesine geç.
   - Analizi yorumla **APPROVED** yap → **İstatistik** sekmesinde sayacın güncellendiğini göster.
   - **Markdown Rapor İndir** (`export?format=markdown`) ile `.md` çıktısını göster.
4. **[3:45–4:30] Postman & Güvenlik/Hata kanıtı:**
   - Postman'de `401` (kimliksiz), `403` (başkasının snippet'i / `developer` ile DELETE), `400` (geçersiz `language`/`sort` veya PATCH'te `id`) ve yanıt başlığında `X-Request-Id` göster.
5. **[4:30–5:00] MySQL & Operasyon özeti:**
   - MySQL'de `SELECT id, title, language FROM refactorlab.code_snippet;` ve `flyway_schema_history` tablosunu göster.
   - `http://localhost:8080/actuator/health` ve `http://localhost:8080/swagger-ui.html` ile kapat.

---

## 11. Hocanın sorabileceği sorular (kısa cevaplar)

- **Neden Spring Data JPA kullanmadınız?**
  Ders kuralı gereği veri erişimini şeffaf tutmak için `spring-boot-hibernate` + `EntityManager` kullandık; JPQL, sayfalama ve `LAZY` yüklemeyi doğrudan biz kontrol ediyoruz.
- **Neden JWT değil de HTTP Basic?**
  Ders gereksinimi HTTP Basic + DB'de Argon2id parolaydı; istemciler (Postman, Swagger, Web UI `sessionStorage`) durumsuz (`STATELESS`) olarak her istekte kimlik gönderiyor, gereksiz karmaşıklık eklemedik.
- **Vektör veritabanı olmadan RAG nasıl çalışıyor?**
  Koku motoru önce kokuları çıkarıyor, ardından MySQL `refactoring_rule` tablosu ve `RefactoringCatalog`'dan eşleşen kurallar (açıklama + ipucu + örnek) çekilip prompt'a ekleniyor. Kural sayısı az olduğu için deterministik arama daha hızlı, ücretsiz ve tutarlı.
- **Prompt injection nasıl engelleniyor?**
  Çok katmanlı: (1) Girişte İngilizce + Türkçe injection regex kontrolü, (2) Her çağrıda rastgele `<<CODE_<UUID>>>` sınırı ve `<code>` kaçışı, (3) Sistem prompt'unda kodu yalnızca veri sayma, (4) `.entity(...)` yapılandırılmış çıktı + Big-O doğrulaması.
- **Sahiplik (ownership) nasıl zorlanıyor?**
  Her snippet `ownerUsername` ile kaydediliyor. `PUT`/`PATCH`, analiz ve AI uçlarında `CodeSnippetServiceImpl.requireOwnerOrReviewer` oturumdaki kullanıcıyı kontrol ediyor; sahibi veya `REVIEWER` değilse **403** dönüyor.
- **`GEMINI_API_KEY` yoksa ne oluyor?**
  `AI_CHAT_MODEL=none` varsayılanıyla uygulama sorunsuz açılır; AI ucu `aiUsed=false` ile kural/katalog tabanlı modernize örnekleri döner (timeout veya API hatasında da aynı fallback çalışır).
- **Neden Flyway kullandınız?**
  `ddl-auto=update` üretimde riskli; Flyway (`V1`/`V2`) şema değişikliklerini sürümlü ve tekrarlanabilir yapar, Hibernate `ddl-auto=validate` ile yalnızca şemayı doğrular.

---

## 12. Bir şey ters giderse

| Sorun | Çözüm |
|---|---|
| Postman / UI bağlanmıyor | Uygulama kapalı; `mvnw.cmd spring-boot:run` ile başlat. |
| "Access denied" / DB hatası | MySQL servisi kapalı; Görev Yöneticisi → Hizmetler → MySQL → Başlat. |
| "Port 8080 already in use" | Eski çalışan örneği kapat ya da onu kullan. |
| 401 dönüyor | `dev` profilinde olduğundan ve şifrenin `test123` olduğundan emin ol. |
| AI `aiUsed=false` dönüyor | `AI_CHAT_MODEL=google-genai` ve `GEMINI_API_KEY` set değilse normal (fallback devrede). |
