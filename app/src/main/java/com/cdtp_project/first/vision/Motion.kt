package com.cdtp_project.first.vision

// prompt.txt bölüm 5.4. Alan adları görüntü işleme sorumlusuyla netleşecek;
// VisionSample ve VisionSource adım 5'te bu pakete eklenecek.

/** Kameradan tespit edilen hareket durumu. */
enum class MotionState { STATIC, MOVING, TURNING }

/** Kameradan tespit edilen yön. */
enum class Direction { FORWARD, BACKWARD, LEFT, RIGHT }
