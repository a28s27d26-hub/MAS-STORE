# MAS STORE — برونز

متجر تطبيقات وألعاب لأندرويد، بتصميم «برونز» (معدن مصنفر + زجاج غامق).

- `app` — تطبيق واحد بمخرجين: `store` (المتجر) و `admin` (لوحة التحكم).
- `supabase/` — قاعدة البيانات ودوال RPC (`schema.sql`) وبيانات البداية (`seed.sql`).
- الخلفية: Supabase (Postgres + Storage). التنزيل يُحسب مرة واحدة لكل جهاز لكل إصدار.
- البناء والنشر: GitHub Actions → Release (APKs + لقطات شاشة).

## بناء

```
gradle :app:assembleStoreRelease :app:assembleAdminRelease
```

التوقيع: `signing/mas-store.jks` (خارج الريبو، يُفك من السر `KEYSTORE_B64` وقت البناء).
