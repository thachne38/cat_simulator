package com.zendastudio.animalsimulator

internal class BathRoutine {
    enum class Action { WATER, SOAP, DRY }

    enum class Step(val action: Action, val hint: String) {
        WET(Action.WATER, "🚿 Xả nước cho em trước nhé!"),
        SOAP(Action.SOAP, "🧼 Bôi xà bông đi!"),
        RINSE(Action.WATER, "🚿 Xả lại cho hết xà bông nhé!"),
        DRY(Action.DRY, "💨 Sấy khô cho em nhé!")
    }

    data class Result(val dirtiness: Int, val advanced: Boolean, val completed: Boolean)

    var step = Step.WET
        private set

    fun reset() {
        step = Step.WET
    }

    fun apply(action: Action, dirtiness: Int, inBathroom: Boolean): Result {
        val advanced = inBathroom && step.action == action
        val completed = advanced && step == Step.DRY
        if (inBathroom) {
            step = when {
                action == Action.DRY -> Step.WET
                advanced && step == Step.WET -> Step.SOAP
                advanced && step == Step.SOAP -> Step.RINSE
                advanced && step == Step.RINSE -> Step.DRY
                action == Action.SOAP && step == Step.DRY -> Step.RINSE
                else -> step
            }
        }

        val partial = when (action) {
            Action.WATER -> 12
            Action.SOAP -> 16
            Action.DRY -> 5
        }
        val remaining = when {
            completed || dirtiness == 0 -> 0
            else -> (dirtiness - partial).coerceAtLeast(1)
        }
        return Result(remaining, advanced, completed)
    }
}
