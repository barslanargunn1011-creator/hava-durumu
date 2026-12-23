package com.barslan.telefon

/*
 * Bilinen kurum numaraları: bankalar, telekom şirketleri, bazı yayın hizmetleri ve acil hatlar.
 * Yalnızca resmî müşteri hizmeti numaraları eklenir; spam olduğu bildirilen (sahte) numaralar eklenmez.
 * Eşleşme yazılış biçiminden bağımsızdır: 444 25 25, +90 444 25 25 ve 0850 222 25 25 aynı kuruma gider.
 */
private val KURUMLAR: Map<String, String> = listOf(
    "Akbank" to listOf("4442525", "8502222525"),
    "Garanti BBVA" to listOf("4440333", "8502220333"),
    "İş Bankası" to listOf("8507240724"),
    "Yapı Kredi" to listOf("4440444", "8502220444", "4440448", "8502220448"),
    "Ziraat Bankası" to listOf("4440000", "8502200000", "8502580000"),
    "VakıfBank" to listOf("4440724", "8502220724"),
    "Halkbank" to listOf("4440400", "8502220400", "4440401", "8502220401", "8502500400"),
    "QNB Finansbank" to listOf("8502220900"),
    "TEB" to listOf("4440666", "8502000666", "8502220666"),
    "ING" to listOf("8502220600"),
    "DenizBank" to listOf("4440800", "8502220800"),
    "Kuveyt Türk" to listOf("4440123", "8502510123"),
    "Odeabank" to listOf("4448444"),
    "Türkiye Finans" to listOf("8502222244"),
    "Turkcell" to listOf("532", "5325320000"),
    "Vodafone" to listOf("542", "5425420000"),
    "Türk Telekom" to listOf("500", "4441444", "4441500"),
    "Digitürk" to listOf("2124737373"),
    "Acil Çağrı" to listOf("112"),
    "İtfaiye" to listOf("110"),
    "Polis" to listOf("155"),
    "Jandarma" to listOf("156"),
    "Enpara" to listOf("8502223663"),
    "Burgan Bank" to listOf("8502228222", "8502222910", "2123713737"),
    "Fibabanka" to listOf("4448888", "8502227777"),
    "Albaraka Türk" to listOf("8502225666"),
    "Alternatif Bank" to listOf("4440055"),
    "Aktif Bank" to listOf("8507243050"),
    "Anadolubank" to listOf("2166877000")
).flatMap { (name, numbers) -> numbers.map { it to name } }.toMap()

/** Numarayı karşılaştırılabilir biçime çevirir: rakam dışındakiler atılır, +90 / 0090 / 0 önekleri kaldırılır. */
fun canonNumber(raw: String): String {
    var d = raw.filter { it.isDigit() }
    if (raw.trim().startsWith("+")) {
        if (d.startsWith("90")) d = d.drop(2)
    } else if (d.startsWith("0090")) {
        d = d.drop(4)
    } else if (d.startsWith("00")) {
        d = d.drop(2)
    }
    if (d.length >= 10 && d.startsWith("0")) d = d.drop(1)
    return d
}

/** Numara bilinen bir kuruma aitse kurumun adını döndürür; değilse null. */
fun companyName(raw: String): String? {
    if (raw.isBlank() || raw.any { it.isLetter() }) return null
    return KURUMLAR[canonNumber(raw)]
}
