# MüzikTube TV — bildirim ve atıf

Bu klasör, [MeeTube TV](https://github.com/yashoncode/meetube-tv) projesinin bir kopyasıdır (GNU GPL v3, bkz. `LICENSE`). Telif MeeTube TV geliştiricilerine ve onların kaynak aldığı projelere aittir.

## Yapılan değişiklikler

- Uygulama adı: **MüzikTube TV** (`apps/meetube/appinfo.json`)
- Uygulama içi güncellemeler bu depodan gelir (`src/youtube/api/update.ts`, `meetube_tv.json`)
- Yalnızca standart sürüm derlenir; `legacy/` yalnızca müzik eklentisinin ihtiyaç duyduğu kütüphane için derlenir
- Müzik eklentisi (MeeTune) bu deponun derlemelerinden indirilir
