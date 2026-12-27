package com.barslan.mesajlar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Kurumların site adresleri: mesaj gönderen adı ya da arayan firmanın adı buradan eşleşir, logo bu siteden çekilir. */
private val BRANDS = mapOf(
    "vodafone" to "vodafone.com.tr", "vodafonepay" to "vodafone.com.tr", "turkcell" to "turkcell.com.tr", "turktelekom" to "turktelekom.com.tr",
    "ttmobil" to "turktelekom.com.tr", "turknet" to "turk.net", "superonline" to "superonline.net", "millenicom" to "millenicom.com.tr",
    "paycell" to "paycell.com.tr", "bip" to "bip.com", "fizy" to "fizy.com", "tvplus" to "tvplus.com.tr",
    "tivibu" to "tivibu.com.tr", "dsmart" to "dsmart.com.tr", "digiturk" to "digiturk.com.tr", "beinsports" to "beinsports.com.tr",
    "tod" to "tod.tv", "exxen" to "exxen.com", "blutv" to "blutv.com", "netflix" to "netflix.com",
    "spotify" to "spotify.com", "youtube" to "youtube.com", "disney" to "disneyplus.com", "primevideo" to "primevideo.com",
    "gain" to "gain.tv", "tabii" to "tabii.com", "garanti" to "garantibbva.com.tr", "garantibbva" to "garantibbva.com.tr",
    "bonus" to "garantibbva.com.tr", "garantiemeklilik" to "garantibbvaemeklilik.com.tr", "enpara" to "enpara.com", "akbank" to "akbank.com",
    "axess" to "akbank.com", "wings" to "akbank.com", "yapikredi" to "yapikredi.com.tr", "world" to "yapikredi.com.tr",
    "ziraat" to "ziraatbank.com.tr", "ziraatbank" to "ziraatbank.com.tr", "bankkart" to "ziraatbank.com.tr", "isbank" to "isbank.com.tr",
    "isbankasi" to "isbank.com.tr", "maximum" to "isbank.com.tr", "qnb" to "qnb.com.tr", "finansbank" to "qnb.com.tr",
    "cardfinans" to "qnb.com.tr", "denizbank" to "denizbank.com", "denizkart" to "denizbank.com", "denizbonus" to "denizbank.com", "mobildeniz" to "denizbank.com", "hadi" to "hadi.com.tr", "hadibank" to "hadi.com.tr", "tombank" to "hadi.com.tr", "fastpay" to "denizbank.com", "halkbank" to "halkbank.com.tr",
    "paraf" to "halkbank.com.tr", "vakifbank" to "vakifbank.com.tr", "teb" to "teb.com.tr", "cepteteb" to "teb.com.tr",
    "ing" to "ing.com.tr", "ingbank" to "ing.com.tr", "kuveytturk" to "kuveytturk.com.tr", "albaraka" to "albaraka.com.tr",
    "turkiyefinans" to "turkiyefinans.com.tr", "vakifkatilim" to "vakifkatilim.com.tr", "ziraatkatilim" to "ziraatkatilim.com.tr", "emlakkatilim" to "emlakkatilim.com.tr",
    "fibabanka" to "fibabanka.com.tr", "odeabank" to "odeabank.com.tr", "sekerbank" to "sekerbank.com.tr", "anadolubank" to "anadolubank.com.tr",
    "burganbank" to "burgan.com.tr", "alternatifbank" to "alternatifbank.com.tr", "icbc" to "icbc.com.tr", "hsbc" to "hsbc.com.tr",
    "citibank" to "citibank.com.tr", "papara" to "papara.com", "ininal" to "ininal.com", "tosla" to "tosla.com",
    "param" to "param.com.tr", "hepsipay" to "hepsipay.com", "colendi" to "colendi.com", "midas" to "getmidas.com",
    "hangikredi" to "hangikredi.com", "hesapkurdu" to "hesapkurdu.com", "binance" to "binance.com", "btcturk" to "btcturk.com",
    "paribu" to "paribu.com", "bitlo" to "bitlo.com", "iyzico" to "iyzico.com", "moka" to "moka.com",
    "allianz" to "allianz.com.tr", "axa" to "axasigorta.com.tr", "anadolusigorta" to "anadolusigorta.com.tr", "aksigorta" to "aksigorta.com.tr",
    "mapfre" to "mapfre.com.tr", "sompo" to "somposigorta.com.tr", "turkiyesigorta" to "turkiyesigorta.com.tr", "agesa" to "agesa.com.tr",
    "anadoluhayat" to "anadoluhayat.com.tr", "allianzyasam" to "allianz.com.tr", "neova" to "neova.com.tr", "hdi" to "hdisigorta.com.tr", "hdifiba" to "hdifibaemeklilik.com.tr", "fibaem" to "hdifibaemeklilik.com.tr",
    "ebebek" to "e-bebek.com",
    "quick" to "quicksigorta.com", "unico" to "unicosigorta.com.tr", "ray" to "raysigorta.com.tr", "bereket" to "bereket.com.tr",
    "hepsiburada" to "hepsiburada.com", "trendyol" to "trendyol.com", "trendyolgo" to "trendyol.com", "trendyolyemek" to "trendyol.com",
    "n11" to "n11.com", "amazon" to "amazon.com.tr", "ciceksepeti" to "ciceksepeti.com", "pttavm" to "pttavm.com",
    "morhipo" to "morhipo.com", "getir" to "getir.com", "yemeksepeti" to "yemeksepeti.com", "banabi" to "yemeksepeti.com",
    "migros" to "migros.com.tr", "macrocenter" to "macrocenter.com.tr", "a101" to "a101.com.tr", "bim" to "bim.com.tr",
    "sok" to "sokmarket.com.tr", "carrefoursa" to "carrefoursa.com", "file" to "file.com.tr", "teknosa" to "teknosa.com",
    "mediamarkt" to "mediamarkt.com.tr", "vatan" to "vatanbilgisayar.com", "vatanbilgisayar" to "vatanbilgisayar.com", "itopya" to "itopya.com",
    "lcwaikiki" to "lcw.com", "lcw" to "lcw.com", "defacto" to "defacto.com.tr", "koton" to "koton.com",
    "boyner" to "boyner.com.tr", "gratis" to "gratis.com", "watsons" to "watsons.com.tr", "rossmann" to "rossmann.com.tr",
    "flo" to "flo.com.tr", "instreet" to "instreet.com.tr", "mavi" to "mavi.com", "colins" to "colins.com.tr",
    "lcwaikikicom" to "lcw.com", "ikea" to "ikea.com.tr", "koctas" to "koctas.com.tr", "bauhaus" to "bauhaus.com.tr",
    "englishhome" to "englishhome.com", "madamecoco" to "madamecoco.com", "karaca" to "karaca.com", "tefal" to "tefal.com.tr",
    "arcelik" to "arcelik.com.tr", "beko" to "beko.com.tr", "vestel" to "vestel.com.tr", "samsung" to "samsung.com",
    "xiaomi" to "mi.com", "apple" to "apple.com", "huawei" to "huawei.com", "sahibinden" to "sahibinden.com",
    "letgo" to "letgo.com", "dolap" to "dolap.com", "modanisa" to "modanisa.com", "beymen" to "beymen.com",
    "zara" to "zara.com", "hm" to "hm.com", "nike" to "nike.com", "adidas" to "adidas.com.tr",
    "decathlon" to "decathlon.com.tr", "dr" to "dr.com.tr", "idefix" to "idefix.com", "kitapyurdu" to "kitapyurdu.com",
    "dominos" to "dominos.com.tr", "burgerking" to "burgerking.com.tr", "mcdonalds" to "mcdonalds.com.tr", "starbucks" to "starbucks.com.tr",
    "kfc" to "kfc.com.tr", "popeyes" to "popeyes.com.tr", "littlecaesars" to "littlecaesars.com.tr", "simit" to "simitsarayi.com",
    "mado" to "mado.com.tr", "marti" to "marti.tech", "bitaksi" to "bitaksi.com", "uber" to "uber.com",
    "bolt" to "bolt.eu", "scotty" to "scotty.app", "ptt" to "ptt.gov.tr", "edevlet" to "turkiye.gov.tr",
    "turkiyegov" to "turkiye.gov.tr", "mhrs" to "mhrs.gov.tr", "enabiz" to "enabiz.gov.tr", "iskur" to "iskur.gov.tr",
    "sgk" to "sgk.gov.tr", "gib" to "gib.gov.tr", "hazine" to "hmb.gov.tr", "nvi" to "nvi.gov.tr",
    "egm" to "egm.gov.tr", "meb" to "meb.gov.tr", "osym" to "osym.gov.tr", "yok" to "yok.gov.tr",
    "saglik" to "saglik.gov.tr", "tcdd" to "tcdd.gov.tr", "hgs" to "hgs.com.tr", "ogs" to "kgm.gov.tr",
    "kgm" to "kgm.gov.tr", "toki" to "toki.gov.tr", "emlakkonut" to "emlakkonut.com.tr", "ibb" to "ibb.istanbul",
    "abb" to "ankara.bel.tr", "enerjisa" to "enerjisa.com.tr", "ck" to "ckenerji.com.tr", "ckbogazici" to "ckbogazicienerji.com.tr",
    "igdas" to "igdas.istanbul", "iski" to "iski.istanbul", "baskentgaz" to "baskentdogalgaz.com.tr", "baskentdogalgaz" to "baskentdogalgaz.com.tr", "baskentdogal" to "baskentdogalgaz.com.tr", "aski" to "aski.gov.tr",
    "izsu" to "izsu.gov.tr", "izmirgaz" to "izmirgaz.com.tr", "aksa" to "aksadogalgaz.com.tr", "bedas" to "bedas.com.tr",
    "ayedas" to "ayedas.com.tr", "toroslar" to "toroslaredas.com.tr", "iett" to "iett.istanbul", "istanbulkart" to "istanbulkart.istanbul",
    "havaist" to "hava.ist", "egoankara" to "ego.gov.tr", "ego" to "ego.gov.tr", "metro" to "metro.istanbul",
    "araskargo" to "araskargo.com.tr", "aras" to "araskargo.com.tr", "yurtici" to "yurticikargo.com", "yurticikargo" to "yurticikargo.com",
    "mngkargo" to "mngkargo.com.tr", "mng" to "mngkargo.com.tr", "suratkargo" to "suratkargo.com.tr", "surat" to "suratkargo.com.tr",
    "pttkargo" to "ptt.gov.tr", "ups" to "ups.com", "dhl" to "dhl.com", "fedex" to "fedex.com",
    "hepsijet" to "hepsijet.com", "trendyolexpress" to "trendyol.com", "kolaygelsin" to "kolaygelsin.com", "sendeo" to "sendeo.com.tr",
    "thy" to "turkishairlines.com", "turkishairlines" to "turkishairlines.com", "pegasus" to "flypgs.com", "ajet" to "ajet.com",
    "sunexpress" to "sunexpress.com", "obilet" to "obilet.com", "enuygun" to "enuygun.com", "biletall" to "biletall.com",
    "metroturizm" to "metroturizm.com.tr", "pamukkale" to "pamukkale.com.tr", "kamilkoc" to "kamilkoc.com.tr", "acibadem" to "acibadem.com.tr",
    "medicalpark" to "medicalpark.com.tr", "memorial" to "memorial.com.tr", "florence" to "florence.com.tr", "liv" to "livhospital.com",
    "medipol" to "medipol.com.tr", "dunyagoz" to "dunyagoz.com", "eczane" to "e-eczane.com.tr", "google" to "google.com",
    "whatsapp" to "whatsapp.com", "instagram" to "instagram.com", "facebook" to "facebook.com", "meta" to "meta.com",
    "microsoft" to "microsoft.com", "outlook" to "outlook.com", "twitter" to "x.com", "x" to "x.com",
    "tiktok" to "tiktok.com", "telegram" to "telegram.org", "linkedin" to "linkedin.com", "steam" to "steampowered.com",
    "playstation" to "playstation.com", "epic" to "epicgames.com", "yandex" to "yandex.com.tr", "booking" to "booking.com",
    "airbnb" to "airbnb.com", "trivago" to "trivago.com.tr", "tatilbudur" to "tatilbudur.com", "etstur" to "etstur.com",
    "jolly" to "jollytur.com", "setur" to "setur.com.tr", "opet" to "opet.com.tr", "shell" to "shell.com.tr",
    "bp" to "bp.com", "po" to "po.com.tr", "petrolofisi" to "po.com.tr", "totalenergies" to "totalenergies.com.tr",
    "aytemiz" to "aytemiz.com.tr", "moil" to "moil.com.tr", "bonusflas" to "garantibbva.com.tr", "garantiemek" to "garantibbvaemeklilik.com.tr",
    "vodafonetr" to "vodafone.com.tr",
    // Yaygın SMS gönderenleri (logoları tek tek denetlendi)
    "a1capital" to "a1capital.com.tr", "afad" to "afad.gov.tr", "akakce" to "akakce.com", "aktifbank" to "aktifbank.com.tr", "alfemo" to "alfemo.com.tr",
    "aliexpress" to "aliexpress.com", "aliosmanulusoy" to "aliosmanulusoy.com.tr", "alo182" to "mhrs.gov.tr", "alo199" to "nvi.gov.tr", "alpet" to "alpet.com.tr",
    "altinbas" to "altinbas.com", "altinyildiz" to "altinyildizclassics.com", "altunbilekler" to "altunbilekler.com", "altus" to "altus.com.tr", "americanhospital" to "amerikanhastanesi.org",
    "amerikankultur" to "amerikankultur.com.tr", "ankarauni" to "ankara.edu.tr", "anthropic" to "anthropic.com", "apsiyon" to "apsiyon.com", "arabam" to "arabam.com",
    "arbys" to "arbys.com.tr", "armut" to "armut.com", "arzum" to "arzum.com.tr", "asus" to "asus.com", "atasay" to "atasay.com",
    "atelierrebul" to "atelierrebul.com.tr", "auhastbsk" to "ankara.edu.tr", "avis" to "avis.com.tr", "avon" to "avon.com.tr", "avva" to "avva.com.tr",
    "ayakkabidunyasi" to "ayakkabidunyasi.com.tr", "aygaz" to "aygaz.com.tr", "banabikurye" to "banabikurye.com", "barcin" to "barcin.com", "baydoner" to "baydoner.com",
    "beinconnect" to "beinconnect.com.tr", "bellona" to "bellona.com.tr", "bershka" to "bershka.com", "besiktas" to "bjk.com.tr", "bigchefs" to "bigchefs.com.tr",
    "biletinial" to "biletinial.com", "biletix" to "biletix.com", "bilyoner" to "bilyoner.com", "binbin" to "binbin.tech", "birevim" to "birevim.com",
    "bkm" to "bkm.com.tr", "blablacar" to "blablacar.com.tr", "bloomandfresh" to "bloomandfresh.com", "bonnyfood" to "bonnyfood.com", "borusan" to "borusanotomotiv.com",
    "bosch" to "bosch-home.com.tr", "bubilet" to "bubilet.com.tr", "budget" to "budget.com.tr", "bupa" to "bupaacibadem.com.tr", "cacharel" to "cacharel.com.tr",
    "cambly" to "cambly.com", "cankayabel" to "cankaya.bel.tr", "cankayabld" to "cankaya.bel.tr", "casper" to "casper.com.tr", "cepmerkezi" to "vodafone.com.tr",
    "chakra" to "chakra.com.tr", "chicco" to "chicco.com.tr", "cigkoftem" to "cigkoftem.com", "cimri" to "cimri.com", "cinetech" to "cinetech.com.tr",
    "citroen" to "citroen.com.tr", "civil" to "civilim.com", "claude" to "claude.ai", "columbia" to "columbia.com.tr", "corendon" to "corendonairlines.com",
    "dacia" to "dacia.com.tr", "damat" to "damattween.com", "darussafaka" to "darussafaka.org", "deichmann" to "deichmann.com", "dell" to "dell.com",
    "dentgroup" to "dentgroup.com.tr", "derimod" to "derimod.com.tr", "dhlecom" to "dhl.com", "digifatura" to "digiturk.com.tr", "dijitalkury" to "dijitalkurye.com.tr",
    "dijitalkurye" to "dijitalkurye.com.tr", "discord" to "discord.com", "divarese" to "divarese.com.tr", "diyanet" to "diyanet.gov.tr", "djtlkurye" to "dijitalkurye.com.tr",
    "dod" to "dod.com.tr", "dogasigorta" to "dogasigorta.com", "dogtas" to "dogtas.com", "dunyakatilim" to "dunyakatilim.com.tr", "dyson" to "dyson.com.tr",
    "ebay" to "ebay.com", "eczanemarkt" to "eczanemarkt.com", "edenred" to "edenred.com.tr", "eleman" to "eleman.net", "elogo" to "elogo.com.tr",
    "eminevim" to "eminevim.com", "emlakjet" to "emlakjet.com", "emsan" to "emsan.com.tr", "emsey" to "emseyhospital.com.tr", "enerya" to "enerya.com.tr",
    "englishtime" to "englishtime.com", "enterprise" to "enterprise.com.tr", "erikli" to "erikli.com.tr", "esarj" to "esarj.com", "espressolab" to "espressolab.com",
    "ethica" to "ethicasigorta.com.tr", "eti" to "eti.com.tr", "etimesgutbel" to "etimesgut.bel.tr", "etimesgutbld" to "etimesgut.bel.tr", "europcar" to "europcar.com.tr",
    "eveshop" to "eveshop.com.tr", "evidea" to "evidea.com", "fakir" to "fakir.com.tr", "farmasi" to "farmasi.com.tr", "fenerbahce" to "fenerbahce.org",
    "fenerium" to "fenerium.com", "fiat" to "fiat.com.tr", "findeks" to "findeks.com", "flormar" to "flormar.com.tr", "ford" to "ford.com.tr",
    "fuzulev" to "fuzulev.com.tr", "galatasaray" to "galatasaray.org", "gap" to "gap.com.tr", "garenta" to "garenta.com.tr", "gediz" to "gdzelektrik.com.tr",
    "generali" to "generali.com.tr", "getirfinans" to "getirfinans.com", "gezinomi" to "gezinomi.com", "github" to "github.com", "gloriajeans" to "gloriajeans.com.tr",
    "goknet" to "goknet.com.tr", "goldenrose" to "goldenrose.com.tr", "greyder" to "greyder.com", "groupama" to "groupama.com.tr", "grundig" to "grundig.com",
    "gsstore" to "gsstore.org", "gurgencler" to "gurgencler.com.tr", "hakmar" to "hakmarexpress.com.tr", "happycenter" to "happycenter.com.tr", "hatemoglu" to "hatemoglu.com",
    "hayatfinans" to "hayatfinans.com.tr", "hdiskender" to "hdiskender.com", "hepsiemlak" to "hepsiemlak.com", "homend" to "homend.com.tr", "honda" to "honda.com.tr",
    "honor" to "honor.com", "hopi" to "hopi.com.tr", "horoz" to "horoz.com.tr", "hospitadent" to "hospitadent.com", "hotic" to "hotic.com.tr",
    "hp" to "hp.com", "hyundai" to "hyundai.com.tr", "icisleri" to "icisleri.gov.tr", "icisleribak" to "icisleri.gov.tr", "iddaa" to "iddaa.com",
    "intersport" to "intersport.com.tr", "ipekyol" to "ipekyol.com.tr", "ipragaz" to "ipragaz.com.tr", "istikbal" to "istikbal.com.tr", "isyatirim" to "isyatirim.com.tr",
    "jackjones" to "jackjones.com.tr", "jetizz" to "jetizz.com", "joker" to "joker.com.tr", "juzdan" to "juzdan.com", "kablonet" to "turksatkablo.com.tr",
    "kadoil" to "kadoil.com", "kahvedunyasi" to "kahvedunyasi.com", "kaleguvenlik" to "kalealarm.com.tr", "kargoist" to "kargoist.com", "kariyer" to "kariyer.net",
    "kartalyuvasi" to "kartalyuvasi.com.tr", "katilimemeklilik" to "katilimemeklilik.com.tr", "katilimevim" to "katilimevim.com.tr", "keciorenbel" to "kecioren.bel.tr", "keciorenbld" to "kecioren.bel.tr",
    "kemaltanca" to "kemaltanca.com.tr", "kigili" to "kigili.com", "kiko" to "kikomilano.com.tr", "kizilay" to "kizilay.org.tr", "kkb" to "kkb.com.tr",
    "koftciyusuf" to "kofteciyusuf.com", "kofteciyusuf" to "kofteciyusuf.com", "komagene" to "komagene.com.tr", "korayspor" to "korayspor.com", "korkmaz" to "korkmaz.com.tr",
    "kutahyaporselen" to "kutahyaporselen.com.tr", "kyk" to "gsb.gov.tr", "lassa" to "lassa.com.tr", "lazzoni" to "lazzoni.com", "lego" to "lego.com",
    "lenovo" to "lenovo.com", "levis" to "levis.com", "linens" to "linens.com.tr", "loccitane" to "loccitane.com", "lokmanhekim" to "lokmanhekim.com.tr",
    "ltb" to "ltbjeans.com", "lufian" to "lufian.com", "macfit" to "macfit.com", "magdeburger" to "magdeburger.com.tr", "mango" to "mango.com",
    "massimodutti" to "massimodutti.com", "medicana" to "medicana.com.tr", "meteoroloji" to "mgm.gov.tr", "metlife" to "metlife.com.tr", "metromarket" to "metro-tr.com",
    "metropolcard" to "metropolcard.com", "mhrs182" to "mhrs.gov.tr", "milangaz" to "milangaz.com.tr", "millipiyango" to "millipiyangoonline.com", "miniso" to "miniso.com.tr",
    "misli" to "misli.com", "mngturizm" to "mngturizm.com", "moneygram" to "moneygram.com", "monster" to "monsternotebook.com.tr", "moov" to "moov.com.tr",
    "mopas" to "mopas.com.tr", "mudo" to "mudo.com.tr", "multinet" to "multinet.com.tr", "nesine" to "nesine.com", "netspeed" to "netspeed.com.tr",
    "newbalance" to "newbalance.com.tr", "nkolay" to "nkolay.com", "nufus" to "nvi.gov.tr", "onurmarket" to "onurmarket.com", "opel" to "opel.com.tr",
    "openai" to "openai.com", "oppo" to "oppo.com", "oriflame" to "oriflame.com.tr", "otelz" to "otelz.com", "otokoc" to "otokoc.com.tr",
    "otopratik" to "otopratik.com.tr", "oysho" to "oysho.com", "ozan" to "ozan.com", "ozdilek" to "ozdilekteyim.com", "ozsut" to "ozsut.com.tr",
    "packupp" to "packupp.com", "pandora" to "pandora.net", "paribucineverse" to "paribucineverse.com", "pasabahce" to "pasabahcemagazalari.com", "passo" to "passo.com.tr",
    "paypal" to "paypal.com", "paytr" to "paytr.com", "pazarama" to "pazarama.com", "penti" to "penti.com", "petlebi" to "petlebi.com",
    "peugeot" to "peugeot.com.tr", "philips" to "philips.com.tr", "pierrecardin" to "pierrecardin.com.tr", "pizzalazza" to "pizzalazza.com.tr", "pluxee" to "pluxee.com.tr",
    "pokus" to "pokus.com.tr", "profilo" to "profilo.com", "pronet" to "pronet.com.tr", "prontotour" to "prontotour.com", "proteinocean" to "proteinocean.com",
    "pttcell" to "pttcell.com.tr", "pullandbear" to "pullandbear.com", "puma" to "puma.com", "qnbsigorta" to "qnbsigorta.com", "ramsey" to "ramsey.com.tr",
    "realme" to "realme.com", "reeder" to "reeder.com.tr", "renault" to "renault.com.tr", "saatvesaat" to "saatvesaat.com.tr", "saglikbak" to "saglik.gov.tr",
    "sarar" to "sarar.com", "sbarro" to "sbarro.com.tr", "schafer" to "schafer.com.tr", "secretcv" to "secretcv.com", "securitas" to "securitas.com.tr",
    "sephora" to "sephora.com.tr", "setcard" to "setcard.com.tr", "shein" to "shein.com", "siemens" to "siemens-home.bsh-group.com", "sigortam" to "sigortam.net",
    "sigortamnet" to "sigortam.net", "sikayetvar" to "sikayetvar.com", "sincanbel" to "sincan.bel.tr", "sincanbld" to "sincan.bel.tr", "skechers" to "skechers.com.tr",
    "snapchat" to "snapchat.com", "sportive" to "sportive.com.tr", "stradivarius" to "stradivarius.com", "subway" to "subway.com", "sunpet" to "sunpet.com.tr",
    "superstep" to "superstep.com.tr", "supplementler" to "supplementler.com", "suwen" to "suwen.com.tr", "synevo" to "synevo.com.tr", "tarimkredi" to "tkkoop.com.tr",
    "tatilsepeti" to "tatilsepeti.com", "tavukdunyasi" to "tavukdunyasi.com", "tazedirekt" to "tazedirekt.com", "tchibo" to "tchibo.com.tr", "tegv" to "tegv.org",
    "teknosacell" to "teknosacell.com", "tekzen" to "tekzen.com.tr", "temu" to "temu.com", "ticaretbak" to "ticaret.gov.tr", "tiktak" to "tiktak.com.tr",
    "tinder" to "tinder.com", "tjk" to "tjk.org", "tnt" to "tnt.com", "togg" to "togg.com.tr", "toyota" to "toyota.com.tr",
    "toyzzshop" to "toyzzshop.com", "troyestore" to "troyestore.com", "tsk" to "msb.gov.tr", "tudors" to "tudors.com", "tuik" to "tuik.gov.tr",
    "turksat" to "turksat.com.tr", "turna" to "turna.com", "tuvturk" to "tuvturk.com.tr", "twist" to "twist.com.tr", "ucuzabilet" to "ucuzabilet.com",
    "udemy" to "udemy.com", "underarmour" to "underarmour.com.tr", "unicef" to "unicefturk.org", "upt" to "upt.com.tr", "uspolo" to "uspoloassn.com",
    "uyap" to "adalet.gov.tr", "vakko" to "vakko.com", "vavacars" to "vavacars.com", "viennalife" to "viennalife.com.tr", "vitaminler" to "vitaminler.com",
    "vivense" to "vivense.com", "vivo" to "vivo.com", "vodafoneyanimda" to "vodafone.com.tr", "volkswagen" to "vw.com.tr", "westernunion" to "westernunion.com",
    "wise" to "wise.com", "yanimda" to "vodafone.com.tr", "yargici" to "yargici.com", "yesilay" to "yesilay.org.tr", "yolcu360" to "yolcu360.com",
    "yonetimcell" to "yonetimcell.com", "ysk" to "ysk.gov.tr", "yvesrocher" to "yvesrocher.com.tr", "zenpirlanta" to "zenpirlanta.com", "zes" to "zes.net",
    "zurich" to "zurich.com.tr"
)

private fun normalize(s: String) = s.lowercase(Locale("tr", "TR"))
    .replace('ı', 'i').replace('ğ', 'g').replace('ü', 'u').replace('ş', 's').replace('ö', 'o').replace('ç', 'c')

private fun squash(s: String) = normalize(s).filter { it.isLetterOrDigit() }

/** Gönderen adının sonundaki SMS kodu ("EBEBEK B016" gibi): aynı firmanın iki mesajı ayrı ad taşıyabilir. */
private val SENDER_CODE = Regex("(?i)\\s+[a-z]{1,2}\\d{2,4}$")
private val TAILS = listOf("sigorta", "sgrt", "emeklilik", "emekl", "bank", "kargo", "market", "mobil", "bilgi", "info", "destek", "musteri", "online")

/** Ada bakarak kurumun sitesini bulur (VODAFONE, *Enpara*, "Garanti Emeklilik Batı…" gibi). */
fun domainFor(raw: String): String? {
    val name = raw.trim().replace(SENDER_CODE, "")
    if (name.none { it.isLetter() }) return null
    val whole = squash(name)
    BRANDS[whole]?.let { return it }
    val words = normalize(name).split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
    // İki kelimelik eşleşme önce (ör. garanti + emeklilik), sonra tek kelime, sonra baştan eşleşme
    // Yalnızca adın başına bakılır: "Aras Kargo" eşleşir, "Muhammed Emin Aras" eşleşmez
    if (words.size >= 2) BRANDS[words[0] + words[1]]?.let { return it }
    // Fiba Emeklilik, HDI adıyla başlasa da HDI Sigorta değildir ("HDI FIBAEMEKLILIK", "HDI SIG FIBA"…)
    if (whole.startsWith("hdi") && "fiba" in whole) return BRANDS["hdifiba"]
    words.firstOrNull()?.let { w -> BRANDS[w]?.takeIf { w.length >= 2 } }?.let { return it }
    BRANDS.entries.filter { it.key.length >= 5 && whole.startsWith(it.key) }.maxByOrNull { it.key.length }?.let { return it.value }
    // Kısa adlar yalnızca bilinen bir ekle bitişik yazılmışsa eşleşir: HDISIGORTA, INGBANK…
    return BRANDS.entries.filter { e -> e.key.length in 3..4 && whole.startsWith(e.key) && TAILS.any { whole.startsWith(it, e.key.length) } }
        .maxByOrNull { it.key.length }?.value
}

private val BILLERS = setOf("vodafone", "turkcell", "superonline", "turknet", "millenicom", "enerjisa", "baskentgaz", "igdas", "izmirgaz", "aski", "iski", "izsu")

/** Operatörlerin kısa numaraları. */
private val SHORT_CODES = mapOf("7000" to "vodafone", "5555" to "turktelekom", "2200" to "turkcell")
/** Her operatörün kullandığı ortak gönderen adları: hangi operatör olduğu metinden, yoksa takılı SIM'den anlaşılır. */
private val OPERATOR_SENDERS = setOf("yasaluyari", "asimuyari", "kotauyari", "paketkalan", "paketbilgi", "tarifebilgi", "hatbilgi")
/** Belirli bir firmayı anlatmayan adlar: siteden tahmin yapılırsa ilgisiz logo çıkar. */
private val GENERIC = OPERATOR_SENDERS + setOf("mobilodeme", "bilgi", "bilgilendirme", "duyuru", "onay", "onaykodu", "sifre", "kampanya", "info", "randevu", "hastane", "kargo", "kurye", "sms", "uyari")
/** Devlet hastaneleri: "ANK SEHIR H", "ETLIK S.H", "… EAH", "… DEVLET H". */
private val HOSPITAL = Regex("(eah|adsh|adsm|sehir ?h(ast|astanesi)?|devlet ?h(ast|astanesi)?| s h| d h)$")

private fun operatorInText(text: String?): String? {
    val t = squash(text.orEmpty())
    return listOf("vodafone", "turkcell", "turktelekom").filter { it in t }.singleOrNull()
}

private fun simOperator(c: Context): String? = when (runCatching { c.getSystemService(android.telephony.TelephonyManager::class.java)?.simOperator }.getOrNull()) {
    "28601" -> "turkcell"; "28602" -> "vodafone"; "28603", "28604" -> "turktelekom"; else -> null
}

/** Kısa numaralar ve operatörlerin ortak gönderen adları. */
private fun operatorFor(c: Context, name: String, text: String?): String? {
    val n = name.trim()
    val op = when {
        n.length in 3..5 && n.all { it.isDigit() } -> SHORT_CODES[n] ?: operatorInText(text)
        squash(n) in OPERATOR_SENDERS -> operatorInText(text) ?: simOperator(c)
        squash(n) == "mobilodeme" -> operatorInText(text)
        else -> null
    }
    return op?.let { BRANDS[it] }
}

private fun hospitalFor(name: String): String? =
    if (HOSPITAL.containsMatchIn(" " + normalize(name).split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.joinToString(" "))) "saglik.gov.tr" else null

/**
 * "FATURA BILGI" gibi firma adı taşımayan fatura gönderenleri: firma, mesaj metninde ilk geçen fatura kurumudur.
 * Metinde yoksa "Fatura Bilgi" adını kullanan Vodafone sayılır.
 */
private fun billerFor(name: String, text: String?): String? {
    val whole = squash(name)
    if (!whole.startsWith("fatura")) return null
    val words = normalize(text.orEmpty()).split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
    words.firstNotNullOfOrNull { w -> BILLERS.firstOrNull { w == it || (it.length >= 6 && w.startsWith(it)) } }?.let { return BRANDS[it] }
    if (words.zipWithNext().any { (a, b) -> a == "turk" && b.startsWith("telekom") }) return BRANDS["turktelekom"]
    return if (whole.startsWith("faturabilgi")) BRANDS["vodafone"] else null
}

/** Sitesinden simge alınamayan kurumların uygulamayla gelen logoları. */
private val BUNDLED = mapOf(
    "baskentdogalgaz.com.tr" to R.drawable.logo_baskentgaz,
    "hdifibaemeklilik.com.tr" to R.drawable.logo_hdifiba,
    "denizbank.com" to R.drawable.logo_denizbank,
    "hadi.com.tr" to R.drawable.logo_hadi,
    "turkcell.com.tr" to R.drawable.logo_turkcell,
    "superonline.net" to R.drawable.logo_turkcell,
    "turktelekom.com.tr" to R.drawable.logo_turktelekom,
    "vodafone.com.tr" to R.drawable.logo_vodafone,
    "turk.net" to R.drawable.logo_turknet,
    "millenicom.com.tr" to R.drawable.logo_millenicom,
    "bip.com" to R.drawable.logo_bip,
    "beinconnect.com.tr" to R.drawable.logo_beinconnect,
    "digiturk.com.tr" to R.drawable.logo_beinconnect,
    "beinsports.com.tr" to R.drawable.logo_beinsports,
    "axasigorta.com.tr" to R.drawable.logo_axa,
    "somposigorta.com.tr" to R.drawable.logo_sompo,
    "lcw.com" to R.drawable.logo_lcw,
    "mcdonalds.com.tr" to R.drawable.logo_mcdonalds,
    "littlecaesars.com.tr" to R.drawable.logo_littlecaesars,
    "iskur.gov.tr" to R.drawable.logo_iskur,
    "nvi.gov.tr" to R.drawable.logo_nvi,
    "egm.gov.tr" to R.drawable.logo_egm,
    "hgs.com.tr" to R.drawable.logo_hgs,
    "ckenerji.com.tr" to R.drawable.logo_ckenerji,
    "ckbogazicienerji.com.tr" to R.drawable.logo_ckenerji,
    "izmirgaz.com.tr" to R.drawable.logo_izmirgaz,
    "toroslaredas.com.tr" to R.drawable.logo_ayedas,
    "iett.istanbul" to R.drawable.logo_iett,
    "yurticikargo.com" to R.drawable.logo_yurtici,
    "medipol.com.tr" to R.drawable.logo_medipol,
    "opet.com.tr" to R.drawable.logo_opet,
    "po.com.tr" to R.drawable.logo_po,
    "aytemiz.com.tr" to R.drawable.logo_aytemiz,
    "enabiz.gov.tr" to R.drawable.logo_enabiz,
    "turkiye.gov.tr" to R.drawable.logo_edevlet,
    "mhrs.gov.tr" to R.drawable.logo_mhrs,
    "afad.gov.tr" to R.drawable.logo_afad,
    "tvplus.com.tr" to R.drawable.logo_tvplus,
    "sigortam.net" to R.drawable.logo_sigortamnet,
    "elogo.com.tr" to R.drawable.logo_elogo,
    "kofteciyusuf.com" to R.drawable.logo_kofteciyusuf,
    "sephora.com.tr" to R.drawable.logo_sephora,
    "kahvedunyasi.com" to R.drawable.logo_kahvedunyasi,
    "komagene.com.tr" to R.drawable.logo_komagene,
    "vakko.com" to R.drawable.logo_vakko,
    "ipekyol.com.tr" to R.drawable.logo_ipekyol,
    "avva.com.tr" to R.drawable.logo_avva,
    "mopas.com.tr" to R.drawable.logo_mopas,
    "europcar.com.tr" to R.drawable.logo_europcar,
    "tiktak.com.tr" to R.drawable.logo_tiktak,
    "ford.com.tr" to R.drawable.logo_ford,
    "eti.com.tr" to R.drawable.logo_eti,
    "esarj.com" to R.drawable.logo_esarj,
    "zurich.com.tr" to R.drawable.logo_zurich,
    "generali.com.tr" to R.drawable.logo_generali,
    "katilimemeklilik.com.tr" to R.drawable.logo_katilimemeklilik,
    "citibank.com.tr" to R.drawable.logo_citibank,
    "eczanemarkt.com" to R.drawable.logo_eczanemarkt,
    "dijitalkurye.com.tr" to R.drawable.logo_dijitalkurye,
    "saglik.gov.tr" to R.drawable.logo_saglik,
    "ankara.edu.tr" to R.drawable.logo_ankara,
    "hepsipay.com" to R.drawable.logo_hepsipay,
    "qnb.com.tr" to R.drawable.logo_qnb,
    "vakifbank.com.tr" to R.drawable.logo_vakifbank,
    "teb.com.tr" to R.drawable.logo_teb,
    "turkiyefinans.com.tr" to R.drawable.logo_turkiyefinans,
    "emlakkatilim.com.tr" to R.drawable.logo_emlakkatilim,
    "dunyakatilim.com.tr" to R.drawable.logo_dunyakatilim,
    "hayatfinans.com.tr" to R.drawable.logo_hayatfinans,
    "odeabank.com.tr" to R.drawable.logo_odeabank,
    "sekerbank.com.tr" to R.drawable.logo_sekerbank,
    "icbc.com.tr" to R.drawable.logo_icbc,
    "tosla.com" to R.drawable.logo_tosla,
    "ozan.com" to R.drawable.logo_ozan,
    "juzdan.com" to R.drawable.logo_juzdan,
    "metropolcard.com" to R.drawable.logo_metropolcard,
    "icisleri.gov.tr" to R.drawable.logo_icisleri
)

private val cache = HashMap<String, Bitmap?>()
/** Zemini kendinde olan uygulama simgeleri yuvarlağı tam doldurur; küçültülünce yazısı okunmuyor. */
fun fillsAvatar(b: Bitmap): Boolean = b === cache["hdifibaemeklilik.com.tr"]
/** Logosu bulunamayan alan adları: bir dakika sonra otomatik yeniden denenir (kalıcı "yok" kaydı tutulmaz). */
private val misses = HashMap<String, Long>()
private const val RETRY_MS = 60_000L
private const val GUESS_RETRY_MS = 6 * 3_600_000L

private fun download(url: String, file: File): Boolean = runCatching {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 8000; c.readTimeout = 8000
    c.setRequestProperty("User-Agent", "Mozilla/5.0")
    c.inputStream.use { input -> file.outputStream().use { input.copyTo(it) } }
    c.disconnect()
    true
}.getOrDefault(false)

/** Kurumun güncel logosu; birkaç kaynak sırayla denenir, diskte 7 gün saklanır. */
suspend fun brandLogo(context: Context, name: String, text: String? = null): Bitmap? = withContext(Dispatchers.IO) {
    // Sıra: genel fatura göndereni > bilinen kurum listesi > adın sonundaki "TR" gibi ekler atılarak > adından site tahmini > mesajdaki site adresi
    val trimmed = squash(name.trim().replace(SENDER_CODE, "")).removeSuffix("tr").removeSuffix("bilgi").removeSuffix("info")
    val clean = name.trim().replace(SENDER_CODE, "")
    val domain = operatorFor(context, name, text) ?: billerFor(name, text) ?: domainFor(name) ?: domainFor(trimmed) ?: guessDomain(context, clean)
        ?: text?.takeIf { squash(name) !in GENERIC && name.any(Char::isLetter) }?.let { domainFromText(it) } ?: hospitalFor(name) ?: return@withContext null
    if (cache.containsKey(domain)) return@withContext cache[domain]
    BUNDLED[domain]?.let { id ->
        return@withContext BitmapFactory.decodeResource(context.resources, id).also { cache[domain] = it }
    }
    if (System.currentTimeMillis() - (misses[domain] ?: 0L) < RETRY_MS) return@withContext null
    val dir = File(context.cacheDir, "logos").apply { mkdirs() }
    val file = File(dir, "$domain.img")
    val fresh = file.exists() && System.currentTimeMillis() - file.lastModified() < 3 * 86_400_000L
    var bmp = if (fresh) BitmapFactory.decodeFile(file.path) else null
    if (bmp == null) {
        val sources = listOf(
            "https://www.google.com/s2/favicons?domain=$domain&sz=256",
            "https://icons.duckduckgo.com/ip3/$domain.ico",
            "https://www.google.com/s2/favicons?domain=$domain&sz=64"
        )
        for (url in sources) {
            if (download(url, file)) {
                bmp = BitmapFactory.decodeFile(file.path)?.takeIf { it.width >= 16 }
                if (bmp != null) break
            }
        }
    }
    if (bmp != null) { cache[domain] = bmp; misses.remove(domain) } else misses[domain] = System.currentTimeMillis()
    bmp
}

/**
 * Listede olmayan herhangi bir kurum için adından site tahmini (dünyadaki her firma için).
 * Yalnızca gerçekten ikonu olan site kabul edilir; sonuç kaydedilir.
 */
private fun guessDomain(context: Context, name: String): String? {
    val key = squash(name)
    if (key in GENERIC) return null
    if (key.length !in 3..24 || key.none { it.isLetter() }) return null
    if (normalize(name).trim().split(Regex("\\s+")).size > 3) return null // kişi adına benzeyen uzun adlar tahmin edilmez
    val prefs = context.getSharedPreferences("logo_guess", Context.MODE_PRIVATE)
    val known = prefs.getString(key, null)
    if (!known.isNullOrEmpty()) return known
    // Site gerçekten yoksa altı saat beklenir; bağlantı yüzünden bulunamadıysa hemen yeniden denenir
    if (known != null && System.currentTimeMillis() - prefs.getLong("$key#miss", 0L) < GUESS_RETRY_MS) return null
    var answered = false
    val found = listOf("$key.com.tr", "$key.com", "$key.gov.tr", "$key.net", "$key.org", "$key.co", "$key.io").firstOrNull { domain ->
        runCatching {
            val c = URL("https://icons.duckduckgo.com/ip3/$domain.ico").openConnection() as HttpURLConnection
            c.connectTimeout = 6000; c.readTimeout = 6000
            val code = c.responseCode
            if (code == 200 || code == 404) answered = true
            c.disconnect(); code == 200
        }.getOrDefault(false)
    }
    val now = System.currentTimeMillis()
    if (found != null) prefs.edit().putString(key, found).remove("$key#miss").apply()
    else if (answered) prefs.edit().putString(key, "").putLong("$key#miss", now).apply()
    return found
}

private val SHORT = setOf("bit.ly", "t.co", "tinyurl.com", "goo.gl", "rb.gy", "cutt.ly", "is.gd", "ow.ly", "shorturl.at", "s.id", "t.ly", "tr.link")
private val URL_RE = Regex("""(?i)\b(?:https?://)?(?:www\.)?((?:[a-z0-9-]+\.)+(?:com\.tr|gov\.tr|org\.tr|net\.tr|edu\.tr|bel\.tr|com|net|org|tr|io|app|co|me|info|eu|istanbul))(?:[/?#][^\s]*)?""")

/** Mesaj metnindeki site adresinden ana alan adını çıkarır (ör. "m.hepsiburada.com/x" -> "hepsiburada.com"). */
fun domainFromText(text: String): String? {
    val host = URL_RE.findAll(text).map { it.groupValues[1].lowercase() }.firstOrNull { it !in SHORT } ?: return null
    val parts = host.split('.')
    val twoLevel = parts.size >= 3 && parts.last() == "tr" && parts[parts.size - 2] in setOf("com", "gov", "org", "net", "edu", "bel", "k12", "av", "gen", "web")
    return parts.takeLast(if (twoLevel) 3 else 2).joinToString(".")
}
