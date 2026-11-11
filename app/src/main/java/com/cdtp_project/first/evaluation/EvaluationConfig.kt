package com.cdtp_project.first.evaluation

/**
 * Görev eşikleri (prompt.txt bölüm 7). Değerler başlangıç değerleridir; yalnız ekip onayıyla
 * değişir. Kurallar (Evaluator) adım 7'de yazılacak; şimdilik görev açıklamaları ve
 * Geliştirici ekranı bu değerleri okur, böylece ekranda yazan eşik ile kuralın eşiği aynı kalır.
 */
data class EvaluationConfig(
    // A) Statik denge
    val staticBalanceDurationMs: Long = 30_000,
    /** Devrilme: |eğim| bu değeri aşarsa (açık soru, varsayım 30°). */
    val tipOverDeg: Float = 30f,

    // B) Yönlendirme
    val targetDistanceM: Float = 1.0f,
    val distanceMinM: Float = 0.8f,
    val distanceMaxM: Float = 1.2f,
    val stopAfterMoveMs: Long = 3_000,
    val turnTargetDeg: Float = 90f,
    /** Dönüş açısı toleransı (açık soru, varsayım ±30°). */
    val turnToleranceDeg: Float = 30f,
    val turnSettleStaticMs: Long = 2_000,

    // C) Şarj etme
    val chargeStartMaxDelayMs: Long = 5_000,
    val chargeTiltWindowMs: Long = 2_000,
    val chargeTiltMaxChangeDeg: Float = 2f,
    val chargeMvWindowMs: Long = 3_000,
    val chargeMvMinRise: Int = 50,

    // D) Bütünleşik görev
    val integratedStaticMs: Long = 5_000,

    // Toparlanma (telemetriden)
    val recoveryTriggerDeg: Float = 8f,
    val recoveryTargetDeg: Float = 2f,
    val recoveryWindowMs: Long = 10_000,
    val recoveryHoldMs: Long = 1_000,
)
