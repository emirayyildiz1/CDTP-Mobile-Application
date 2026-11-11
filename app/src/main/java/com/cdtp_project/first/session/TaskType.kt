package com.cdtp_project.first.session

/** Şartnamedeki dört görev (prompt.txt bölüm 7). */
enum class TaskGroup { STATIC_BALANCE, GUIDANCE, CHARGING, INTEGRATED }

/** Seçilebilir görevler. Yönlendirme dört alt göreve ayrılır (B1–B4). */
enum class TaskType(val group: TaskGroup) {
    STATIC_BALANCE(TaskGroup.STATIC_BALANCE),
    GUIDE_FORWARD(TaskGroup.GUIDANCE),
    GUIDE_BACKWARD(TaskGroup.GUIDANCE),
    GUIDE_RIGHT(TaskGroup.GUIDANCE),
    GUIDE_LEFT(TaskGroup.GUIDANCE),
    CHARGING(TaskGroup.CHARGING),
    INTEGRATED(TaskGroup.INTEGRATED),
}
