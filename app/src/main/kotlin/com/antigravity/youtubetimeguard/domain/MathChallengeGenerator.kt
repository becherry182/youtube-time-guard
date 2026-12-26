package com.antigravity.youtubetimeguard.domain

import kotlin.random.Random

enum class MathDifficulty(val labelVi: String, val descriptionVi: String, val requiredStreak: Int) {
  EASY("Cơ bản (Tiểu học)", "Cộng trừ số có 2 chữ số", 3),
  MEDIUM("Trung bình", "Nhân chia và phép tính 2 bước", 3),
  HARD("Nâng cao", "Biểu thức ngoặc và tính nhẩm 3 bước", 3),
}

data class MathProblem(
  val expression: String,
  val expectedAnswer: Int,
) {
  fun checkAnswer(userInput: String): Boolean {
    val parsed = userInput.trim().toIntOrNull() ?: return false
    return parsed == expectedAnswer
  }
}

object MathChallengeGenerator {
  fun generate(difficulty: MathDifficulty, random: Random = Random.Default): MathProblem {
    return when (difficulty) {
      MathDifficulty.EASY -> generateEasy(random)
      MathDifficulty.MEDIUM -> generateMedium(random)
      MathDifficulty.HARD -> generateHard(random)
    }
  }

  private fun generateEasy(random: Random): MathProblem {
    val isAddition = random.nextBoolean()
    return if (isAddition) {
      val a = random.nextInt(18, 69)
      val b = random.nextInt(14, 59)
      MathProblem("$a + $b = ?", a + b)
    } else {
      val a = random.nextInt(45, 99)
      val b = random.nextInt(13, a - 10)
      MathProblem("$a - $b = ?", a - b)
    }
  }

  private fun generateMedium(random: Random): MathProblem {
    return if (random.nextBoolean()) {
      val a = random.nextInt(6, 15)
      val b = random.nextInt(4, 12)
      val c = random.nextInt(9, 35)
      MathProblem("$a × $b + $c = ?", a * b + c)
    } else {
      val divisor = random.nextInt(3, 10)
      val quotient = random.nextInt(6, 19)
      val dividend = divisor * quotient
      val extra = random.nextInt(8, 29)
      MathProblem("$dividend ÷ $divisor + $extra = ?", quotient + extra)
    }
  }

  private fun generateHard(random: Random): MathProblem {
    val a = random.nextInt(8, 17)
    val b = random.nextInt(5, 12)
    val divisor = random.nextInt(3, 9)
    val quotient = random.nextInt(4, 13)
    val dividend = divisor * quotient
    val product = a * b
    return if (product > quotient) {
      MathProblem("($a × $b) - ($dividend ÷ $divisor) = ?", product - quotient)
    } else {
      MathProblem("($a × $b) + ($dividend ÷ $divisor) = ?", product + quotient)
    }
  }
}
