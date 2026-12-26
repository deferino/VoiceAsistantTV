# Sesli Arama (STT) — Android TV için hafif, bulut tabanlı sesli asistan

[English](README.md) · **Türkçe**

![Lisans: GPL-3.0](https://img.shields.io/badge/lisans-GPL--3.0-blue) ![Android TV](https://img.shields.io/badge/Android%20TV-6.0%2B-green) ![APK](https://img.shields.io/badge/APK-~250%20KB-lightgrey)

Kumandadaki **asistan / mikrofon tuşunu** devralan küçük bir Android TV uygulaması. Tuşa basıp konuşursun; sesin bir konuşma tanıma servisinde (varsayılan Groq; Deepgram, OpenAI veya
kendi sunucun da olur) yazıya çevrilir. Yazı odaktaki alana yazılır, **SmartTube** ve **Nuvio**'da aranır ya da hava durumu sorduysan **hava durumu paneli** açılır.

Uygulama, kurulum programı ve sesli komutlar **Türkçe ve İngilizce** çalışır (Ayarlar › Durum › *Arayüz dili*; "Otomatik" TV'nin diline uyar). Aşağıdaki görüntüler İngilizce arayüzden.

<p align="center">
  <img src="docs/img/settings.png" width="49%" alt="Ayarlar: solda bölümler, sağda ayarlar">
  <img src="docs/img/results.png" width="49%" alt="Arama sonuçları: üstte SmartTube / YouTube, altta Nuvio filmleri">
</p>
<p align="center">
  <img src="docs/img/weather.png" width="49%" alt="Hava durumu paneli">
  <img src="docs/img/listening.png" width="49%" alt="Asistan tuşuna basınca açılan dinleme kartı">
</p>

> Yalnızca **TCL Smart TV Pro (Android 11)** üzerinde geliştirildi ve denendi. **Olduğu gibi** sunulur, garantisi yoktur (GPL-3.0).
> SmartTube, Nuvio, BitChord, Spotify, Apple, MusicLink, Deepgram, Groq, OpenAI, TMDB, YouTube veya Open-Meteo ile bağlantısı yoktur.

## Neler yapar?

Asistan / mikrofon tuşuna bas ve söyle:

- **İzlemek istediğin şey** — "yıldızlararası": YouTube videoları (SmartTube'da açılır) ile film ve diziler (Nuvio'da açılır) aynı ekranda
- **Hava durumu** — "İstanbul hava durumu", "yarın Ankara'da hava nasıl olacak"
- **Müzik** — "spotify duman bal", "bitchord duman bal aç", "durdur", "sonraki şarkı"
- **Ses ve uyku zamanlayıcısı** — "sesi aç", "sesi yüzde 30 yap", "30 dakika sonra müziği durdur"
- **Bir uygulamanın adı** — "prime video aç"

Ayrıca:

- Söylediğini odaktaki metin alanına yazar.
- Yanlış anlaşılan şarkı, sanatçı ve film adlarını bir dil modeliyle düzeltir ("spotifayda evril lavin kompilikeytıd çal" → "Spotify Avril Lavigne Complicated çal"). İsteğe bağlıdır ve her zaman doğru bilmez.
- Yaklaşık 250 KB'tır; üçüncü taraf kütüphane, reklam ve takip içermez. Mikrofon yalnızca konuşurken açıktır.

Bütün komutlar ve ayrıntılar (İngilizce): [docs/FEATURES.md](docs/FEATURES.md)

## Gerekenler

- Kumandasında asistan / mikrofon tuşu olan bir **Android TV cihazı** (Android 6.0 veya üstü).
- **Konuşma tanıma için bir API anahtarı.** Anahtar olmadan uygulama konuşmanı anlayamaz. Groq'un ücretsiz katmanı var ([anahtar al](https://console.groq.com/keys)); Deepgram ([anahtar al](https://console.deepgram.com))
  ve OpenAI da olur. Yalnızca kendi sunucun anahtarsız çalışabilir.
- Kurulum için bir kez, TV ile aynı ağda bir **Windows bilgisayar**.
- **Bulduklarını açmak için:** videolarda [SmartTube](https://github.com/yuliskov/SmartTube), film ve dizilerde [Nuvio](https://github.com/NuvioMedia/NuvioTV), müzikte Spotify veya [BitChord](https://github.com/kushagrasinghx/BitChord).
  Bunlar ayrı uygulamalardır, kendin kurarsın.

## Kurulum (Windows)

1. [Releases](../../releases) sayfasından **`VoiceSearch-installer.zip`** dosyasını indir ve bir klasöre çıkar (dosyalar bir arada kalsın).
2. **TV'de bir kez yapılacak hazırlık:** Ayarlar → Cihaz Tercihleri → Hakkında → *Derleme* (Build) satırında 7 kez OK'a bas (geliştirici modu açılır).
   Sonra Geliştirici seçenekleri → **USB hata ayıklama** (varsa **Ağ hata ayıklama** da) *AÇIK* olsun. TV'nin IP adresini not et (Ayarlar → Ağ ve İnternet).
3. **`install.bat`** dosyasına çift tıkla ve TV'nin IP adresini yaz. İlk bağlantıda TV "USB hata ayıklamaya izin verilsin mi?" diye sorar: **Her zaman izin ver**'i seç.
4. Groq API anahtarını yapıştır. Boş bırakırsan ya da Deepgram veya OpenAI kullanacaksan anahtarı sonra TV'de gir (Ayarlar › Konuşma tanıma: önce *Sağlayıcı*, sonra onun anahtarı).
5. "KURULUM TAMAM" yazısını görünce kumandadaki **asistan / mikrofon tuşuna** bas ve konuş.

- **0.1.x sürümünden güncelleme:** İmza değiştiği için yeni sürüm eskisinin üzerine kurulmaz. Bir kez `install.bat uninstall`, sonra `install.bat` çalıştır. Uygulamanın ayarları silinir, API anahtarların elinin altında olsun.
  Sonraki sürümler üzerine kurulur.
- **Kaldırma:** `install.bat uninstall` önceki asistan ayarlarını geri yükler ve uygulamayı siler.
- **İndirdiğini doğrulama:** 0.2.0'dan itibaren yayınlanan APK, SHA-256 özeti `daca6da8e579b715eb77334c4d76154ac95acd4293f7368df66e6bfada03929a` olan sertifikayla imzalıdır.
  `apksigner verify --print-certs VoiceSearch.apk` (Android SDK build-tools) ile görebilirsin.

## Kumanda

| Tuş | Ayarlarda | Dinlerken | Sonuçlarda |
|---|---|---|---|
| Yön tuşları | Bölümler ve satırlar arasında gez | — | Sol / Sağ: gez, Yukarı / Aşağı: satır değiştir |
| OK | Satırı aç / değiştir | Bitir ve yazıya çevir | Seçili kartı aç |
| Asistan tuşu | Dinlemeye başla | Bitir (henüz konuşmadıysan baştan başlar) | **Yeni arama başlat** |
| Geri | Bölümlere dön, sonra çık | İptal | Kapat |

## Konuşma tanıma servisleri

Ayarlar › Konuşma tanıma › *Sağlayıcı* satırından seçilir:

- **Groq** (varsayılan, ücretsiz katman): model `whisper-large-v3-turbo`. Ücretsiz planda her model için günlük sınır var (Aralık 2026'da ölçülen: 100 istek). Bu model dolunca uygulama `whisper-large-v3`'e geçer.
- **Deepgram**: model `nova-3`. Türkçe ile İngilizcenin karıştığı cümleleri de tanır. Cevap üçüncü bir dilde gelirse uygulama bir kez daha sorar.
- **OpenAI**: model `gpt-4o-mini-transcribe` veya `whisper-1`.
- **Özel sunucu**: OpenAI uyumlu kendi sunucun.

*Akıllı düzeltme* (yanlış anlaşılan adlar) hangi servisi seçersen seç Groq'ta çalışır ve bir Groq anahtarı ister. Deepgram ile birlikte iki anahtar kullanılır: Deepgram duyar, Groq adları düzeltir.

## Gizlilik

- **Ses** yalnızca seçtiğin servise gider; uygulama sesi saklamaz. Mikrofon yalnızca dinleme ekranı açıkken kullanılır.
- **Akıllı düzeltme** açıkken (varsayılan) arama ve müzik cümlelerinin yazısı Groq'a da gider. Ayarlar › Konuşma tanıma bölümünden kapatabilirsin.
- **Aranan sözcükler** YouTube'a ve Cinemeta / TMDB'ye, hava durumunda yalnızca şehir adı Open-Meteo'ya gider. Spotify şarkı bulma anahtarı girdiysen şarkı sözcükleri Spotify'a ya da Apple iTunes Search ve MusicLink'e gider.
- Ses, müzik, zamanlayıcı ve uygulama açma komutları TV'de işlenir.
- **API anahtarları** yalnızca TV'deki uygulama ayarlarında durur; APK'ya gömülmez, günlüğe yazılmaz.
- **Erişilebilirlik servisi** ekranı okumaz veya kaydetmez; yazıyı odaktaki alana yazar ve gerektiğinde *Ana ekran* tuşuna basar.
- Reklam, analiz ve takip yoktur.

Tamamı (İngilizce): [README › Privacy](README.md#privacy)

## Sorun giderme

| Belirti | Ne yapmalı? |
|---|---|
| Kurulum tamamlanmıyor | `install.log` dosyasına bak. En sık nedenler: TV'de hata ayıklama kapalı, IP yanlış ya da TV'deki izin penceresi onaylanmadı. |
| Mikrofon tuşu hiçbir şey yapmıyor | TV'yi yeniden başlat ve `install.bat`'ı yeniden çalıştır. Bazı TCL / MediaTek TV'ler uygulamaların arka planda başlamasını engeller; kurulum bu izni verir. |
| "Bağlantı yok" veya 401 | Ayarlar › Konuşma tanıma bölümünde adresi, anahtarı ve modeli kontrol et, sonra *Bağlantıyı test et*'e bas. |
| Mikrofon seviyesi hep 0 | Bazı kumandalar sesi başka uygulamalara vermez. Ayarlar › Dinleme bölümünde *Ses kaynağı* ve *Mikrofon cihazı*'nı dene. |
| Yazı alana yazılmıyor, panoya kopyalanıyor | Ayarlar › Durum › *Metni alana yazma* açık mı bak. |

Hata bildirirken günlük dosyalarındaki TV IP adresini `x.x.x.x` ile değiştir ve API anahtarını hiçbir yere yazma.

## Geliştiriciler için

Kaynaktan derleme, elle kurulum komutları, performans ve dosya düzeni İngilizce [README](README.md#build-from-source-developers) içinde.

## Lisans

**GNU GPL v3** ([`LICENSE.txt`](LICENSE.txt)); mimari fikri [Sayboard](https://github.com/ElishaAz/Sayboard) projesinden gelir. Hava durumu verisi: [Open-Meteo.com](https://open-meteo.com/) (CC BY 4.0).
Bu ürün TMDB API'sini kullanır, ancak TMDB tarafından onaylanmamış veya sertifikalandırılmamıştır. Ayrıntılar: [`NOTICE.md`](NOTICE.md).
