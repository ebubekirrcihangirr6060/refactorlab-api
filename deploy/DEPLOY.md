# Canlı ortam (Firebase Hosting + Cloud Run + TiDB)

- Adres: https://efactorlab.web.app (Firebase Hosting, tüm istekler Cloud Run'a yönlenir)
- Backend: Cloud Run servisi `refactorlab-api`, bölge `europe-west1`, proje `efactorlab`
  - min 0 / max 2 örnek, 1 GiB, `--no-cpu-throttling` (açılış sonrası readiness için gerekli)
- Veritabanı: TiDB Cloud Starter (MySQL uyumlu, ücretsiz), Frankfurt; şemayı Flyway kurar
- Gizli bilgiler: Secret Manager (`rl-db-url`, `rl-db-username`, `rl-db-password`, `rl-admin-username`, `rl-admin-password`)
  - Yerel kaynak: `deploy/secrets.env` (git'e girmez)
- Prod'da demo kullanıcılar yok; giriş `rl-admin-username` hesabıyla yapılır.

## Yeni sürüm yayınlama

```powershell
$img = "europe-west1-docker.pkg.dev/efactorlab/refactorlab/api:$(git rev-parse --short HEAD)"
docker build --platform linux/amd64 -t $img .
docker push $img
gcloud run deploy refactorlab-api --image $img --region europe-west1 --project efactorlab
```

Firebase Hosting ayarı değişirse: `firebase deploy --only hosting --project efactorlab`

## Gemini'yi açmak

```powershell
# anahtari dosyadan Secret Manager'a koy, sonra:
gcloud run services update refactorlab-api --region europe-west1 --project efactorlab `
  --update-env-vars AI_CHAT_MODEL=google-genai --update-secrets GEMINI_API_KEY=rl-gemini-key:latest
```
