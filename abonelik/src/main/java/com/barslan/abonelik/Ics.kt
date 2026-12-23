package com.barslan.abonelik

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Ödeme takvimini (önümüzdeki [months] ay) .ics dosyası olarak üretir.
 * Google Takvim, Xiaomi Takvim ve benzeri uygulamalar bu dosyayı içe aktarabilir.
 */
fun paymentsIcs(subs: List<Sub>, from: LocalDate = LocalDate.now(), months: Long = 12): String {
    val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss"))
    val d8 = DateTimeFormatter.ofPattern("yyyyMMdd")
    val to = from.plusMonths(months)
    val sb = StringBuilder()
    sb.append("BEGIN:VCALENDAR\r\n")
    sb.append("VERSION:2.0\r\n")
    sb.append("PRODID:-//barslan//Abonelikler//TR\r\n")
    sb.append("CALSCALE:GREGORIAN\r\n")
    sb.append("METHOD:PUBLISH\r\n")
    sb.append("X-WR-CALNAME:Ödemeler\r\n")
    subs.filter { it.active }.forEach { s ->
        s.dues(from, to).forEach { day ->
            sb.append("BEGIN:VEVENT\r\n")
            sb.append("UID:sub-${s.id}-${day.toEpochDay()}@abonelik.barslan\r\n")
            sb.append("DTSTAMP:$stamp\r\n")
            sb.append("DTSTART;VALUE=DATE:${day.format(d8)}\r\n")
            sb.append("DTEND;VALUE=DATE:${day.plusDays(1).format(d8)}\r\n")
            sb.append("SUMMARY:${icsEscape("${s.name} ödemesi · ${money(s.amount, s.currency)}")}\r\n")
            if (s.note.isNotBlank()) sb.append("DESCRIPTION:${icsEscape(s.note)}\r\n")
            if (s.remindDays > 0) {
                sb.append("BEGIN:VALARM\r\n")
                sb.append("ACTION:DISPLAY\r\n")
                sb.append("DESCRIPTION:${icsEscape(s.name)}\r\n")
                sb.append("TRIGGER:-P${s.remindDays}D\r\n")
                sb.append("END:VALARM\r\n")
            }
            sb.append("END:VEVENT\r\n")
        }
    }
    sb.append("END:VCALENDAR\r\n")
    return sb.toString()
}

/** .ics metin kuralları: ters eğik çizgi, noktalı virgül, virgül ve satır sonu kaçışlanır. */
private fun icsEscape(t: String) = t
    .replace("\\", "\\\\")
    .replace(";", "\\;")
    .replace(",", "\\,")
    .replace("\n", "\\n")
