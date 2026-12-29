// From ZiraCode/calculator (MIT), see third_party/ziracode-calculator.txt
package dev.plainly.launcher.calculator.engine

enum class CalcError { SYNTAX, MATH, OVERFLOW }

class CalcException(val error: CalcError) : RuntimeException(error.name)
