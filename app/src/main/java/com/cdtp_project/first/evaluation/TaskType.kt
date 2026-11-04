package com.cdtp_project.first.evaluation

/** Şartnamedeki dört görev. Başarı kuralları sonraki haftalarda bu pakete eklenecek. */
enum class TaskType(val title: String, val successCriterion: String) {
    STATIC_BALANCE("Statik Denge", "30 s dengede kalmak"),
    GUIDANCE("Robot Yönlendirmesi", "Doğru yön ve 0,8–1,2 m mesafe"),
    CHARGING("Şarj Etme", "Şarj başlangıcının 5 s içinde tespiti"),
    INTEGRATED("Bütünleşik Görev", "İlaç kutusunun başarılı taşınması"),
}
